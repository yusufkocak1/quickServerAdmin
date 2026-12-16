package com.quickserveradmin.monitor

import com.quickserveradmin.data.MonitoringSettings
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.data.ShortcutType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class MonitorCollectorTest {

    private val sshPort = System.getenv("QSA_TEST_SSH_PORT")?.toIntOrNull()
    private val portainerUrl = System.getenv("QSA_TEST_PORTAINER_URL")
    private val portainerKey = System.getenv("QSA_TEST_PORTAINER_KEY")
    private val jenkinsUrl = System.getenv("QSA_TEST_JENKINS_URL")
    private val jenkinsToken = System.getenv("QSA_TEST_JENKINS_TOKEN")

    companion object {
        @JvmStatic
        @org.junit.BeforeClass
        fun androidTls() {
            java.security.Security.insertProviderAt(org.conscrypt.Conscrypt.newProvider(), 1)
        }

        @JvmStatic
        @org.junit.AfterClass
        fun restoreTls() {
            java.security.Security.removeProvider("Conscrypt")
        }
    }

    @Test
    fun collectsResourcesContainersAndBuilds() = runBlocking {
        assumeTrue(sshPort != null && portainerUrl != null && jenkinsUrl != null)
        val server = Server(
            id = "s1", name = "Test", host = "127.0.0.1", port = sshPort!!, username = "qsatest", password = "Test1234!",
            monitoring = MonitoringSettings(enabled = true),
            shortcuts = listOf(
                Shortcut(name = "Portainer", type = ShortcutType.PORTAINER, url = portainerUrl!!, password = portainerKey!!, allowInsecureTls = true),
                Shortcut(name = "Jenkins", type = ShortcutType.JENKINS, url = jenkinsUrl!!, username = "admin", password = jenkinsToken!!),
            ),
        )
        val check = MonitorCollector.check(server)
        assertTrue(check.errors.toString(), check.errors.isEmpty())
        assertTrue(check.reachable)
        assertTrue(check.diskPercent!! in 1..100)
        assertTrue(check.memoryPercent!! in 1..100)
        assertTrue(check.containers!!.any { it.name == "webapp-web-1" && it.state == "running" })
        assertTrue(check.jenkins!!.any { it.job == "broken" && it.result == "FAILURE" })
    }

    @Test
    fun reportsUnreachableServer() = runBlocking {
        val closedPort = java.net.ServerSocket(0).use { it.localPort }
        val check = MonitorCollector.check(Server(id = "s2", name = "Kapalı", host = "127.0.0.1", port = closedPort, username = "x"))
        assertFalse(check.reachable)
        assertEquals(null, check.diskPercent)
    }
}
