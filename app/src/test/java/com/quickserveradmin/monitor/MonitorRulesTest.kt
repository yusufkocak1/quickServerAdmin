package com.quickserveradmin.monitor

import com.quickserveradmin.data.MonitoringSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorRulesTest {

    private val settings = MonitoringSettings(enabled = true, diskThresholdPercent = 90)

    private fun check(
        reachable: Boolean = true,
        disk: Int? = 50,
        containers: List<ContainerSnapshot>? = null,
        jenkins: List<JenkinsSnapshot>? = null,
    ) = ServerCheck("s1", "Prod", 0, reachable, diskPercent = disk, containers = containers, jenkins = jenkins)

    @Test
    fun alertsOnceWhenServerGoesDownAndOnRecovery() {
        val down = MonitorRules.evaluate(settings, check(), check(reachable = false))
        assertEquals(listOf(AlertLevel.CRITICAL), down.map { it.level })
        assertTrue(MonitorRules.evaluate(settings, check(reachable = false), check(reachable = false)).isEmpty())
        val up = MonitorRules.evaluate(settings, check(reachable = false), check())
        assertEquals(listOf(AlertLevel.RECOVERED), up.map { it.level })
    }

    @Test
    fun firstCheckOfUnreachableServerAlerts() {
        assertEquals(1, MonitorRules.evaluate(settings, null, check(reachable = false)).size)
        assertTrue(MonitorRules.evaluate(settings, null, check()).isEmpty())
    }

    @Test
    fun diskThresholdCrossingAlertsOnlyOnTransition() {
        assertEquals("Prod diski %93 dolu", MonitorRules.evaluate(settings, check(disk = 85), check(disk = 93)).single().title)
        assertTrue(MonitorRules.evaluate(settings, check(disk = 93), check(disk = 95)).isEmpty())
        assertEquals(AlertLevel.RECOVERED, MonitorRules.evaluate(settings, check(disk = 95), check(disk = 70)).single().level)
    }

    @Test
    fun detectsStoppedRestartingAndRecoveredContainers() {
        val before = check(containers = listOf(ContainerSnapshot("web", "running"), ContainerSnapshot("db", "running"), ContainerSnapshot("job", "exited")))
        val after = check(containers = listOf(ContainerSnapshot("web", "exited"), ContainerSnapshot("db", "restarting"), ContainerSnapshot("job", "exited"), ContainerSnapshot("new", "running")))
        val alerts = MonitorRules.evaluate(settings, before, after).associateBy { it.key }
        assertEquals(AlertLevel.CRITICAL, alerts.getValue("container:web").level)
        assertEquals(AlertLevel.WARNING, alerts.getValue("container:db").level)
        assertEquals(2, alerts.size)
        val recovered = MonitorRules.evaluate(settings, after, before).associateBy { it.key }
        assertEquals(AlertLevel.RECOVERED, recovered.getValue("container:web").level)
    }

    @Test
    fun reportsNewFailedJenkinsBuildsOnly() {
        val before = check(jenkins = listOf(JenkinsSnapshot("api", 10, "SUCCESS"), JenkinsSnapshot("web", 5, null)))
        val after = check(jenkins = listOf(JenkinsSnapshot("api", 11, "FAILURE"), JenkinsSnapshot("web", 5, "FAILURE")))
        assertEquals(setOf("jenkins:api", "jenkins:web"), MonitorRules.evaluate(settings, before, after).map { it.key }.toSet())
        assertTrue(MonitorRules.evaluate(settings, after, after).isEmpty())
    }

    @Test
    fun keepsBoundedHistoryAndDropsRemovedServers() {
        var state = MonitorState()
        repeat(60) { i -> state = state.record(ServerCheck("s1", "Prod", i.toLong(), true, cpuPercent = i)) }
        state = state.record(ServerCheck("s2", "Eski", 0, true))
        assertEquals(48, state.history.getValue("s1").size)
        assertEquals(59, state.history.getValue("s1").last().cpuPercent)
        assertEquals(12, state.history.getValue("s1").first().cpuPercent)
        val retained = state.retain(setOf("s1"))
        assertEquals(setOf("s1"), retained.checks.keys)
        assertEquals(setOf("s1"), retained.history.keys)
    }
}
