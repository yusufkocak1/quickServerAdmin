package com.quickserveradmin.jenkins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.quickserveradmin.net.HttpClients
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder

class JenkinsException(message: String, val code: Int = 0) : IOException(message)

class JenkinsClient(
    baseUrl: String,
    private val username: String,
    private val token: String,
    allowInsecureTls: Boolean,
) {
    private val base = baseUrl.trim().trimEnd('/') + "/"
    private val baseHost = base.toHttpUrlOrNull()?.host
    private val hasCredentials = username.isNotEmpty() || token.isNotEmpty()
    private val authorization = Credentials.basic(username, token)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var crumb: Crumb? = null
    private var crumbChecked = false

    private val http = HttpClients.build(allowInsecureTls, baseHost) {
        if (hasCredentials) mapOf("Authorization" to authorization) else emptyMap()
    }

    fun jobUrl(path: List<String>) = base + path.joinToString("") { "job/${encodeSegment(it)}/" }

    fun buildUrl(path: List<String>, number: Int) = jobUrl(path) + "$number/"

    suspend fun jobs(path: List<String>): List<JenkinsJob> {
        val tree = "jobs[name,displayName,color,lastBuild[number,result,building,timestamp,duration,estimatedDuration]]"
        return get<JobList>(jobUrl(path) + "api/json?tree=" + encodeQuery(tree)).jobs
    }

    suspend fun job(path: List<String>): JenkinsJobDetail {
        val tree = "name,displayName,description,color,buildable,inQueue," +
            "builds[number,result,building,timestamp,duration,estimatedDuration]{0,30}," +
            "property[parameterDefinitions[name,type,description,choices,defaultParameterValue[value]]]"
        return get(jobUrl(path) + "api/json?tree=" + encodeQuery(tree))
    }

    suspend fun build(path: List<String>, number: Int): JenkinsBuild =
        get(buildUrl(path, number) + "api/json?tree=number,result,building,timestamp,duration,estimatedDuration")

    suspend fun trigger(path: List<String>, parameters: Map<String, String>?): String? {
        val body = FormBody.Builder().apply { parameters?.forEach { (k, v) -> add(k, v) } }.build()
        val endpoint = if (parameters == null) "build" else "buildWithParameters"
        return post(jobUrl(path) + endpoint, body) { response ->
            response.header("Location")?.let { queuePath(it) }
        }
    }

    suspend fun awaitBuildNumber(queuePath: String, timeoutMillis: Long = 20_000): Int? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            val item = runCatching { get<QueueItem>(base + queuePath + "api/json") }.getOrNull()
            if (item?.cancelled == true) return null
            item?.executable?.let { return it.number }
            delay(1_000)
        }
        return null
    }

    suspend fun stop(path: List<String>, number: Int) {
        post(buildUrl(path, number) + "stop", ByteArray(0).toRequestBody()) { }
    }

    suspend fun console(path: List<String>, number: Int, start: Long): ConsoleChunk = withContext(Dispatchers.IO) {
        execute(request(buildUrl(path, number) + "logText/progressiveText?start=$start").build()) { response ->
            val text = response.body?.string().orEmpty()
            ConsoleChunk(
                text = ANSI_ESCAPE.replace(text, ""),
                nextStart = response.header("X-Text-Size")?.toLongOrNull() ?: (start + text.length),
                hasMore = response.header("X-More-Data") == "true",
            )
        }
    }

    private suspend inline fun <reified T> get(url: String): T = withContext(Dispatchers.IO) {
        execute(request(url).build()) { json.decodeFromString<T>(it.body?.string().orEmpty()) }
    }

    private suspend fun <T> post(url: String, body: okhttp3.RequestBody, handle: (Response) -> T): T = withContext(Dispatchers.IO) {
        ensureCrumb()
        try {
            execute(request(url).withCrumb().post(body).build(), handle)
        } catch (e: JenkinsException) {
            if (e.code != 403) throw e
            crumbChecked = false
            ensureCrumb()
            execute(request(url).withCrumb().post(body).build(), handle)
        }
    }

    private fun ensureCrumb() {
        if (crumbChecked) return
        crumb = try {
            execute(request(base + "crumbIssuer/api/json").build()) { json.decodeFromString<Crumb>(it.body?.string().orEmpty()) }
        } catch (e: JenkinsException) {
            if (e.code != 404) throw e
            null
        }
        crumbChecked = true
    }

    private fun request(url: String) = Request.Builder().url(url)

    private fun Request.Builder.withCrumb() = apply { crumb?.let { header(it.crumbRequestField, it.crumb) } }

    private fun <T> execute(request: Request, handle: (Response) -> T): T {
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val message = when (response.code) {
                    401 -> "Jenkins kullanıcı adı veya API token hatalı."
                    403 -> forbiddenMessage(response)
                    404 -> "Jenkins'te bulunamadı: ${request.url.encodedPath}"
                    else -> "Jenkins HTTP ${response.code} döndü."
                }
                throw JenkinsException(message, response.code)
            }
            return handle(response)
        }
    }

    private fun forbiddenMessage(response: Response): String {
        val user = response.header("X-You-Are-Authenticated-As")
        val permission = response.header("X-Required-Permission")
        return when {
            user != null && user != "anonymous" ->
                "Jenkins'te \"$user\" kullanıcısının bu işlem için yetkisi yok" + (permission?.let { " ($it)" } ?: "") + "."
            !hasCredentials ->
                "Jenkins isteği giriş yapılmamış olarak gördü: kısayolda kullanıcı adı ve API token girilmemiş."
            response.request.url.host != baseHost ->
                "Jenkins isteği giriş yapılmamış olarak gördü: adres ${response.request.url.host} sunucusuna yönlendiriyor. " +
                    "Kısayol adresini Jenkins'in gerçek adresiyle değiştir."
            else ->
                "Jenkins isteği giriş yapılmamış olarak gördü. Araya giren bir proxy (ör. nginx) Authorization başlığını siliyor olabilir."
        }
    }

    private fun queuePath(location: String): String? =
        Regex("queue/item/\\d+/?").find(location)?.value?.let { if (it.endsWith("/")) it else "$it/" }

    companion object {
        private val ANSI_ESCAPE = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

        fun encodeSegment(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

        private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
