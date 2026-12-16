package com.quickserveradmin.ssh

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerStatsParseTest {

    @Test
    fun parsesScriptOutput() {
        val stats = ServerStatsCollector.parse(
            """
            host=vds-01
            os=Ubuntu 24.04.1 LTS
            load=0.42
            cpus=4
            mem=8331984896 6157398016
            disk=84145102848 21474836480
            uptime=123456.78
            docker=7
            """.trimIndent(),
        )
        assertEquals("vds-01", stats.hostname)
        assertEquals("Ubuntu 24.04.1 LTS", stats.os)
        assertEquals(0.42, stats.load1, 0.0)
        assertEquals(4, stats.cpus)
        assertEquals(8331984896 - 6157398016, stats.memUsed)
        assertEquals(21474836480, stats.diskUsed)
        assertEquals(123456, stats.uptimeSeconds)
        assertEquals(7, stats.dockerRunning)
    }

    @Test
    fun toleratesMissingValues() {
        val stats = ServerStatsCollector.parse("host=x\nmem=\n")
        assertEquals(0, stats.memTotal)
        assertEquals(null, stats.dockerRunning)
    }
}
