package com.quickserveradmin.panels

import com.quickserveradmin.net.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.io.IOException

class PanelException(message: String, val code: Int = 0) : IOException(message)

internal class PanelHttp(baseUrl: String, allowInsecureTls: Boolean, private val product: String, authHeaders: () -> Map<String, String>) {

    val base = baseUrl.trim().trimEnd('/') + "/"
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    private val http: OkHttpClient = HttpClients.build(allowInsecureTls, base.toHttpUrlOrNull()?.host, useCookies = false, authHeaders = authHeaders)

    suspend fun text(path: String, method: String = "GET", body: RequestBody? = null, extraHeaders: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(base + path.trimStart('/')).method(method, body)
                .apply { extraHeaders.forEach { (k, v) -> header(k, v) } }
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw PanelException(
                        when (response.code) {
                            401 -> "$product giriş bilgileri hatalı."
                            403 -> "$product bu işlem için yetki vermedi."
                            404 -> "$product'da bulunamadı."
                            else -> "$product HTTP ${response.code} döndü."
                        },
                        response.code,
                    )
                }
                response.body?.string().orEmpty()
            }
        }

    suspend inline fun <reified T> get(path: String, extraHeaders: Map<String, String> = emptyMap()): T =
        json.decodeFromString(text(path, extraHeaders = extraHeaders))
}
