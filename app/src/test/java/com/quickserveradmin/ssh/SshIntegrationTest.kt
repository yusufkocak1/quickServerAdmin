package com.quickserveradmin.ssh

import android.content.ContentResolver
import com.quickserveradmin.data.AuthType
import com.quickserveradmin.data.Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class SshIntegrationTest {

    private val port = System.getenv("QSA_TEST_SSH_PORT")?.toIntOrNull()
    private val expectedFingerprint = System.getenv("QSA_TEST_SSH_FINGERPRINT")
    private val keysDir = System.getenv("QSA_TEST_SSH_KEYS")?.let(::File)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val passwordServer by lazy {
        Server(name = "test", host = "127.0.0.1", port = port!!, username = "qsatest", password = "Test1234!")
    }

    @Before
    fun requireServer() = assumeTrue("QSA_TEST_SSH_PORT not set", port != null)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun passwordLoginReturnsHostFingerprint() {
        val connection = SshConnector.connect(passwordServer)
        assertEquals(expectedFingerprint, connection.hostKeyFingerprint)
        connection.session.disconnect()
    }

    @Test
    fun wrongPasswordIsReported() {
        try {
            SshConnector.connect(passwordServer.copy(password = "wrong"))
            fail()
        } catch (e: Exception) {
            assertTrue(SshConnector.describe(e).startsWith("Kimlik doğrulama başarısız."))
        }
    }

    @Test
    fun changedHostKeyIsRejected() {
        try {
            SshConnector.connect(passwordServer.copy(hostKeyFingerprint = "SHA256:somethingelse"))
            fail()
        } catch (e: HostKeyMismatchException) {
            assertEquals(expectedFingerprint, e.actual)
        }
    }

    @Test
    fun ed25519KeyWithPassphraseLogsIn() {
        val server = passwordServer.copy(
            authType = AuthType.PRIVATE_KEY,
            password = "",
            privateKey = File(keysDir, "client_ed25519").readText(),
            passphrase = "keypass",
            hostKeyFingerprint = expectedFingerprint,
        )
        SshConnector.connect(server).session.disconnect()
    }

    @Test
    fun ed25519WorksWithBouncyCastleImplementationsUsedOnAndroid() {
        withBouncyCastle {
            val server = passwordServer.copy(
                authType = AuthType.PRIVATE_KEY,
                password = "",
                privateKey = File(keysDir, "client_ed25519").readText(),
                passphrase = "keypass",
            )
            val connection = SshConnector.connect(server)
            assertEquals("ssh-ed25519", connection.session.hostKey.type)
            connection.session.disconnect()
        }
    }

    @Test
    fun generatedKeyLogsInAfterInstallCommand() {
        withBouncyCastle {
            val privateKey = SshKeys.generateEd25519()
            val keyFile = File.createTempFile("qsa", "key").apply {
                writeText(privateKey)
                setReadable(false, false)
                setReadable(true, true)
            }
            val check = ProcessBuilder("ssh-keygen", "-y", "-f", keyFile.path).redirectErrorStream(true).start()
            val sshKeygenPublic = check.inputStream.bufferedReader().readText().trim()
            assertEquals(sshKeygenPublic, 0, check.waitFor())
            keyFile.delete()
            val publicKey = SshKeys.publicKeyOf(privateKey)!!
            assertEquals(sshKeygenPublic.split(" ")[1], publicKey.split(" ")[1])
            assertTrue(publicKey.startsWith("ssh-ed25519 ") && publicKey.endsWith(" quickserveradmin"))

            val admin = SshConnector.connect(passwordServer).session
            val exec = admin.openChannel("exec") as com.jcraft.jsch.ChannelExec
            exec.setCommand(SshKeys.installCommand(publicKey))
            exec.connect(5_000)
            while (!exec.isClosed) Thread.sleep(50)
            assertEquals(0, exec.exitStatus)
            admin.disconnect()

            val server = passwordServer.copy(authType = AuthType.PRIVATE_KEY, password = "", privateKey = privateKey)
            SshConnector.connect(server).session.disconnect()
        }
    }

    @Test
    fun publicKeyIsDerivedFromEncryptedKey() {
        val privateKey = File(keysDir, "client_ed25519").readText()
        val expected = File(keysDir, "client_ed25519.pub").readText().split(" ")[1]
        assertEquals(null, SshKeys.publicKeyOf(privateKey, "wrong"))
        assertEquals(expected, SshKeys.publicKeyOf(privateKey, "keypass")!!.split(" ")[1])
    }

    @Test
    fun tunnelReachesServiceBoundToServerLocalhost() {
        val http = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                while (true) {
                    http.accept().use { socket ->
                        val requestLine = socket.getInputStream().bufferedReader().readLine().orEmpty()
                        val query = requestLine.split(" ").getOrNull(1)?.substringAfter('?', "").orEmpty()
                        val body = "panel:$query"
                        socket.getOutputStream().write(
                            "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray(),
                        )
                    }
                }
            }
        }
        val session = SshConnector.connect(passwordServer).session
        try {
            val forwarder = PortForwarder(session)
            val preferred = PortForwarder.stablePortFor("shortcut-1")
            val url = forwarder.localUrlFor("http://localhost:${http.localPort}/panel?x=1#top", preferred)
            assertEquals("http://127.0.0.1:$preferred/panel?x=1#top", url)
            assertEquals(url, forwarder.localUrlFor("http://localhost:${http.localPort}/panel?x=1#top", preferred))
            val body = java.net.URL(url).openStream().use { it.readBytes().toString(Charsets.UTF_8) }
            assertEquals("panel:x=1", body)
        } finally {
            session.disconnect()
            http.close()
        }
    }

    @Test
    fun collectsServerStats() {
        val session = SshConnector.connect(passwordServer).session
        try {
            val stats = ServerStatsCollector.collect(session)
            assertEquals(java.net.InetAddress.getLocalHost().hostName, stats.hostname)
            assertTrue(stats.os, stats.os.isNotBlank())
            assertEquals(Runtime.getRuntime().availableProcessors(), stats.cpus)
            assertTrue(stats.memTotal > 100L * 1024 * 1024)
            assertTrue(stats.memAvailable in 1 until stats.memTotal)
            assertTrue(stats.diskTotal > stats.diskUsed && stats.diskUsed > 0)
            assertTrue(stats.uptimeSeconds > 0)
        } finally {
            session.disconnect()
        }
    }

    @Test
    fun measuresReachability() {
        assertTrue(ServerStatsCollector.measureReachability("127.0.0.1", port!!) != null)
        val closed = java.net.ServerSocket(0).use { it.localPort }
        assertEquals(null, ServerStatsCollector.measureReachability("127.0.0.1", closed))
    }

    @Test
    fun editsTextFilesOverSftp() = kotlinx.coroutines.runBlocking {
        val session = SshConnector.connect(passwordServer).session
        val browser = SftpBrowser(session, scope, object : ContentResolver(null) {})
        try {
            val path = "/home/qsatest/qsa-edit.conf"
            browser.writeText(path, "server_name örnek.com;\nlisten 80;\n")
            val file = RemoteFile("qsa-edit.conf", path, false, false, 0, 0, "")
            assertEquals("server_name örnek.com;\nlisten 80;\n", browser.readText(file))
            browser.writeText(path, "kısa")
            assertEquals("kısa", browser.readText(file))

            ProcessBuilder("sh", "-c", "head -c 2000 /dev/urandom > /home/qsatest/qsa-bin && printf '\\000' >> /home/qsatest/qsa-bin && chown qsatest /home/qsatest/qsa-bin").start().waitFor()
            val binary = runCatching { browser.readText(file.copy(path = "/home/qsatest/qsa-bin")) }
            assertEquals("Bu bir metin dosyası değil.", binary.exceptionOrNull()?.message)

            ProcessBuilder("sh", "-c", "head -c 1100000 /dev/zero | tr '\\0' a > /home/qsatest/qsa-big").start().waitFor()
            val big = runCatching { browser.readText(file.copy(path = "/home/qsatest/qsa-big")) }
            assertTrue(big.exceptionOrNull()?.message.orEmpty().contains("çok büyük"))
        } finally {
            ProcessBuilder("sh", "-c", "rm -f /home/qsatest/qsa-edit.conf /home/qsatest/qsa-bin /home/qsatest/qsa-big").start().waitFor()
            browser.close()
            session.disconnect()
        }
    }

    @Test
    fun forwardsAndReleasesUserDefinedPort() {
        val target = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching { while (true) target.accept().use { it.getOutputStream().write("db-ready\n".toByteArray()) } }
        }
        val session = SshConnector.connect(passwordServer).session
        try {
            val forwarder = PortForwarder(session)
            val local = java.net.ServerSocket(0).use { it.localPort }
            assertEquals(local, forwarder.forward(local, "localhost", target.localPort))
            val reply = java.net.Socket("127.0.0.1", local).use { it.getInputStream().bufferedReader().readLine() }
            assertEquals("db-ready", reply)
            forwarder.remove(local)
            Thread.sleep(200)
            assertTrue(runCatching { java.net.Socket("127.0.0.1", local).close() }.isFailure)
        } finally {
            session.disconnect()
            target.close()
        }
    }

    @Test
    fun runsCommandsWithExitCodesAndPrivilegeEscalation() {
        val session = SshConnector.connect(passwordServer).session
        try {
            val ok = RemoteCommand.run(session, "printf 'çıktı'; printf 'hata' >&2; exit 3")
            assertEquals(3, ok.exitCode)
            assertEquals("çıktı", ok.stdout)
            assertEquals("hata", ok.stderr)
            assertEquals("girdi", RemoteCommand.run(session, "cat", stdin = "girdi").stdout)
            assertEquals("it's", RemoteCommand.run(session, "printf %s " + RemoteCommand.quote("it's")).stdout)

            val withPassword = Privileged(session, isRoot = false, sudoPassword = "Test1234!").run("id -u")
            assertEquals(withPassword.stderr, "0", withPassword.stdout.trim())

            val wrongPassword = Privileged(session, isRoot = false, sudoPassword = "wrong").run("id -u")
            assertEquals("sudo parolayı kabul etmedi.", Privileged.describeFailure(wrongPassword))

            ProcessBuilder("sudo", "-K", "-u", "qsatest").start().waitFor()
            val noPassword = Privileged(session, isRoot = false, sudoPassword = null).run("id -u")
            assertTrue(Privileged.describeFailure(noPassword), Privileged.describeFailure(noPassword).contains("root yetkisi"))
        } finally {
            session.disconnect()
        }
    }

    @Test
    fun rsaPemKeyLogsIn() {
        val server = passwordServer.copy(
            authType = AuthType.PRIVATE_KEY,
            password = "",
            privateKey = File(keysDir, "client_rsa").readText(),
        )
        SshConnector.connect(server).session.disconnect()
    }

    @Test
    fun shellRunsCommandsAndRendersOutput() {
        val session = SshConnector.connect(passwordServer).session
        val shell = ShellSession(session, 80, 24, scope)
        shell.start()
        shell.send("echo qsa-\$((40+2))\r")
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (shell.snapshot.value.screen.any { it.text.trimEnd() == "qsa-42" }) break
            Thread.sleep(100)
        }
        assertTrue(shell.snapshot.value.screen.any { it.text.trimEnd() == "qsa-42" })
        shell.send("exit\r")
        while (!shell.closed.value && System.currentTimeMillis() < deadline + 5_000) Thread.sleep(100)
        assertTrue(shell.closed.value)
        session.disconnect()
    }

    @Test
    fun pastedTextReachesBashWithBracketedPaste() {
        val session = SshConnector.connect(passwordServer).session
        val shell = ShellSession(session, 80, 24, scope)
        shell.start()
        fun screenText() = shell.snapshot.value.let { it.scrollback + it.screen }.joinToString("\n") { it.text }
        fun waitFor(predicate: () -> Boolean) {
            val deadline = System.currentTimeMillis() + 10_000
            while (!predicate() && System.currentTimeMillis() < deadline) Thread.sleep(100)
            assertTrue(screenText(), predicate())
        }
        waitFor { shell.emulator.bracketedPaste }
        shell.paste("echo yapıştırıldı-\$((6*7))\necho ikinci-satır")
        Thread.sleep(500)
        assertFalse(screenText(), screenText().contains("yapıştırıldı-42"))
        shell.send("\r")
        waitFor { screenText().contains("yapıştırıldı-42") && screenText().contains("ikinci-satır\n") }
        shell.close()
        session.disconnect()
    }

    @Test
    fun droppedConnectionIsDetected() {
        val session = SshConnector.connect(passwordServer).session
        assertEquals(15_000, session.serverAliveInterval)
        assertTrue(session.isConnected)
        Thread.sleep(500)
        ProcessBuilder("pkill", "-KILL", "-f", "sshd: qsatest").start().waitFor()
        val started = System.currentTimeMillis()
        while (session.isConnected && System.currentTimeMillis() - started < 10_000) Thread.sleep(100)
        assertFalse(session.isConnected)
        SshConnector.connect(passwordServer).session.disconnect()
    }

    @Test
    fun sftpBrowsesCreatesRenamesAndDeletes() {
        val session = SshConnector.connect(passwordServer).session
        val browser = SftpBrowser(session, scope, object : ContentResolver(null) {})

        browser.openHome()
        awaitIdle(browser)
        assertEquals("/home/qsatest", browser.state.value.path)

        browser.createDirectory("qsa-dir")
        awaitIdle(browser)
        assertTrue(browser.state.value.entries.any { it.name == "qsa-dir" && it.isDirectory })

        browser.open("/home/qsatest/qsa-dir")
        awaitIdle(browser)
        browser.createDirectory("nested")
        awaitIdle(browser)
        browser.goUp()
        awaitIdle(browser)
        assertEquals("/home/qsatest", browser.state.value.path)

        val dir = browser.state.value.entries.first { it.name == "qsa-dir" }
        browser.rename(dir, "qsa-renamed")
        awaitIdle(browser)
        val renamed = browser.state.value.entries.first { it.name == "qsa-renamed" }

        browser.delete(renamed)
        awaitIdle(browser)
        assertFalse(browser.state.value.entries.any { it.name.startsWith("qsa-") })
        assertEquals(null, browser.state.value.error)

        browser.close()
        session.disconnect()
    }

    private fun withBouncyCastle(block: () -> Unit) {
        val bcConfig = mapOf(
            "xdh" to "com.jcraft.jsch.bc.XDH",
            "keypairgen.eddsa" to "com.jcraft.jsch.bc.KeyPairGenEdDSA",
            "keypairgen_fromprivate.eddsa" to "com.jcraft.jsch.bc.KeyPairGenEdDSA",
            "ssh-ed25519" to "com.jcraft.jsch.bc.SignatureEd25519",
            "ssh-ed448" to "com.jcraft.jsch.bc.SignatureEd448",
        )
        val previous = bcConfig.keys.associateWith { com.jcraft.jsch.JSch.getConfig(it) }
        com.jcraft.jsch.JSch.setConfig(java.util.Hashtable(bcConfig))
        try {
            block()
        } finally {
            com.jcraft.jsch.JSch.setConfig(java.util.Hashtable(previous))
        }
    }

    private fun awaitIdle(browser: SftpBrowser) {
        Thread.sleep(150)
        val deadline = System.currentTimeMillis() + 10_000
        while (browser.state.value.loading && System.currentTimeMillis() < deadline) Thread.sleep(50)
        browser.state.value.error?.let { fail(it) }
    }
}
