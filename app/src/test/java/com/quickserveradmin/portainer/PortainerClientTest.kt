package com.quickserveradmin.portainer

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class PortainerClientTest {

    private val url = System.getenv("QSA_TEST_PORTAINER_URL")
    private val apiKey = System.getenv("QSA_TEST_PORTAINER_KEY")

    private val passwordClient by lazy { PortainerClient(url!!, "admin", "PortainerPass123", allowInsecureTls = true) }
    private val keyClient by lazy { PortainerClient(url!!, "", apiKey!!, allowInsecureTls = true) }

    @Test
    fun demultiplexesDockerLogFramesAcrossUtf8Boundaries() {
        val text = "çalışıyor ğüş\n".toByteArray()
        val out = ByteArrayOutputStream()
        listOf(text.copyOfRange(0, 1) to 1, text.copyOfRange(1, text.size) to 2).forEach { (part, stream) ->
            out.write(byteArrayOf(stream.toByte(), 0, 0, 0))
            out.write(ByteBuffer.allocate(4).putInt(part.size).array())
            out.write(part)
        }
        assertEquals("çalışıyor ğüş\n", PortainerClient.demultiplex(out.toByteArray()))
    }

    @Test
    fun listsEnvironmentsWithPasswordAndApiKey() = runBlocking {
        requirePortainer()
        for (client in listOf(passwordClient, keyClient)) {
            val local = client.endpoints().single { it.name == "local" }
            assertTrue(local.isDocker)
            assertTrue(local.isUp || local.status == 0)
        }
    }

    @Test
    fun rejectsWrongCredentials() = runBlocking {
        requirePortainer()
        try {
            PortainerClient(url!!, "admin", "wrong-password", allowInsecureTls = true).endpoints()
            fail()
        } catch (e: PortainerException) {
            assertEquals("Portainer kullanıcı adı veya parola hatalı.", e.message)
        }
        try {
            PortainerClient(url!!, "", "ptr_invalid", allowInsecureTls = true).endpoints()
            fail()
        } catch (e: PortainerException) {
            assertTrue(e.message!!, e.message!!.startsWith("Portainer API anahtarı geçersiz."))
        }
    }

    @Test
    fun listsContainersWithStacksAndReadsBothLogFormats() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        val containers = keyClient.containers(endpoint).associateBy { it.name }
        assertEquals("webapp", containers.getValue("webapp-web-1").stack)
        assertEquals(null, containers.getValue("lonely-tty").stack)
        assertTrue(containers.getValue("qsa-portainer").isPortainer)

        val workerLogs = keyClient.logs(endpoint, containers.getValue("webapp-worker-1").id, tail = 20)
        assertTrue(workerLogs, Regex("worker tick \\d+\\n").containsMatchIn(workerLogs))
        assertTrue(workerLogs, workerLogs.lines().filter { it.isNotEmpty() }.all { it.startsWith("worker tick") })

        val ttyLogs = keyClient.logs(endpoint, containers.getValue("lonely-tty").id)
        assertTrue(ttyLogs, ttyLogs.contains("tty-line-1") && ttyLogs.contains("tty-line-2"))
    }

    @Test
    fun stopsStartsAndRestartsContainer() = runBlocking {
        requirePortainer()
        val endpoint = passwordClient.endpoints().single { it.name == "local" }.id
        val id = passwordClient.containers(endpoint).single { it.name == "lonely-tty" }.id
        suspend fun state() = passwordClient.containers(endpoint).single { it.id == id }.state

        passwordClient.containerAction(endpoint, id, ContainerAction.STOP)
        assertEquals(ContainerState.EXITED, state())
        passwordClient.containerAction(endpoint, id, ContainerAction.STOP)
        passwordClient.containerAction(endpoint, id, ContainerAction.START)
        assertEquals(ContainerState.RUNNING, state())
        passwordClient.containerAction(endpoint, id, ContainerAction.RESTART)
        assertEquals(ContainerState.RUNNING, state())
    }

    @Test
    fun stopsAndStartsStack() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        val stack = keyClient.stacks().single { it.name == "webapp" }
        assertEquals(endpoint, stack.endpointId)

        keyClient.stopStack(stack)
        assertTrue(!keyClient.stacks().single { it.id == stack.id }.isActive)
        assertTrue(keyClient.containers(endpoint).none { it.stack == "webapp" && it.state == ContainerState.RUNNING })

        keyClient.startStack(stack)
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline && keyClient.containers(endpoint).count { it.stack == "webapp" && it.state == ContainerState.RUNNING } < 2) {
            delay(500)
        }
        assertTrue(keyClient.stacks().single { it.id == stack.id }.isActive)
        assertEquals(2, keyClient.containers(endpoint).count { it.stack == "webapp" && it.state == ContainerState.RUNNING })
    }

    companion object {
        @JvmStatic
        @org.junit.BeforeClass
        fun useAndroidTlsStack() {
            java.security.Security.insertProviderAt(org.conscrypt.Conscrypt.newProvider(), 1)
        }

        @JvmStatic
        @org.junit.AfterClass
        fun restoreTlsStack() {
            java.security.Security.removeProvider("Conscrypt")
        }
    }

    @Test
    fun includesStacksDeployedOutsidePortainer() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        val overview = keyClient.stackOverview(endpoint).associateBy { it.name }
        assertTrue(overview.keys.toString(), overview.keys.containsAll(listOf("webapp", "extproj")))
        assertTrue(!overview.getValue("webapp").isExternal)
        val external = overview.getValue("extproj")
        assertTrue(external.isExternal)
        assertEquals(2, external.containers.size)
        assertEquals(2, external.runningCount)

        keyClient.stopStack(endpoint, external)
        val stopped = keyClient.stackOverview(endpoint).single { it.name == "extproj" }
        assertEquals(0, stopped.runningCount)
        assertTrue(!stopped.isActive)

        keyClient.startStack(endpoint, stopped)
        assertEquals(2, keyClient.stackOverview(endpoint).single { it.name == "extproj" }.runningCount)
    }

    @Test
    fun explainsMissingResourcePermission() = runBlocking {
        requirePortainer()
        val user = PortainerClient(url!!, "deployer-test", "DeployerPass123", allowInsecureTls = true)
        val admin = passwordClient
        val endpoint = admin.endpoints().single { it.name == "local" }.id
        val target = admin.containers(endpoint).single { it.name == "ext-a" }.id
        try {
            user.containerAction(endpoint, target, ContainerAction.RESTART)
            fail()
        } catch (e: PortainerException) {
            assertEquals(403, e.code)
            assertTrue(e.message!!, e.message!!.contains("yönetici"))
        }
    }

    @Test
    fun opensInteractiveShellWithApiKey() = runBlocking { checkInteractiveShell { keyClient } }

    @Test
    fun opensInteractiveShellWithPassword() = runBlocking { checkInteractiveShell { passwordClient } }

    private suspend fun checkInteractiveShell(createClient: () -> PortainerClient) {
        requirePortainer()
        val client = createClient()
        run {
            val endpoint = client.endpoints().single { it.name == "local" }.id
            val container = client.containers(endpoint).single { it.name == "webapp-web-1" }
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
            val session = ContainerExecSession(client, endpoint, container.id, 100, 30, scope)
            session.start()
            fun screen() = session.snapshot.value.let { it.scrollback + it.screen }.joinToString("\n") { it.text.trimEnd() }
            suspend fun waitFor(text: String) {
                val deadline = System.currentTimeMillis() + 10_000
                while (!screen().contains(text) && System.currentTimeMillis() < deadline) delay(100)
                assertTrue(screen(), screen().contains(text))
            }
            session.send("echo merhaba-\$((6*7)) çalışıyor\r")
            waitFor("merhaba-42 çalışıyor")
            session.send("stty size; cat /etc/os-release | head -1\r")
            waitFor("30 100")
            waitFor("Alpine")
            session.resize(80, 20)
            delay(500)
            session.send("stty size\r")
            waitFor("20 80")
            session.send("exit\r")
            val deadline = System.currentTimeMillis() + 10_000
            while (!session.closed.value && System.currentTimeMillis() < deadline) delay(100)
            assertTrue(session.closed.value)
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }

    @Test
    fun readsContainerStats() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        val worker = keyClient.containers(endpoint).single { it.name == "webapp-worker-1" }
        val stats = keyClient.stats(endpoint, worker.id)
        assertTrue(stats.toString(), stats.memoryUsed > 0 && stats.memoryLimit > stats.memoryUsed)
        assertTrue(stats.toString(), stats.cpuPercent >= 0.0 && stats.cpuPercent < 400.0)
    }

    @Test
    fun prunesOnlyUnusedImages() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        ProcessBuilder("docker", "commit", "lonely-tty", "qsa-unused:1").start().waitFor()
        val before = keyClient.images(endpoint)
        assertTrue(before.any { it.title == "qsa-unused:1" })
        val result = keyClient.pruneUnusedImages(endpoint)
        val after = keyClient.images(endpoint).map { it.title }
        assertTrue(after.toString(), "qsa-unused:1" !in after)
        assertTrue(after.toString(), after.containsAll(listOf("nginx:alpine", "alpine:latest", "portainer/portainer-ce:latest")))
        assertTrue(result.deleted.orEmpty().isNotEmpty())
    }

    @Test
    fun editsAndRedeploysStackComposeFile() = runBlocking {
        requirePortainer()
        val endpoint = keyClient.endpoints().single { it.name == "local" }.id
        val stack = keyClient.stacks().single { it.name == "webapp" }
        assertTrue(!stack.isGit)
        val original = keyClient.stackFile(stack)
        assertTrue(original, original.contains("nginx:alpine"))
        val edited = original.replace("    image: nginx:alpine\n", "    image: nginx:alpine\n    environment:\n      QSA_MARKER: \"düzenlendi\"\n")
        val oldId = keyClient.containers(endpoint).single { it.name == "webapp-web-1" }.id
        try {
            keyClient.updateStack(stack, edited)
            assertEquals(edited, keyClient.stackFile(stack))
            val deadline = System.currentTimeMillis() + 60_000
            var web = keyClient.containers(endpoint).singleOrNull { it.name == "webapp-web-1" }
            while ((web == null || web.id == oldId || web.state != ContainerState.RUNNING) && System.currentTimeMillis() < deadline) {
                delay(500)
                web = keyClient.containers(endpoint).singleOrNull { it.name == "webapp-web-1" }
            }
            web!!
            val env = keyClient.execOutput(endpoint, web.id)
            assertTrue(env, env.contains("QSA_MARKER=düzenlendi"))
        } finally {
            val deadline = System.currentTimeMillis() + 60_000
            while (true) {
                val restored = runCatching { keyClient.updateStack(stack, original) }
                if (restored.isSuccess || System.currentTimeMillis() > deadline) break
                assertEquals(409, (restored.exceptionOrNull() as? PortainerException)?.code)
                delay(1_000)
            }
        }
    }

    @Test
    fun usesConscryptLikeAndroid() {
        assertEquals("Conscrypt", javax.net.ssl.SSLContext.getInstance("TLS").provider.name)
    }

    private suspend fun PortainerClient.execOutput(endpoint: Int, containerId: String): String {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val session = ContainerExecSession(this, endpoint, containerId, 200, 40, scope)
        session.start()
        session.send("env | grep QSA\r")
        val deadline = System.currentTimeMillis() + 5_000
        fun text() = session.snapshot.value.screen.joinToString("\n") { it.text }
        while (!text().contains("QSA_MARKER=") && System.currentTimeMillis() < deadline) delay(100)
        session.close()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        return text()
    }

    private fun requirePortainer() = assumeTrue("QSA_TEST_PORTAINER_URL not set", url != null && apiKey != null)
}
