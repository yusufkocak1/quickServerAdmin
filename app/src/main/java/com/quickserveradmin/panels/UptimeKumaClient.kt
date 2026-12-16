package com.quickserveradmin.panels

import okhttp3.Credentials

enum class KumaStatus { UP, DOWN, PENDING, MAINTENANCE, UNKNOWN }

data class KumaMonitor(
    val name: String,
    val type: String,
    val target: String,
    val status: KumaStatus,
    val responseMillis: Long?,
    val certDaysRemaining: Int?,
)

class UptimeKumaClient(baseUrl: String, username: String, secret: String, allowInsecureTls: Boolean) {

    private val http = PanelHttp(baseUrl, allowInsecureTls, "Uptime Kuma") {
        if (secret.isEmpty()) emptyMap() else mapOf("Authorization" to Credentials.basic(username, secret))
    }

    suspend fun monitors(): List<KumaMonitor> = parseMetrics(http.text("metrics"))

    companion object {
        private val LINE = Regex("""^(\w+)\{(.*)\}\s+(-?[0-9.eE+]+)$""")
        private val LABEL = Regex("""(\w+)="((?:[^"\\]|\\.)*)"""")

        fun parseMetrics(text: String): List<KumaMonitor> {
            data class Partial(var type: String = "", var target: String = "", var status: KumaStatus = KumaStatus.UNKNOWN, var response: Long? = null, var cert: Int? = null)
            val monitors = linkedMapOf<String, Partial>()
            text.lineSequence().forEach { line ->
                val match = LINE.matchEntire(line.trim()) ?: return@forEach
                val (metric, labelText, value) = match.destructured
                if (!metric.startsWith("monitor_")) return@forEach
                val labels = LABEL.findAll(labelText).associate { it.groupValues[1] to it.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\") }
                val name = labels["monitor_name"] ?: return@forEach
                val entry = monitors.getOrPut(name) { Partial() }
                entry.type = labels["monitor_type"] ?: entry.type
                val target = labels["monitor_url"]?.takeIf { it.isNotBlank() && it != "null" && it != "https://" }
                    ?: labels["monitor_hostname"]?.takeIf { it != "null" }?.let { host ->
                        labels["monitor_port"]?.takeIf { it != "null" }?.let { "$host:$it" } ?: host
                    }
                if (target != null) entry.target = target
                val number = value.toDoubleOrNull() ?: return@forEach
                when (metric) {
                    "monitor_status" -> entry.status = when (number.toInt()) {
                        1 -> KumaStatus.UP
                        0 -> KumaStatus.DOWN
                        2 -> KumaStatus.PENDING
                        3 -> KumaStatus.MAINTENANCE
                        else -> KumaStatus.UNKNOWN
                    }
                    "monitor_response_time" -> entry.response = number.toLong().takeIf { it >= 0 }
                    "monitor_cert_days_remaining" -> entry.cert = number.toInt()
                }
            }
            return monitors.map { (name, p) -> KumaMonitor(name, p.type, p.target, p.status, p.response, p.cert) }
        }
    }
}
