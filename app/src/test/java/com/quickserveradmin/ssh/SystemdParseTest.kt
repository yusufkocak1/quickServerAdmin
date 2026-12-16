package com.quickserveradmin.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemdParseTest {

    private val units = """
        cron.service                     loaded    active   running Regular background program processing daemon
        docker.service                   loaded    active   running Docker Application Container Engine
        ● nginx.service                  loaded    failed   failed  A high performance web server and a reverse proxy server
        ssh.service                      loaded    active   running OpenBSD Secure Shell server
        ufw.service                      loaded    active   exited  Uncomplicated firewall
        ● snapd.mounts.service           not-found inactive dead    snapd.mounts.service
        systemd-tmpfiles-clean.service   loaded    inactive dead    Cleanup of Temporary Directories
    """.trimIndent()

    private val files = """
        cron.service                           enabled         enabled
        docker.service                         enabled         enabled
        getty@.service                         enabled         enabled
        jenkins.service                        disabled        enabled
        nginx.service                          enabled         enabled
        ssh.service                            enabled         enabled
        systemd-tmpfiles-clean.service         static          -
        ufw.service                            enabled         enabled
    """.trimIndent()

    @Test
    fun parsesUnitsIncludingFailedMarkers() {
        val parsed = SystemdClient.parseUnits(units).associateBy { it.name }
        assertEquals(7, parsed.size)
        assertTrue(parsed.getValue("nginx.service").isFailed)
        assertEquals("A high performance web server and a reverse proxy server", parsed.getValue("nginx.service").description)
        assertTrue(parsed.getValue("docker.service").isRunning)
        assertEquals("exited", parsed.getValue("ufw.service").sub)
        assertTrue(parsed.getValue("ssh.service").isCritical)
    }

    @Test
    fun mergesEnabledStateAndAddsInstalledButNotLoadedServices() {
        val merged = SystemdClient.merge(SystemdClient.parseUnits(units), SystemdClient.parseUnitFiles(files)).associateBy { it.name }
        assertEquals("enabled", merged.getValue("docker.service").enabledState)
        assertEquals("static", merged.getValue("systemd-tmpfiles-clean.service").enabledState)
        assertEquals("disabled", merged.getValue("jenkins.service").enabledState)
        assertEquals("inactive", merged.getValue("jenkins.service").active)
        assertTrue("getty@.service" !in merged)
    }

    @Test
    fun parsesShowProperties() {
        val details = ServiceDetails(
            SystemdClient.parseProperties(
                "Id=nginx.service\nMainPID=1234\nMemoryCurrent=[not set]\nActiveEnterTimestamp=Mon 2026-12-14 10:00:01 UTC\nDescription=nginx=fast\n",
            ),
        )
        assertEquals("1234", details["MainPID"])
        assertEquals(null, details["MemoryCurrent"])
        assertEquals("nginx=fast", details["Description"])
    }
}
