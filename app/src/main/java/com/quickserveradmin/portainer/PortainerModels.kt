package com.quickserveradmin.portainer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PortainerEndpoint(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String,
    @SerialName("Type") val type: Int = 0,
    @SerialName("Status") val status: Int = 0,
    @SerialName("URL") val url: String = "",
) {
    val isUp: Boolean get() = status == 1
    val isDocker: Boolean get() = type in DOCKER_ENDPOINT_TYPES
}

private val DOCKER_ENDPOINT_TYPES = setOf(1, 2, 4)

enum class ContainerState { RUNNING, PAUSED, RESTARTING, EXITED, DEAD, CREATED, UNKNOWN }

@Serializable
data class DockerContainer(
    @SerialName("Id") val id: String,
    @SerialName("Names") val names: List<String> = emptyList(),
    @SerialName("Image") val image: String = "",
    @SerialName("State") val rawState: String = "",
    @SerialName("Status") val status: String = "",
    @SerialName("Labels") val labels: Map<String, String> = emptyMap(),
) {
    val name: String get() = names.firstOrNull()?.removePrefix("/") ?: id.take(12)
    val stack: String? get() = labels["com.docker.compose.project"]
    val isPortainer: Boolean get() = image.contains("portainer/portainer")

    val state: ContainerState
        get() = when (rawState.lowercase()) {
            "running" -> ContainerState.RUNNING
            "paused" -> ContainerState.PAUSED
            "restarting" -> ContainerState.RESTARTING
            "exited" -> ContainerState.EXITED
            "dead" -> ContainerState.DEAD
            "created" -> ContainerState.CREATED
            else -> ContainerState.UNKNOWN
        }
}

@Serializable
data class PortainerStack(
    @SerialName("Id") val id: Int,
    @SerialName("Name") val name: String,
    @SerialName("EndpointId") val endpointId: Int = 0,
    @SerialName("Status") val status: Int = 0,
    @SerialName("Type") val type: Int = 0,
) {
    val isActive: Boolean get() = status == 1
}

data class StackOverview(val name: String, val managed: PortainerStack?, val containers: List<DockerContainer>) {
    val runningCount: Int get() = containers.count { it.state == ContainerState.RUNNING }
    val isExternal: Boolean get() = managed == null
    val isActive: Boolean get() = managed?.isActive ?: (runningCount > 0)
    val containsPortainer: Boolean get() = containers.any { it.isPortainer }
}

enum class ContainerAction(val path: String) { START("start"), STOP("stop"), RESTART("restart") }

@Serializable
internal data class AuthRequest(@SerialName("Username") val username: String, @SerialName("Password") val password: String)

@Serializable
internal data class AuthResponse(val jwt: String)

@Serializable
internal data class PortainerError(val message: String? = null, val details: String? = null)

@Serializable
internal data class ExecCreateRequest(
    @SerialName("AttachStdin") val attachStdin: Boolean = true,
    @SerialName("AttachStdout") val attachStdout: Boolean = true,
    @SerialName("AttachStderr") val attachStderr: Boolean = true,
    @SerialName("Tty") val tty: Boolean = true,
    @SerialName("Cmd") val cmd: List<String>,
    @SerialName("Env") val env: List<String> = listOf("TERM=xterm-256color"),
)

@Serializable
internal data class ExecCreateResponse(@SerialName("Id") val id: String)

@Serializable
internal data class ContainerInspect(@SerialName("Config") val config: ContainerConfig = ContainerConfig())

@Serializable
internal data class ContainerConfig(@SerialName("Tty") val tty: Boolean = false)
