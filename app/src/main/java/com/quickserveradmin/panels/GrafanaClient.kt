package com.quickserveradmin.panels

import kotlinx.serialization.Serializable
import okhttp3.Credentials

@Serializable
data class GrafanaHealth(val database: String = "", val version: String = "")

@Serializable
data class GrafanaDashboard(val uid: String, val title: String, val url: String, val folderTitle: String? = null, val tags: List<String> = emptyList())

@Serializable
data class GrafanaAlert(val labels: Map<String, String> = emptyMap(), val annotations: Map<String, String> = emptyMap(), val state: String = "", val activeAt: String? = null) {
    val name: String get() = labels["alertname"] ?: labels.values.firstOrNull() ?: "Uyarı"
}

@Serializable
private data class AlertsEnvelope(val data: AlertsData = AlertsData())

@Serializable
private data class AlertsData(val alerts: List<GrafanaAlert> = emptyList())

class GrafanaClient(baseUrl: String, username: String, secret: String, allowInsecureTls: Boolean) {

    private val http = PanelHttp(baseUrl, allowInsecureTls, "Grafana") {
        when {
            secret.isEmpty() -> emptyMap()
            username.isBlank() -> mapOf("Authorization" to "Bearer $secret")
            else -> mapOf("Authorization" to Credentials.basic(username, secret))
        }
    }

    suspend fun health(): GrafanaHealth = http.get("api/health")

    suspend fun dashboards(): List<GrafanaDashboard> = http.get<List<GrafanaDashboard>>("api/search?type=dash-db").sortedBy { it.title.lowercase() }

    suspend fun alerts(): List<GrafanaAlert> = runCatching {
        http.get<AlertsEnvelope>("api/prometheus/grafana/api/v1/alerts").data.alerts
    }.getOrElse { if (it is PanelException && it.code == 404) emptyList() else throw it }
}
