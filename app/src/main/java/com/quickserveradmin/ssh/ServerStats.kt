package com.quickserveradmin.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Session
import java.net.InetSocketAddress
import java.net.Socket

data class ServerStats(
    val hostname: String,
    val os: String,
    val load1: Double,
    val cpus: Int,
    val memTotal: Long,
    val memAvailable: Long,
    val diskTotal: Long,
    val diskUsed: Long,
    val uptimeSeconds: Long,
    val dockerRunning: Int?,
) {
    val memUsed: Long get() = (memTotal - memAvailable).coerceAtLeast(0)
}

object ServerStatsCollector {

    const val SCRIPT = """
echo "host=$(hostname 2>/dev/null)"
echo "os=$( (. /etc/os-release 2>/dev/null && echo "${'$'}PRETTY_NAME") || uname -sr)"
echo "load=$(cut -d' ' -f1 /proc/loadavg 2>/dev/null)"
echo "cpus=$(nproc 2>/dev/null || getconf _NPROCESSORS_ONLN)"
echo "mem=$(awk '/^MemTotal:/{t=${'$'}2} /^MemAvailable:/{a=${'$'}2} END{print t*1024" "a*1024}' /proc/meminfo 2>/dev/null)"
echo "disk=$(df -P -k / 2>/dev/null | awk 'NR==2{print ${'$'}2*1024" "${'$'}3*1024}')"
echo "uptime=$(cut -d' ' -f1 /proc/uptime 2>/dev/null)"
if command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then echo "docker=$(docker ps -q | wc -l)"; fi
"""

    fun collect(session: Session): ServerStats {
        val channel = session.openChannel("exec") as ChannelExec
        channel.setCommand("sh -s")
        val output = channel.inputStream
        val input = channel.outputStream
        channel.connect(10_000)
        try {
            input.write(SCRIPT.toByteArray())
            input.close()
            return parse(output.bufferedReader().readText())
        } finally {
            channel.disconnect()
        }
    }

    fun parse(output: String): ServerStats {
        val values = output.lineSequence()
            .mapNotNull { line -> line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 1).trim() } }
            .toMap()
        fun pair(key: String) = values[key]?.split(' ')?.mapNotNull { it.toDoubleOrNull()?.toLong() }.orEmpty()
        val mem = pair("mem")
        val disk = pair("disk")
        return ServerStats(
            hostname = values["host"].orEmpty(),
            os = values["os"].orEmpty(),
            load1 = values["load"]?.toDoubleOrNull() ?: 0.0,
            cpus = values["cpus"]?.toIntOrNull() ?: 1,
            memTotal = mem.getOrElse(0) { 0 },
            memAvailable = mem.getOrElse(1) { 0 },
            diskTotal = disk.getOrElse(0) { 0 },
            diskUsed = disk.getOrElse(1) { 0 },
            uptimeSeconds = values["uptime"]?.toDoubleOrNull()?.toLong() ?: 0,
            dockerRunning = values["docker"]?.trim()?.toIntOrNull(),
        )
    }

    fun measureReachability(host: String, port: Int, timeoutMillis: Int = 5_000): Long? = try {
        Socket().use { socket ->
            val start = System.nanoTime()
            socket.connect(InetSocketAddress(host, port), timeoutMillis)
            (System.nanoTime() - start) / 1_000_000
        }
    } catch (_: Exception) {
        null
    }
}
