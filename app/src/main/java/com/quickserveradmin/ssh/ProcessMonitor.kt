package com.quickserveradmin.ssh

import com.jcraft.jsch.Session

enum class OwnerKind { CONTAINER, SERVICE, PROCESS }

data class ProcessOwner(val kind: OwnerKind, val name: String)

data class ProcessUsage(
    val pid: Int,
    val name: String,
    val user: String,
    val command: String,
    val owner: ProcessOwner,
    val cpuPercent: Double,
    val memoryBytes: Long,
    val sharedBytes: Long,
)

data class ProcessGroup(val owner: ProcessOwner, val processes: List<ProcessUsage>) {
    val cpuPercent: Double = processes.sumOf { it.cpuPercent }

    // Shared pages (e.g. PostgreSQL buffers) are mapped by every worker, so they are counted only once.
    val memoryBytes: Long = processes.sumOf { it.memoryBytes - it.sharedBytes } + (processes.maxOfOrNull { it.sharedBytes } ?: 0)
}

data class ProcessSnapshot(
    val cpuPercent: Double,
    val cpus: Int,
    val memTotal: Long,
    val memAvailable: Long,
    val swapTotal: Long,
    val swapFree: Long,
    val processes: List<ProcessUsage>,
) {
    val memUsed: Long get() = (memTotal - memAvailable).coerceAtLeast(0)
    val swapUsed: Long get() = (swapTotal - swapFree).coerceAtLeast(0)
    val groups: List<ProcessGroup> by lazy { processes.groupBy { it.owner }.map { (owner, members) -> ProcessGroup(owner, members) } }
}

data class RawProcess(
    val pid: Int,
    val name: String,
    val ticks: Long,
    val startTime: Long,
    val memoryBytes: Long,
    val sharedBytes: Long,
    val user: String,
    val command: String,
    val containerId: String?,
    val service: String?,
)

data class RawSample(
    val totalTicks: Long,
    val idleTicks: Long,
    val cpus: Int,
    val memory: Map<String, Long>,
    val processes: List<RawProcess>,
)

class ProcessMonitor(private val session: Session) {

    private var previous: RawSample? = null
    private var containerNames: Map<String, String> = emptyMap()
    private var resolvedContainers: Set<String> = emptySet()

    fun sample(): ProcessSnapshot {
        val before = previous ?: read().also { Thread.sleep(FIRST_INTERVAL_MILLIS) }
        val current = read()
        previous = current
        val containers = current.processes.mapNotNullTo(mutableSetOf()) { it.containerId }
        if (!resolvedContainers.containsAll(containers)) {
            val result = RemoteCommand.run(session, "docker ps --no-trunc --format '{{.ID}} {{.Names}}'")
            if (result.isSuccess) containerNames = parseContainerNames(result.stdout)
            resolvedContainers = containers
        }
        return snapshot(before, current, containerNames)
    }

    private fun read(): RawSample {
        val sample = parse(RemoteCommand.run(session, "sh -s", stdin = SCRIPT).stdout)
        check(sample.totalTicks > 0 && sample.processes.isNotEmpty()) { "Sunucudan işlem bilgisi okunamadı." }
        return sample
    }

    companion object {
        private const val FIRST_INTERVAL_MILLIS = 1_000L
        private const val KTHREADD_PID = 2
        private const val SHORT_ID_LENGTH = 12
        private val WHITESPACE = Regex("\\s+")
        private val CONTAINER_ID = Regex("[0-9a-f]{64}")

        const val SCRIPT = """
cd /proc || exit 1
echo "@info"
echo "cpus=$(nproc 2>/dev/null || getconf _NPROCESSORS_ONLN)"
echo "page=$(getconf PAGESIZE 2>/dev/null || echo 4096)"
echo "@cpu"
head -n 1 stat
echo "@stat"
grep . [0-9]*/stat 2>/dev/null
echo "@mem"
grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' meminfo
echo "@statm"
grep . [0-9]*/statm 2>/dev/null
echo "@cgroup"
grep -E '^0::|name=systemd' [0-9]*/cgroup 2>/dev/null
echo "@ps"
{ ps -eo pid=,user:32=,args= 2>/dev/null || ps -o pid,user,args 2>/dev/null; } | cut -c1-500
"""

        fun parse(output: String): RawSample {
            val sections = mutableMapOf<String, MutableList<String>>()
            var section = mutableListOf<String>()
            output.lineSequence().forEach { line ->
                if (line.startsWith("@")) section = sections.getOrPut(line.trim()) { mutableListOf() } else section += line
            }
            fun lines(name: String): List<String> = sections["@$name"].orEmpty()
            fun byPid(name: String): List<Pair<Int, String>> = lines(name).mapNotNull { line ->
                val pid = line.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                pid to line.substringAfter(':')
            }

            val info = lines("info").associate { it.substringBefore('=') to it.substringAfter('=').trim() }
            val pageSize = info["page"]?.toLongOrNull() ?: 4096
            val memory = byPid("statm").associate { (pid, value) ->
                val fields = value.trim().split(WHITESPACE)
                pid to ((fields.getOrNull(1)?.toLongOrNull() ?: 0) * pageSize to (fields.getOrNull(2)?.toLongOrNull() ?: 0) * pageSize)
            }
            val cgroups = byPid("cgroup").groupBy({ it.first }, { it.second })
            val owners = lines("ps").mapNotNull { line ->
                val fields = line.trim().split(WHITESPACE, limit = 3)
                val pid = fields[0].toIntOrNull() ?: return@mapNotNull null
                pid to (fields.getOrElse(1) { "" } to fields.getOrElse(2) { "" })
            }.toMap()

            val processes = byPid("stat").mapNotNull { (pid, value) ->
                val nameEnd = value.lastIndexOf(')')
                if (nameEnd < 0) return@mapNotNull null
                val fields = value.substring(nameEnd + 1).trim().split(' ')
                if (fields.size < 20 || pid == KTHREADD_PID || fields[1].toIntOrNull() == KTHREADD_PID) return@mapNotNull null
                val (resident, shared) = memory[pid] ?: return@mapNotNull null
                val (user, command) = owners[pid] ?: ("" to "")
                val paths = cgroups[pid].orEmpty()
                RawProcess(
                    pid = pid,
                    name = fullName(value.substring(value.indexOf('(') + 1, nameEnd), command),
                    ticks = (fields[11].toLongOrNull() ?: 0) + (fields[12].toLongOrNull() ?: 0),
                    startTime = fields[19].toLongOrNull() ?: 0,
                    memoryBytes = resident,
                    sharedBytes = shared.coerceAtMost(resident),
                    user = user,
                    command = command,
                    containerId = paths.firstNotNullOfOrNull { path -> CONTAINER_ID.findAll(path).lastOrNull()?.value },
                    service = paths.firstNotNullOfOrNull { path -> path.split('/').lastOrNull { it.endsWith(".service") }?.removeSuffix(".service") },
                )
            }

            // user nice system idle iowait irq softirq steal; guest time is already part of user.
            val cpu = lines("cpu").firstOrNull().orEmpty().trim().split(WHITESPACE).drop(1).take(8).map { it.toLongOrNull() ?: 0 }
            return RawSample(
                totalTicks = cpu.sum(),
                idleTicks = cpu.getOrElse(3) { 0 } + cpu.getOrElse(4) { 0 },
                cpus = info["cpus"]?.toIntOrNull() ?: 1,
                memory = lines("mem").associate { line ->
                    line.substringBefore(':') to (line.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: 0) * 1024
                },
                processes = processes,
            )
        }

        fun parseContainerNames(output: String): Map<String, String> = output.lineSequence()
            .map { it.trim().split(' ', limit = 2) }
            .filter { it.size == 2 }
            .associate { it[0] to it[1] }

        fun snapshot(before: RawSample, current: RawSample, containerNames: Map<String, String>): ProcessSnapshot {
            val elapsed = (current.totalTicks - before.totalTicks).coerceAtLeast(1)
            val idle = (current.idleTicks - before.idleTicks).coerceIn(0, elapsed)
            val known = before.processes.associateBy { it.pid }
            return ProcessSnapshot(
                cpuPercent = (elapsed - idle) * 100.0 / elapsed,
                cpus = current.cpus,
                memTotal = current.memory["MemTotal"] ?: 0,
                memAvailable = current.memory["MemAvailable"] ?: 0,
                swapTotal = current.memory["SwapTotal"] ?: 0,
                swapFree = current.memory["SwapFree"] ?: 0,
                processes = current.processes.map { process ->
                    val baseline = known[process.pid]?.takeIf { it.startTime == process.startTime }?.ticks ?: 0
                    ProcessUsage(
                        pid = process.pid,
                        name = process.name,
                        user = process.user,
                        command = process.command,
                        owner = when {
                            process.containerId != null ->
                                ProcessOwner(OwnerKind.CONTAINER, containerNames[process.containerId] ?: process.containerId.take(SHORT_ID_LENGTH))
                            process.service != null -> ProcessOwner(OwnerKind.SERVICE, process.service)
                            else -> ProcessOwner(OwnerKind.PROCESS, process.name)
                        },
                        cpuPercent = ((process.ticks - baseline) * 100.0 / elapsed).coerceIn(0.0, 100.0),
                        memoryBytes = process.memoryBytes,
                        sharedBytes = process.sharedBytes,
                    )
                },
            )
        }

        // The kernel truncates process names to 15 characters.
        private fun fullName(shortName: String, command: String): String {
            val executable = command.substringBefore(' ').substringAfterLast('/')
            return if (shortName.length == 15 && executable.startsWith(shortName)) executable else shortName
        }
    }
}
