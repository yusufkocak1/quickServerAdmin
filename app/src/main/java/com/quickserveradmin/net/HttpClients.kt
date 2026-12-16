package com.quickserveradmin.net

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

object HttpClients {

    fun build(
        allowInsecureTls: Boolean,
        baseHost: String?,
        useCookies: Boolean = true,
        authHeaders: () -> Map<String, String>,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .apply { if (useCookies) cookieJar(MemoryCookieJar()) }
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (!request.url.host.equals(baseHost, ignoreCase = true)) return@addNetworkInterceptor chain.proceed(request)
                val builder = request.newBuilder()
                authHeaders().forEach { (name, value) -> if (request.header(name) == null) builder.header(name, value) }
                chain.proceed(builder.build())
            }
            .apply { if (allowInsecureTls) trustAllCertificates() }
            .build()

    private fun OkHttpClient.Builder.trustAllCertificates() {
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), SecureRandom()) }
        sslSocketFactory(context.socketFactory, trustAll)
        hostnameVerifier { _, _ -> true }
    }

    private class MemoryCookieJar : CookieJar {
        private val cookies = mutableMapOf<String, Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.forEach { this.cookies["${it.domain}|${it.path}|${it.name}"] = it }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            this.cookies.values.removeAll { it.expiresAt < now }
            return this.cookies.values.filter { it.matches(url) }
        }
    }
}
