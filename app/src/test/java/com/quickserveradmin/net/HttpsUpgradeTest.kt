package com.quickserveradmin.net

import com.quickserveradmin.panels.NginxProxyManagerClient
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HttpsUpgradeTest {

    private val plain = MockWebServer()
    private val secure = MockWebServer()

    @Before
    fun start() {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        secure.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory(), false)
        secure.start()
        plain.start()
    }

    @After
    fun stop() {
        plain.shutdown()
        secure.shutdown()
    }

    @Test
    fun nginxProxyManagerLoginSurvivesForcedSsl(): Unit = runBlocking {
        plain.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                MockResponse().setResponseCode(301).setHeader("Location", secure.url(request.path!!))
        }
        secure.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.path == "/api/tokens" && request.method == "GET" -> MockResponse().setResponseCode(500)
                request.path == "/api/tokens" && request.body.readUtf8().contains("a@b.c") -> MockResponse().setBody("""{"token":"abc"}""")
                request.getHeader("Authorization") != "Bearer abc" -> MockResponse().setResponseCode(403)
                request.method == "POST" -> MockResponse().setBody("true")
                else -> MockResponse().setBody("""[{"id":1,"domain_names":["x.test"]}]""")
            }
        }
        val client = NginxProxyManagerClient(plain.url("/").toString(), "a@b.c", "secret", true)
        val host = client.proxyHosts().single()
        assertEquals("x.test", host.domains.single())
        client.setEnabled(host, false)
    }

    @Test
    fun postRedirectedToAnotherPageBecomesGet() {
        plain.enqueue(MockResponse().setResponseCode(302).setHeader("Location", secure.url("/job/a/")))
        secure.enqueue(MockResponse())
        val client = HttpClients.build(true, plain.hostName) { emptyMap() }
        client.newCall(Request.Builder().url(plain.url("/job/a/stop")).post("".toRequestBody()).build()).execute().close()
        assertEquals("GET", secure.takeRequest().method)
    }
}
