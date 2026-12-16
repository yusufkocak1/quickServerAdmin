package com.quickserveradmin.monitor

import com.jcraft.jsch.Session
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.data.ShortcutType
import com.quickserveradmin.jenkins.JenkinsClient
import com.quickserveradmin.portainer.PortainerClient
import com.quickserveradmin.ssh.PortForwarder
import com.quickserveradmin.ssh.ServerStatsCollector
import com.quickserveradmin.ssh.SshConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MonitorCollector {

    suspend fun check(server: Server, now: Long = System.currentTimeMillis()): ServerCheck = withContext(Dispatchers.IO) {
        val settings = server.monitoring
        val latency = ServerStatsCollector.measureReachability(server.host, server.port)
        if (latency == null) {
            return@withContext ServerCheck(server.id, server.name, now, reachable = false)
        }
        val errors = mutableListOf<String>()
        val portainer = server.shortcuts.firstOrNull { it.type == ShortcutType.PORTAINER }?.takeIf { settings.checkContainers }
        val jenkins = server.shortcuts.firstOrNull { it.type == ShortcutType.JENKINS }?.takeIf { settings.checkJenkins }
        val needsSsh = settings.checkResources || portainer?.useTunnel == true || jenkins?.useTunnel == true

        var session: Session? = null
        var diskPercent: Int? = null
        var memoryPercent: Int? = null
        var cpuPercent: Int? = null
        var containers: List<ContainerSnapshot>? = null
        var builds: List<JenkinsSnapshot>? = null
        try {
            if (needsSsh) {
                session = runCatching { SshConnector.connect(server).session }
                    .onFailure { errors += "SSH: ${SshConnector.describe(it)}" }
                    .getOrNull()
            }
            val forwarder = session?.let { PortForwarder(it) }
            if (settings.checkResources && session != null) {
                runCatching { ServerStatsCollector.collect(session) }
                    .onSuccess { stats ->
                        if (stats.diskTotal > 0) diskPercent = (stats.diskUsed * 100 / stats.diskTotal).toInt()
                        if (stats.memTotal > 0) memoryPercent = (stats.memUsed * 100 / stats.memTotal).toInt()
                        cpuPercent = (stats.load1 * 100 / stats.cpus.coerceAtLeast(1)).toInt().coerceIn(0, 100)
                    }
                    .onFailure { errors += "Kaynak: ${it.message}" }
            }
            if (portainer != null) {
                runCatching {
                    val client = PortainerClient(baseUrl(portainer, forwarder), portainer.username, portainer.password, portainer.useTunnel || portainer.allowInsecureTls)
                    val endpoint = client.endpoints().firstOrNull { it.isDocker } ?: return@runCatching null
                    client.containers(endpoint.id).map { ContainerSnapshot(it.name, it.rawState.lowercase()) }
                }.onSuccess { containers = it }.onFailure { errors += "Portainer: ${it.message}" }
            }
            if (jenkins != null) {
                runCatching {
                    val client = JenkinsClient(baseUrl(jenkins, forwarder), jenkins.username, jenkins.password, jenkins.useTunnel || jenkins.allowInsecureTls)
                    collectJenkins { path -> client.jobs(path) }
                }.onSuccess { builds = it }.onFailure { errors += "Jenkins: ${it.message}" }
            }
        } finally {
            session?.disconnect()
        }
        ServerCheck(server.id, server.name, now, true, latency, diskPercent, memoryPercent, cpuPercent, containers, builds, errors)
    }

    suspend fun collectJenkins(
        maxDepth: Int = 2,
        maxJobs: Int = 40,
        listJobs: suspend (List<String>) -> List<com.quickserveradmin.jenkins.JenkinsJob>,
    ): List<JenkinsSnapshot> {
        val result = mutableListOf<JenkinsSnapshot>()
        suspend fun walk(path: List<String>, depth: Int) {
            for (job in listJobs(path)) {
                if (result.size >= maxJobs) return
                if (job.isFolder) {
                    if (depth < maxDepth) runCatching { walk(path + job.name, depth + 1) }
                    continue
                }
                val build = job.lastBuild ?: continue
                val name = (path + job.name).joinToString(" / ") { java.net.URLDecoder.decode(it, "UTF-8") }
                result += JenkinsSnapshot(
                    job = name,
                    number = build.number,
                    result = if (build.building) null else build.result,
                    timestamp = build.timestamp,
                    building = build.building,
                    durationMillis = build.duration,
                )
            }
        }
        walk(emptyList(), 0)
        return result
    }

    private fun baseUrl(shortcut: Shortcut, forwarder: PortForwarder?): String = when {
        !shortcut.useTunnel -> shortcut.url
        forwarder != null -> forwarder.localUrlFor(shortcut.url)
        else -> throw IllegalStateException("SSH tüneli kurulamadı")
    }
}
