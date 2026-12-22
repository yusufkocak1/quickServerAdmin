package com.quickserveradmin.panels

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class NpmCertificate(@SerialName("nice_name") val niceName: String = "", @SerialName("expires_on") val expiresOn: String? = null)

@Serializable
data class NpmHostMeta(@SerialName("nginx_online") val online: Boolean? = null, @SerialName("nginx_err") val error: String? = null)

@Serializable
data class NpmProxyHost(
    val id: Int,
    @SerialName("domain_names") val domains: List<String> = emptyList(),
    @SerialName("forward_scheme") val forwardScheme: String = "http",
    @SerialName("forward_host") val forwardHost: String = "",
    @SerialName("forward_port") val forwardPort: Int = 0,
    @SerialName("enabled") val enabledRaw: JsonElement? = null,
    @SerialName("certificate_id") val certificateIdRaw: JsonElement? = null,
    @SerialName("ssl_forced") val sslForcedRaw: JsonElement? = null,
    val certificate: NpmCertificate? = null,
    val meta: NpmHostMeta = NpmHostMeta(),
) {
    val enabled: Boolean get() = enabledRaw.asBoolean() ?: true
    val hasSsl: Boolean get() = certificate != null || ((certificateIdRaw as? JsonPrimitive)?.intOrNull ?: 0) > 0
    val target: String get() = "$forwardScheme://$forwardHost:$forwardPort"
}

private fun JsonElement?.asBoolean(): Boolean? {
    val primitive = this as? JsonPrimitive ?: return null
    return primitive.booleanOrNull ?: primitive.intOrNull?.let { it != 0 }
}

@Serializable
private data class NpmTokenRequest(val identity: String, val secret: String)

@Serializable
private data class NpmToken(val token: String? = null, @SerialName("requires_2fa") val requires2fa: Boolean = false)

class NginxProxyManagerClient(baseUrl: String, private val email: String, private val password: String, allowInsecureTls: Boolean) {

    @Volatile
    private var token: String? = null

    private val http = PanelHttp(baseUrl, allowInsecureTls, "Nginx Proxy Manager") {
        token?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()
    }

    private suspend fun ensureToken() {
        if (token != null) return
        val body = http.json.encodeToString(NpmTokenRequest.serializer(), NpmTokenRequest(email, password)).toRequestBody(JSON)
        val response = try {
            http.json.decodeFromString(NpmToken.serializer(), http.text("api/tokens", "POST", body))
        } catch (e: PanelException) {
            if (e.code == 400 || e.code == 401) throw PanelException("Nginx Proxy Manager e-posta veya parola hatalı.", e.code)
            throw e
        }
        token = response.token ?: throw PanelException(
            if (response.requires2fa) "Bu Nginx Proxy Manager hesabında iki adımlı doğrulama açık. Uygulama için 2FA'sız ayrı bir kullanıcı oluştur."
            else "Nginx Proxy Manager giriş yanıtında token yok.",
        )
    }

    suspend fun proxyHosts(): List<NpmProxyHost> {
        ensureToken()
        val hosts = try {
            http.get<List<NpmProxyHost>>("api/nginx/proxy-hosts?expand=certificate")
        } catch (e: PanelException) {
            if (e.code < 500) throw e
            http.get<List<NpmProxyHost>>("api/nginx/proxy-hosts")
        }
        return hosts.sortedBy { it.domains.firstOrNull().orEmpty() }
    }

    suspend fun setEnabled(host: NpmProxyHost, enabled: Boolean) {
        ensureToken()
        http.text("api/nginx/proxy-hosts/${host.id}/${if (enabled) "enable" else "disable"}", "POST", ByteArray(0).toRequestBody())
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
