package com.quickserveradmin.panels

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test

class PanelClientsTest {

    private val grafanaToken = System.getenv("QSA_TEST_GRAFANA_TOKEN")
    private val kumaKey = System.getenv("QSA_TEST_KUMA_KEY")

    @Test
    fun parsesKumaMetricsWithEscapesAndHostnames() {
        val monitors = UptimeKumaClient.parseMetrics(
            """
            # HELP monitor_status Monitor Status (1 = UP, 0= DOWN, 2= PENDING, 3= MAINTENANCE)
            monitor_status{monitor_name="Ana \"site\"",monitor_type="http",monitor_url="https://example.com",monitor_hostname="null",monitor_port="null"} 1
            monitor_response_time{monitor_name="Ana \"site\"",monitor_type="http",monitor_url="https://example.com",monitor_hostname="null",monitor_port="null"} 123
            monitor_cert_days_remaining{monitor_name="Ana \"site\"",monitor_type="http",monitor_url="https://example.com",monitor_hostname="null",monitor_port="null"} 41
            monitor_status{monitor_name="Veritabanı",monitor_type="port",monitor_url="https://",monitor_hostname="db.local",monitor_port="5432"} 0
            monitor_response_time{monitor_name="Veritabanı",monitor_type="port",monitor_url="https://",monitor_hostname="db.local",monitor_port="5432"} -1
            monitor_status{monitor_name="Bakımda",monitor_type="ping",monitor_url="https://",monitor_hostname="10.0.0.1",monitor_port="null"} 3
            """.trimIndent(),
        ).associateBy { it.name }
        assertEquals(KumaMonitor("Ana \"site\"", "http", "https://example.com", KumaStatus.UP, 123, 41), monitors.getValue("Ana \"site\""))
        assertEquals("db.local:5432", monitors.getValue("Veritabanı").target)
        assertEquals(null, monitors.getValue("Veritabanı").responseMillis)
        assertEquals(KumaStatus.MAINTENANCE, monitors.getValue("Bakımda").status)
        assertEquals("10.0.0.1", monitors.getValue("Bakımda").target)
    }

    @Test
    fun readsGrafanaWithTokenAndPassword() = runBlocking {
        assumeTrue(grafanaToken != null)
        for (client in listOf(
            GrafanaClient("http://127.0.0.1:13000", "", grafanaToken!!, false),
            GrafanaClient("http://127.0.0.1:13000/", "admin", "GrafanaPass123", false),
        )) {
            assertEquals("ok", client.health().database)
            assertEquals(listOf("Docker Konteynerleri", "Sunucu Genel Bakış"), client.dashboards().map { it.title })
            assertTrue(client.dashboards().all { it.url.startsWith("/d/") })
            assertTrue(client.alerts().isEmpty())
        }
        try {
            GrafanaClient("http://127.0.0.1:13000", "", "glsa_wrong", false).dashboards()
            fail()
        } catch (e: PanelException) {
            assertEquals(401, e.code)
        }
    }

    @Test
    fun readsUptimeKumaMonitors() = runBlocking {
        assumeTrue(kumaKey != null)
        val monitors = UptimeKumaClient("http://127.0.0.1:13001", "", kumaKey!!, false).monitors().associateBy { it.name }
        assertEquals(KumaStatus.UP, monitors.getValue("Grafana konteyner").status)
        assertTrue(monitors.getValue("Grafana konteyner").responseMillis!! >= 0)
        assertEquals(KumaStatus.DOWN, monitors.getValue("Kapalı servis").status)
        try {
            UptimeKumaClient("http://127.0.0.1:13001", "", "uk1_wrong", false).monitors()
            fail()
        } catch (e: PanelException) {
            assertEquals(401, e.code)
        }
    }

    @Test
    fun listsAndTogglesNginxProxyHosts() = runBlocking {
        assumeTrue(grafanaToken != null)
        val client = NginxProxyManagerClient("http://127.0.0.1:18081", "admin@qsa.test", "NpmPass12345", false)
        val hosts = client.proxyHosts()
        assertEquals(listOf("grafana.qsa.test", "kuma.qsa.test"), hosts.map { it.domains.single() })
        val grafana = hosts.first()
        assertEquals("http://172.17.0.1:13000", grafana.target)
        assertTrue(grafana.enabled)
        client.setEnabled(grafana, false)
        assertTrue(!client.proxyHosts().first().enabled)
        client.setEnabled(grafana, true)
        assertTrue(client.proxyHosts().first().enabled)
        try {
            NginxProxyManagerClient("http://127.0.0.1:18081", "admin@qsa.test", "yanlis", false).proxyHosts()
            fail()
        } catch (e: PanelException) {
            assertEquals("Nginx Proxy Manager e-posta veya parola hatalı.", e.message)
        }
    }
}
