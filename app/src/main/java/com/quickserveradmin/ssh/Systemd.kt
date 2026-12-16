package com.quickserveradmin.ssh

data class SystemdService(
    val name: String,
    val load: String,
    val active: String,
    val sub: String,
    val description: String,
    val enabledState: String? = null,
) {
    val isRunning: Boolean get() = active == "active" && sub == "running"
    val isFailed: Boolean get() = active == "failed"
    val shortName: String get() = name.removeSuffix(".service")
    val isCritical: Boolean get() = shortName in CRITICAL

    private companion object {
        val CRITICAL = setOf("ssh", "sshd", "systemd-networkd", "NetworkManager", "networking", "systemd-resolved", "dbus")
    }
}

data class ServiceDetails(val properties: Map<String, String>) {
    operator fun get(key: String): String? = properties[key]?.takeIf { it.isNotBlank() && it != "[not set]" }
}

enum class ServiceAction(val command: String, val label: String) {
    START("start", "başlatıldı"),
    STOP("stop", "durduruldu"),
    RESTART("restart", "yeniden başlatıldı"),
    ENABLE("enable", "açılışta başlayacak"),
    DISABLE("disable", "açılışta başlamayacak"),
}

class SystemdClient(private val session: com.jcraft.jsch.Session, private val privileged: Privileged) {

    fun list(): List<SystemdService> {
        val units = RemoteCommand.run(session, "systemctl list-units --type=service --all --no-legend --plain --no-pager")
        if (!units.isSuccess) throw IllegalStateException(Privileged.describeFailure(units))
        val files = RemoteCommand.run(session, "systemctl list-unit-files --type=service --no-legend --no-pager")
        return merge(parseUnits(units.stdout), parseUnitFiles(files.stdout))
    }

    fun details(name: String): ServiceDetails {
        val result = RemoteCommand.run(
            session,
            "systemctl show ${RemoteCommand.quote(name)} --no-pager -p " +
                "Id,Description,ActiveState,SubState,UnitFileState,MainPID,MemoryCurrent,ActiveEnterTimestamp,FragmentPath,NRestarts",
        )
        if (!result.isSuccess) throw IllegalStateException(Privileged.describeFailure(result))
        return ServiceDetails(parseProperties(result.stdout))
    }

    fun perform(name: String, action: ServiceAction) {
        val result = privileged.run("systemctl ${action.command} ${RemoteCommand.quote(name)}")
        if (!result.isSuccess) throw IllegalStateException(Privileged.describeFailure(result))
    }

    fun logs(name: String, lines: Int = 300): String {
        val command = "journalctl -u ${RemoteCommand.quote(name)} -n $lines --no-pager -o short-iso"
        val direct = RemoteCommand.run(session, command)
        if (direct.isSuccess && !direct.stdout.contains("No journal files were opened due to insufficient permissions")) return direct.stdout
        val elevated = privileged.run(command)
        if (!elevated.isSuccess) throw IllegalStateException(Privileged.describeFailure(elevated))
        return elevated.stdout
    }

    companion object {
        fun parseUnits(output: String): List<SystemdService> = output.lineSequence()
            .map { it.trim().removePrefix("●").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"), limit = 5)
                if (parts.size < 4 || !parts[0].endsWith(".service")) return@mapNotNull null
                SystemdService(parts[0], parts[1], parts[2], parts[3], parts.getOrElse(4) { "" })
            }
            .toList()

        fun parseUnitFiles(output: String): Map<String, String> = output.lineSequence()
            .map { it.trim().split(Regex("\\s+")) }
            .filter { it.size >= 2 && it[0].endsWith(".service") }
            .associate { it[0] to it[1] }

        fun merge(units: List<SystemdService>, files: Map<String, String>): List<SystemdService> {
            val known = units.associateBy { it.name }
            val inactiveFromFiles = files
                .filterKeys { it !in known && !it.contains("@") }
                .filterValues { it == "enabled" || it == "disabled" }
                .map { (name, state) -> SystemdService(name, "loaded", "inactive", "dead", "", state) }
            return (units.map { it.copy(enabledState = files[it.name]) } + inactiveFromFiles).sortedBy { it.name.lowercase() }
        }

        fun parseProperties(output: String): Map<String, String> = output.lineSequence()
            .mapNotNull { line -> line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 1) } }
            .toMap()
    }
}
