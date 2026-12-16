package com.quickserveradmin.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class AuthType { PASSWORD, PRIVATE_KEY }

@Serializable
data class Server(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authType: AuthType = AuthType.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val hostKeyFingerprint: String? = null,
    val shortcuts: List<Shortcut> = emptyList(),
    val monitoring: MonitoringSettings = MonitoringSettings(),
    val portForwards: List<PortForwardRule> = emptyList(),
)

@Serializable
data class MonitoringSettings(
    val enabled: Boolean = false,
    val diskThresholdPercent: Int = 90,
    val checkResources: Boolean = true,
    val checkContainers: Boolean = true,
    val checkJenkins: Boolean = true,
)

@Serializable
data class PortForwardRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val localPort: Int,
    val remoteHost: String = "localhost",
    val remotePort: Int,
)
