package com.quickserveradmin.jenkins

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

enum class JenkinsStatus { SUCCESS, FAILURE, UNSTABLE, ABORTED, NOT_BUILT, DISABLED, RUNNING, UNKNOWN }

@Serializable
data class JenkinsBuild(
    val number: Int,
    val result: String? = null,
    val building: Boolean = false,
    val timestamp: Long = 0,
    val duration: Long = 0,
    val estimatedDuration: Long = 0,
) {
    val status: JenkinsStatus
        get() = if (building) JenkinsStatus.RUNNING else when (result) {
            "SUCCESS" -> JenkinsStatus.SUCCESS
            "FAILURE" -> JenkinsStatus.FAILURE
            "UNSTABLE" -> JenkinsStatus.UNSTABLE
            "ABORTED" -> JenkinsStatus.ABORTED
            "NOT_BUILT" -> JenkinsStatus.NOT_BUILT
            else -> JenkinsStatus.UNKNOWN
        }
}

@Serializable
data class JenkinsJob(
    val name: String,
    val displayName: String? = null,
    val color: String? = null,
    @SerialName("_class") val type: String = "",
    val lastBuild: JenkinsBuild? = null,
) {
    val isFolder: Boolean
        get() = color == null && (type.endsWith("Folder") || type.contains("MultiBranchProject"))

    val status: JenkinsStatus get() = statusFromColor(color)

    val title: String get() = displayName ?: name
}

@Serializable
data class JenkinsParameter(
    val name: String,
    val type: String = "",
    val description: String? = null,
    val choices: List<String>? = null,
    val defaultParameterValue: DefaultParameterValue? = null,
) {
    val kind: Kind
        get() = when {
            type.startsWith("Boolean") -> Kind.BOOLEAN
            type.startsWith("Choice") || !choices.isNullOrEmpty() -> Kind.CHOICE
            type.startsWith("Password") -> Kind.PASSWORD
            type.startsWith("Text") -> Kind.TEXT
            else -> Kind.STRING
        }

    val defaultValue: String
        get() {
            val value = defaultParameterValue?.value as? JsonPrimitive ?: return choices?.firstOrNull().orEmpty()
            return value.booleanOrNull?.toString() ?: value.content
        }

    enum class Kind { STRING, TEXT, PASSWORD, BOOLEAN, CHOICE }
}

@Serializable
data class DefaultParameterValue(val value: JsonElement? = null)

@Serializable
data class JobProperty(val parameterDefinitions: List<JenkinsParameter> = emptyList())

@Serializable
data class JenkinsJobDetail(
    val name: String,
    val displayName: String? = null,
    val description: String? = null,
    val color: String? = null,
    val buildable: Boolean = true,
    val inQueue: Boolean = false,
    val builds: List<JenkinsBuild> = emptyList(),
    val property: List<JobProperty> = emptyList(),
) {
    val parameters: List<JenkinsParameter> get() = property.flatMap { it.parameterDefinitions }
    val status: JenkinsStatus get() = statusFromColor(color)
    val title: String get() = displayName ?: name
}

@Serializable
internal data class JobList(val jobs: List<JenkinsJob> = emptyList())

@Serializable
internal data class QueueItem(val cancelled: Boolean = false, val executable: QueueExecutable? = null)

@Serializable
internal data class QueueExecutable(val number: Int)

@Serializable
internal data class Crumb(val crumbRequestField: String, val crumb: String)

data class ConsoleChunk(val text: String, val nextStart: Long, val hasMore: Boolean)

internal fun statusFromColor(color: String?): JenkinsStatus = when {
    color == null -> JenkinsStatus.UNKNOWN
    color.endsWith("_anime") -> JenkinsStatus.RUNNING
    color == "blue" || color == "green" -> JenkinsStatus.SUCCESS
    color == "red" -> JenkinsStatus.FAILURE
    color == "yellow" -> JenkinsStatus.UNSTABLE
    color == "aborted" -> JenkinsStatus.ABORTED
    color == "disabled" -> JenkinsStatus.DISABLED
    color == "notbuilt" || color == "grey" || color == "nobuilt" -> JenkinsStatus.NOT_BUILT
    else -> JenkinsStatus.UNKNOWN
}
