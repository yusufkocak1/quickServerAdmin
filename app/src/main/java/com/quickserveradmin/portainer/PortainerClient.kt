package com.quickserveradmin.portainer

import com.quickserveradmin.net.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.nio.ByteBuffer

class PortainerException(message: String, val code: Int = 0) : IOException(message)

class PortainerClient(
    baseUrl: String,
    private val username: String,
    private val secret: String,
    allowInsecureTls: Boolean,
) {
    private val base = baseUrl.trim().trimEnd('/') + "/"
    private val useApiKey = username.isBlank()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

    @Volatile
    private var jwt: String? = null

    private val http = HttpClients.build(allowInsecureTls, base.toHttpUrlOrNull()?.host, useCookies = false, authHeaders = ::authHeaders)

    private fun authHeaders(): Map<String, String> = when {
        useApiKey -> mapOf("X-API-Key" to secret)
        jwt != null -> mapOf("Authorization" to "Bearer $jwt")
        else -> emptyMap()
    }

    suspend fun endpoints(): List<PortainerEndpoint> = get("api/endpoints")

    suspend fun containers(endpointId: Int): List<DockerContainer> =
        get("api/endpoints/$endpointId/docker/containers/json?all=1")

    suspend fun stacks(): List<PortainerStack> = get("api/stacks")

    suspend fun stackOverview(endpointId: Int): List<StackOverview> {
        val containers = containers(endpointId)
        val managed = stacks().filter { it.endpointId == endpointId }
        val byProject = containers.filter { it.stack != null }.groupBy { it.stack!!.lowercase() }
        val managedItems = managed.map { StackOverview(it.name, it, byProject[it.name.lowercase()].orEmpty()) }
        val managedNames = managed.map { it.name.lowercase() }.toSet()
        val externalItems = byProject.filterKeys { it !in managedNames }
            .map { (_, members) -> StackOverview(members.first().stack!!, null, members) }
        return (managedItems + externalItems).sortedBy { it.name.lowercase() }
    }

    suspend fun startStack(endpointId: Int, stack: StackOverview) {
        stack.managed?.let { return startStack(it) }
        stack.containers.filter { it.state != ContainerState.RUNNING }
            .forEach { containerAction(endpointId, it.id, ContainerAction.START) }
    }

    suspend fun stopStack(endpointId: Int, stack: StackOverview) {
        stack.managed?.let { return stopStack(it) }
        stack.containers.filter { it.state == ContainerState.RUNNING || it.state == ContainerState.RESTARTING }
            .forEach { containerAction(endpointId, it.id, ContainerAction.STOP) }
    }

    suspend fun stats(endpointId: Int, containerId: String): ContainerStats {
        val raw = get<RawStats>("api/endpoints/$endpointId/docker/containers/$containerId/stats?stream=false")
        return computeStats(raw)
    }

    suspend fun images(endpointId: Int): List<DockerImage> =
        get<List<DockerImage>>("api/endpoints/$endpointId/docker/images/json").sortedByDescending { it.size }

    suspend fun usedImageIds(endpointId: Int): Set<String> =
        get<List<RawContainerImage>>("api/endpoints/$endpointId/docker/containers/json?all=1").map { it.imageId }.toSet()

    suspend fun pruneUnusedImages(endpointId: Int): PruneResult = withContext(Dispatchers.IO) {
        val filters = java.net.URLEncoder.encode("{\"dangling\":[\"false\"]}", "UTF-8")
        authorized { request("api/endpoints/$endpointId/docker/images/prune?filters=$filters").post(EMPTY_BODY).build() }
            .use { json.decodeFromString<PruneResult>(it.body?.string().orEmpty()) }
    }

    suspend fun stackFile(stack: PortainerStack): String = get<StackFile>("api/stacks/${stack.id}/file").content

    suspend fun updateStack(stack: PortainerStack, content: String, pullImage: Boolean = false) = withContext(Dispatchers.IO) {
        val request = StackUpdateRequest(content, stack.env.orEmpty(), pullImage = pullImage)
        val body = json.encodeToString(StackUpdateRequest.serializer(), request).toRequestBody(JSON)
        authorized { request("api/stacks/${stack.id}?endpointId=${stack.endpointId}").put(body).build() }.close()
    }

    suspend fun redeployGitStack(stack: PortainerStack, pullImage: Boolean = false) = withContext(Dispatchers.IO) {
        val body = json.encodeToString(GitRedeployRequest.serializer(), GitRedeployRequest(stack.env.orEmpty(), pullImage = pullImage)).toRequestBody(JSON)
        authorized { request("api/stacks/${stack.id}/git/redeploy?endpointId=${stack.endpointId}").put(body).build() }.close()
    }

    suspend fun containerAction(endpointId: Int, containerId: String, action: ContainerAction) {
        send("api/endpoints/$endpointId/docker/containers/$containerId/${action.path}", EMPTY_BODY)
    }

    suspend fun startStack(stack: PortainerStack) = send("api/stacks/${stack.id}/start?endpointId=${stack.endpointId}", EMPTY_BODY)

    suspend fun stopStack(stack: PortainerStack) = send("api/stacks/${stack.id}/stop?endpointId=${stack.endpointId}", EMPTY_BODY)

    suspend fun createExec(endpointId: Int, containerId: String, command: List<String>): String = withContext(Dispatchers.IO) {
        val body = json.encodeToString(ExecCreateRequest.serializer(), ExecCreateRequest(cmd = command)).toRequestBody(JSON)
        authorized { request("api/endpoints/$endpointId/docker/containers/$containerId/exec").post(body).build() }
            .use { json.decodeFromString<ExecCreateResponse>(it.body?.string().orEmpty()).id }
    }

    suspend fun resizeExec(endpointId: Int, execId: String, cols: Int, rows: Int) {
        send("api/endpoints/$endpointId/docker/exec/$execId/resize?h=$rows&w=$cols", EMPTY_BODY)
    }

    suspend fun openExecSocket(endpointId: Int, execId: String, listener: WebSocketListener): WebSocket = withContext(Dispatchers.IO) {
        if (!useApiKey && jwt == null) login()
        val request = request("api/websocket/exec?endpointId=$endpointId&id=$execId")
            .apply { authHeaders().forEach { (name, value) -> header(name, value) } }
            .build()
        http.newWebSocket(request, listener)
    }

    suspend fun logs(endpointId: Int, containerId: String, tail: Int = 500): String {
        val inspect = get<ContainerInspect>("api/endpoints/$endpointId/docker/containers/$containerId/json")
        val bytes = withContext(Dispatchers.IO) {
            authorized {
                request("api/endpoints/$endpointId/docker/containers/$containerId/logs?stdout=1&stderr=1&tail=$tail").build()
            }.use { it.body?.bytes() ?: ByteArray(0) }
        }
        val text = if (inspect.config.tty) String(bytes, Charsets.UTF_8) else demultiplex(bytes)
        return ANSI_ESCAPE.replace(text, "")
    }

    private suspend inline fun <reified T> get(path: String): T = withContext(Dispatchers.IO) {
        authorized { request(path).build() }.use { json.decodeFromString<T>(it.body?.string().orEmpty()) }
    }

    private suspend fun send(path: String, body: RequestBody) = withContext(Dispatchers.IO) {
        authorized { request(path).post(body).build() }.close()
    }

    private fun request(path: String) = Request.Builder().url(base + path)

    private fun authorized(build: () -> Request): Response {
        if (!useApiKey && jwt == null) login()
        val response = http.newCall(build()).execute()
        if (response.code == 401 && !useApiKey) {
            response.close()
            login()
            return checked(http.newCall(build()).execute())
        }
        return checked(response)
    }

    private fun login() {
        val body = json.encodeToString(AuthRequest.serializer(), AuthRequest(username, secret)).toRequestBody(JSON)
        http.newCall(Request.Builder().url(base + "api/auth").post(body).build()).execute().use { response ->
            if (response.code == 401 || response.code == 422) throw PortainerException("Portainer kullanıcı adı veya parola hatalı.", response.code)
            checked(response)
            jwt = json.decodeFromString<AuthResponse>(response.body?.string().orEmpty()).jwt
        }
    }

    private fun checked(response: Response): Response {
        if (response.isSuccessful || response.code == 304) return response
        val detail = runCatching { json.decodeFromString<PortainerError>(response.body?.string().orEmpty()) }.getOrNull()
        response.close()
        val message = when (response.code) {
            401 -> if (useApiKey) "Portainer API anahtarı geçersiz." else "Portainer oturumu reddedildi."
            403 -> if (detail?.message?.contains("access denied", ignoreCase = true) == true) {
                "Portainer kullanıcının bu kaynak üzerinde yetkisi yok. Kullanıcıyı Portainer'da yönetici yap (Users → kullanıcı → Administrator) " +
                    "veya bir yöneticinin API anahtarını kullan."
            } else {
                "Portainer isteği reddetti (403)."
            }
            404 -> "Portainer'da bulunamadı."
            409 -> if (detail?.details?.contains("in progress", ignoreCase = true) == true) {
                "Bu stack için başka bir dağıtım sürüyor, biraz sonra tekrar dene."
            } else {
                "Portainer işlemi reddetti (çakışma)"
            }
            else -> "Portainer HTTP ${response.code}"
        } + (detail?.message?.takeIf { it.isNotBlank() && response.code != 403 }?.let { ": $it" } ?: "")
        throw PortainerException(message, response.code)
    }

    @kotlinx.serialization.Serializable
    internal data class RawContainerImage(@kotlinx.serialization.SerialName("ImageID") val imageId: String = "")

    companion object {
        internal fun computeStats(raw: RawStats): ContainerStats {
            val cpuDelta = (raw.cpu.usage.total - raw.precpu.usage.total).toDouble()
            val systemDelta = (raw.cpu.system - raw.precpu.system).toDouble()
            val cpus = raw.cpu.onlineCpus.takeIf { it > 0 } ?: raw.cpu.usage.perCpu?.size ?: 1
            val cpuPercent = if (cpuDelta > 0 && systemDelta > 0) cpuDelta / systemDelta * cpus * 100.0 else 0.0
            val cache = raw.memory.stats["inactive_file"] ?: raw.memory.stats["total_inactive_file"] ?: raw.memory.stats["cache"] ?: 0
            return ContainerStats(
                cpuPercent = cpuPercent,
                memoryUsed = (raw.memory.usage - cache).coerceAtLeast(0),
                memoryLimit = raw.memory.limit,
                networkRx = raw.networks?.values?.sumOf { it.rx } ?: 0,
                networkTx = raw.networks?.values?.sumOf { it.tx } ?: 0,
            )
        }

        private val JSON = "application/json".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody()
        private val ANSI_ESCAPE = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

        fun demultiplex(bytes: ByteArray): String {
            val buffer = ByteBuffer.wrap(bytes)
            val out = java.io.ByteArrayOutputStream(bytes.size)
            while (buffer.remaining() >= 8) {
                val stream = buffer.get().toInt()
                buffer.position(buffer.position() + 3)
                val size = buffer.int
                if (stream !in 0..2 || size < 0 || size > buffer.remaining()) {
                    return String(bytes, Charsets.UTF_8)
                }
                out.write(bytes, buffer.position(), size)
                buffer.position(buffer.position() + size)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
