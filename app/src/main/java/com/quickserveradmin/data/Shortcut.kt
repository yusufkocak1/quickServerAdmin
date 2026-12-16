package com.quickserveradmin.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ShortcutType(val label: String, val scheme: String, val port: Int?) {
    PORTAINER("Portainer", "https", 9443),
    JENKINS("Jenkins", "http", 8080),
    GRAFANA("Grafana", "http", 3000),
    UPTIME_KUMA("Uptime Kuma", "http", 3001),
    PROXY_MANAGER("Nginx Proxy Manager", "http", 81),
    OTHER("Diğer", "https", null);

    val hasNativeScreen: Boolean get() = this == PORTAINER || this == JENKINS

    fun defaultUrl(host: String) = if (port == null) "$scheme://$host" else "$scheme://$host:$port"
}

@Serializable
data class Shortcut(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ShortcutType = ShortcutType.OTHER,
    val url: String,
    val useTunnel: Boolean = false,
    val username: String = "",
    val password: String = "",
    val autoLogin: Boolean = true,
    val allowInsecureTls: Boolean = false,
) {
    val hasCredentials get() = password.isNotEmpty()
}
