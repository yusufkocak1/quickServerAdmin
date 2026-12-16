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
    @SerialName("Env") val env: List<StackEnv>? = null,
    @SerialName("GitConfig") val gitConfig: kotlinx.serialization.json.JsonElement? = null,
) {
    val isActive: Boolean get() = status == 1
    val isGit: Boolean get() = gitConfig != null && gitConfig !is kotlinx.serialization.json.JsonNull
}

@Serializable
data class StackEnv(@SerialName("name") val name: String, @SerialName("value") val value: String = "")

@Serializable
internal data class StackFile(@SerialName("StackFileContent") val content: String = "")

@Serializable
internal data class StackUpdateRequest(
    @SerialName("StackFileContent") val content: String,
    @SerialName("Env") val env: List<StackEnv>,
    @SerialName("Prune") val prune: Boolean = false,
    @SerialName("PullImage") val pullImage: Boolean = true,
)

@Serializable
internal data class GitRedeployRequest(
    @SerialName("Env") val env: List<StackEnv>,
    @SerialName("Prune") val prune: Boolean = false,
    @SerialName("PullImage") val pullImage: Boolean = true,
)

data class ContainerStats(val cpuPercent: Double, val memoryUsed: Long, val memoryLimit: Long, val networkRx: Long, val networkTx: Long)

@Serializable
internal data class RawStats(
    @SerialName("cpu_stats") val cpu: RawCpu = RawCpu(),
    @SerialName("precpu_stats") val precpu: RawCpu = RawCpu(),
    @SerialName("memory_stats") val memory: RawMemory = RawMemory(),
    @SerialName("networks") val networks: Map<String, RawNetwork>? = null,
)

@Serializable
internal data class RawCpu(
    @SerialName("cpu_usage") val usage: RawCpuUsage = RawCpuUsage(),
    @SerialName("system_cpu_usage") val system: Long = 0,
    @SerialName("online_cpus") val onlineCpus: Int = 0,
)

@Serializable
internal data class RawCpuUsage(
    @SerialName("total_usage") val total: Long = 0,
    @SerialName("percpu_usage") val perCpu: List<Long>? = null,
)

@Serializable
internal data class RawMemory(
    @SerialName("usage") val usage: Long = 0,
    @SerialName("limit") val limit: Long = 0,
    @SerialName("stats") val stats: Map<String, Long> = emptyMap(),
)

@Serializable
internal data class RawNetwork(@SerialName("rx_bytes") val rx: Long = 0, @SerialName("tx_bytes") val tx: Long = 0)

@Serializable
data class DockerImage(
    @SerialName("Id") val id: String,
    @SerialName("RepoTags") val repoTags: List<String>? = null,
    @SerialName("Size") val size: Long = 0,
    @SerialName("Created") val created: Long = 0,
    @SerialName("Containers") val containers: Int = -1,
) {
    val title: String get() = repoTags?.firstOrNull { it != "<none>:<none>" } ?: id.removePrefix("sha256:").take(12)
}

@Serializable
data class PruneResult(
    @SerialName("ImagesDeleted") val deleted: List<kotlinx.serialization.json.JsonElement>? = null,
    @SerialName("SpaceReclaimed") val spaceReclaimed: Long = 0,
)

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
