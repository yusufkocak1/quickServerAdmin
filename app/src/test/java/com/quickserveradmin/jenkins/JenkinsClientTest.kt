package com.quickserveradmin.jenkins

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class JenkinsClientTest {

    private val url = System.getenv("QSA_TEST_JENKINS_URL")
    private val token = System.getenv("QSA_TEST_JENKINS_TOKEN")

    private val tokenClient by lazy { JenkinsClient(url!!, "admin", token!!, allowInsecureTls = false) }
    private val passwordClient by lazy { JenkinsClient(url!!, "admin", "admin123", allowInsecureTls = false) }

    @Before
    fun requireJenkins() = assumeTrue("QSA_TEST_JENKINS_URL not set", url != null && token != null)

    @Test
    fun listsJobs() = runBlocking {
        val jobs = tokenClient.jobs(emptyList()).associateBy { it.name }
        assertTrue(jobs.keys.containsAll(listOf("hello-world", "slow job", "broken")))
        assertTrue(jobs.values.none { it.isFolder })
    }

    @Test
    fun worksThroughSshTunnel() = runBlocking {
        val sshPort = System.getenv("QSA_TEST_SSH_PORT")?.toIntOrNull()
        assumeTrue(sshPort != null)
        val server = com.quickserveradmin.data.Server(
            name = "t", host = "127.0.0.1", port = sshPort!!, username = "qsatest", password = "Test1234!",
        )
        val session = com.quickserveradmin.ssh.SshConnector.connect(server).session
        try {
            val jenkinsPort = java.net.URI(url!!).port
            val localUrl = com.quickserveradmin.ssh.PortForwarder(session).localUrlFor("http://localhost:$jenkinsPort/")
            val tunneled = JenkinsClient(localUrl, "admin", token!!, allowInsecureTls = true)
            assertTrue(tunneled.jobs(emptyList()).any { it.name == "hello-world" })
            val number = tunneled.awaitBuildNumber(tunneled.trigger(listOf("broken"), null)!!)
            assertNotNull(number)
        } finally {
            session.disconnect()
        }
    }

    @Test
    fun keepsCredentialsAcrossRedirectToJenkins() = runBlocking {
        val target = java.net.URI(url!!)
        val redirector = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                while (true) {
                    redirector.accept().use { socket ->
                        val path = socket.getInputStream().bufferedReader().readLine().orEmpty().split(" ").getOrElse(1) { "/" }
                        socket.getOutputStream().write(
                            "HTTP/1.1 301 Moved Permanently\r\nLocation: http://${target.host}:${target.port}$path\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(),
                        )
                    }
                }
            }
        }
        try {
            val client = JenkinsClient("http://127.0.0.1:${redirector.localPort}/", "admin", token!!, allowInsecureTls = false)
            assertTrue(client.jobs(emptyList()).any { it.name == "hello-world" })
        } finally {
            redirector.close()
        }
    }

    @Test
    fun anonymousAccessExplainsMissingCredentials() = runBlocking {
        try {
            JenkinsClient(url!!, "", "", allowInsecureTls = false).jobs(emptyList())
            fail()
        } catch (e: JenkinsException) {
            assertEquals(403, e.code)
            assertTrue(e.message!!, e.message!!.contains("giriş yapılmamış"))
        }
    }

    @Test
    fun wrongTokenIsReported() = runBlocking {
        try {
            JenkinsClient(url!!, "admin", "nope", allowInsecureTls = false).jobs(emptyList())
            fail()
        } catch (e: JenkinsException) {
            assertEquals(401, e.code)
        }
    }

    @Test
    fun readsParameterDefinitions() = runBlocking {
        val detail = tokenClient.job(listOf("hello-world"))
        val parameters = detail.parameters.associateBy { it.name }
        assertEquals(JenkinsParameter.Kind.STRING, parameters.getValue("GREETING").kind)
        assertEquals("Merhaba", parameters.getValue("GREETING").defaultValue)
        assertEquals(JenkinsParameter.Kind.CHOICE, parameters.getValue("ENV").kind)
        assertEquals(listOf("dev", "prod"), parameters.getValue("ENV").choices)
        assertEquals(JenkinsParameter.Kind.BOOLEAN, parameters.getValue("DRY_RUN").kind)
        assertEquals("true", parameters.getValue("DRY_RUN").defaultValue)
    }

    @Test
    fun triggersParameterizedBuildWithPasswordAndCrumb() = runBlocking {
        val queue = passwordClient.trigger(
            listOf("hello-world"),
            mapOf("GREETING" to "Selam dünya", "ENV" to "prod", "DRY_RUN" to "false"),
        )
        assertNotNull(queue)
        val number = passwordClient.awaitBuildNumber(queue!!)!!
        val log = readWholeConsole(passwordClient, listOf("hello-world"), number)
        assertTrue(log, log.contains("Selam dünya from prod dry=false"))
        assertTrue(log, log.contains("step 3"))
        assertEquals(JenkinsStatus.SUCCESS, passwordClient.build(listOf("hello-world"), number).status)
    }

    @Test
    fun reportsFailedBuild() = runBlocking {
        val number = tokenClient.awaitBuildNumber(tokenClient.trigger(listOf("broken"), null)!!)!!
        readWholeConsole(tokenClient, listOf("broken"), number)
        assertEquals(JenkinsStatus.FAILURE, tokenClient.build(listOf("broken"), number).status)
        assertEquals(JenkinsStatus.FAILURE, tokenClient.jobs(emptyList()).first { it.name == "broken" }.status)
    }

    @Test
    fun streamsAndStopsBuildOfJobWithSpaceInName() = runBlocking {
        val path = listOf("slow job")
        val number = tokenClient.awaitBuildNumber(tokenClient.trigger(path, null)!!)!!
        var start = 0L
        val text = StringBuilder()
        while (!text.contains("tick 3")) {
            val chunk = tokenClient.console(path, number, start)
            text.append(chunk.text)
            start = chunk.nextStart
            assertTrue(chunk.hasMore)
            delay(500)
        }
        assertEquals(JenkinsStatus.RUNNING, tokenClient.build(path, number).status)
        tokenClient.stop(path, number)
        val log = readWholeConsole(tokenClient, path, number)
        assertTrue(log, log.contains("Aborted") || log.contains("ABORTED"))
        assertEquals(JenkinsStatus.ABORTED, tokenClient.build(path, number).status)
    }

    private suspend fun readWholeConsole(client: JenkinsClient, path: List<String>, number: Int): String {
        val text = StringBuilder()
        var start = 0L
        val deadline = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < deadline) {
            val chunk = client.console(path, number, start)
            text.append(chunk.text)
            start = chunk.nextStart
            if (!chunk.hasMore) return text.toString()
            delay(500)
        }
        fail("console never finished")
        return ""
    }
}
