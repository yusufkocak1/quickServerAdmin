package com.quickserveradmin.monitor

import com.quickserveradmin.data.MonitoringSettings
import kotlinx.serialization.Serializable

@Serializable
data class ContainerSnapshot(val name: String, val state: String)

@Serializable
data class JenkinsSnapshot(
    val job: String,
    val number: Int,
    val result: String?,
    val timestamp: Long = 0,
    val building: Boolean = false,
    val durationMillis: Long = 0,
)

@Serializable
data class ServerCheck(
    val serverId: String,
    val serverName: String,
    val checkedAt: Long,
    val reachable: Boolean,
    val latencyMillis: Long? = null,
    val diskPercent: Int? = null,
    val memoryPercent: Int? = null,
    val cpuPercent: Int? = null,
    val containers: List<ContainerSnapshot>? = null,
    val jenkins: List<JenkinsSnapshot>? = null,
    val errors: List<String> = emptyList(),
)

@Serializable
data class HistoryPoint(
    val time: Long,
    val reachable: Boolean,
    val latencyMillis: Long? = null,
    val cpuPercent: Int? = null,
    val memoryPercent: Int? = null,
    val diskPercent: Int? = null,
)

@Serializable
data class MonitorState(
    val checks: Map<String, ServerCheck> = emptyMap(),
    val history: Map<String, List<HistoryPoint>> = emptyMap(),
) {
    fun record(check: ServerCheck, limit: Int = 48): MonitorState {
        val point = HistoryPoint(check.checkedAt, check.reachable, check.latencyMillis, check.cpuPercent, check.memoryPercent, check.diskPercent)
        val updated = (history[check.serverId].orEmpty() + point).takeLast(limit)
        return copy(checks = checks + (check.serverId to check), history = history + (check.serverId to updated))
    }

    fun retain(ids: Set<String>) = copy(checks = checks.filterKeys { it in ids }, history = history.filterKeys { it in ids })
}

enum class AlertLevel { CRITICAL, WARNING, RECOVERED }

data class MonitorAlert(val serverId: String, val key: String, val level: AlertLevel, val title: String, val message: String)

object MonitorRules {

    fun evaluate(settings: MonitoringSettings, previous: ServerCheck?, current: ServerCheck): List<MonitorAlert> {
        val alerts = mutableListOf<MonitorAlert>()
        val name = current.serverName
        val id = current.serverId

        if (!current.reachable && previous?.reachable != false) {
            alerts += MonitorAlert(id, "reach", AlertLevel.CRITICAL, "$name erişilemiyor", "Sunucuya bağlantı kurulamadı.")
        }
        if (current.reachable && previous?.reachable == false) {
            alerts += MonitorAlert(id, "reach", AlertLevel.RECOVERED, "$name tekrar erişilebilir", "Sunucu yeniden yanıt veriyor.")
        }

        val threshold = settings.diskThresholdPercent
        val disk = current.diskPercent
        val previousDisk = previous?.diskPercent
        if (disk != null && disk >= threshold && (previousDisk == null || previousDisk < threshold)) {
            alerts += MonitorAlert(id, "disk", AlertLevel.WARNING, "$name diski %$disk dolu", "Disk eşiği (%$threshold) aşıldı.")
        }
        if (disk != null && disk < threshold && previousDisk != null && previousDisk >= threshold) {
            alerts += MonitorAlert(id, "disk", AlertLevel.RECOVERED, "$name disk kullanımı normale döndü", "Disk %$disk dolu.")
        }

        val before = previous?.containers?.associateBy { it.name }
        current.containers?.forEach { container ->
            val old = before?.get(container.name) ?: return@forEach
            when {
                old.state == "running" && (container.state == "exited" || container.state == "dead") ->
                    alerts += MonitorAlert(id, "container:${container.name}", AlertLevel.CRITICAL, "${container.name} durdu", "$name üzerindeki konteyner çalışmıyor.")
                container.state == "restarting" && old.state != "restarting" ->
                    alerts += MonitorAlert(id, "container:${container.name}", AlertLevel.WARNING, "${container.name} sürekli yeniden başlıyor", "$name üzerindeki konteyner kararsız.")
                container.state == "running" && old.state != "running" ->
                    alerts += MonitorAlert(id, "container:${container.name}", AlertLevel.RECOVERED, "${container.name} tekrar çalışıyor", name)
            }
        }

        val lastBuilds = previous?.jenkins?.associateBy { it.job }
        current.jenkins?.forEach { build ->
            val old = lastBuilds?.get(build.job) ?: return@forEach
            val isNewResult = build.number > old.number || (build.number == old.number && old.result == null && build.result != null)
            if (isNewResult && build.result == "FAILURE") {
                alerts += MonitorAlert(id, "jenkins:${build.job}", AlertLevel.CRITICAL, "${build.job} #${build.number} başarısız", "Jenkins build'i hata verdi.")
            }
        }
        return alerts
    }
}
