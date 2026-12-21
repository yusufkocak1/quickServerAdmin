package com.quickserveradmin.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ProcessMonitorTest {

    private val containerId = "ab".repeat(32)

    private fun stat(pid: Int, name: String, ppid: Int, ticks: Int, startTime: Int) =
        "$pid/stat:$pid ($name) S $ppid 0 0 0 -1 0 0 0 0 0 $ticks 0 0 0 20 0 1 0 $startTime 0 0"

    private fun output(cpu: String, javaTicks: Int, workerTicks: Int, workerStart: Int = 60) = """
@info
cpus=4
page=4096
@cpu
cpu  $cpu
@stat
${stat(2, "kthreadd", 0, 9, 0)}
${stat(9, "kworker/0:1", 2, 9, 0)}
${stat(100, "java", 1, javaTicks, 50)}
${stat(200, "nginx: (worker)", 1, workerTicks, workerStart)}
${stat(201, "nginx", 1, 0, 61)}
${stat(300, "very-long-proce", 1, 0, 70)}
@mem
MemTotal:       1000 kB
MemAvailable:    400 kB
SwapTotal:         0 kB
SwapFree:          0 kB
@statm
2/statm:0 0 0 0 0 0 0
9/statm:0 0 0 0 0 0 0
100/statm:9000 1000 100 0 0 0 0
200/statm:900 50 40 0 0 0 0
201/statm:900 45 40 0 0 0 0
300/statm:900 10 5 0 0 0 0
@cgroup
100/cgroup:0::/system.slice/docker-$containerId.scope
200/cgroup:0::/system.slice/nginx.service
201/cgroup:0::/system.slice/nginx.service
300/cgroup:0::/user.slice/user-0.slice/session-3.scope
@ps
    100 1000                             java -jar app.jar --name=x
    200 www-data                         nginx: worker process
    300 root                             /usr/bin/very-long-process-name --flag
"""

    private val before = ProcessMonitor.parse(output("100 0 100 800 0 0 0 0 50 0", javaTicks = 10, workerTicks = 5))
    private val after = ProcessMonitor.parse(output("200 0 200 1400 0 0 0 0 90 0", javaTicks = 90, workerTicks = 45))

    @Test
    fun calculatesUsageBetweenSamples() {
        val snapshot = ProcessMonitor.snapshot(before, after, mapOf(containerId to "jenkins"))
        assertEquals(25.0, snapshot.cpuPercent, 0.001)
        assertEquals(600L * 1024, snapshot.memUsed)
        val java = snapshot.processes.first { it.pid == 100 }
        assertEquals(10.0, java.cpuPercent, 0.001)
        assertEquals(1000L * 4096, java.memoryBytes)
        assertEquals("java -jar app.jar --name=x", java.command)
        assertEquals(ProcessOwner(OwnerKind.CONTAINER, "jenkins"), java.owner)
    }

    @Test
    fun skipsKernelThreadsAndExpandsTruncatedNames() {
        assertEquals(listOf(100, 200, 201, 300), after.processes.map { it.pid })
        assertEquals("nginx: (worker)", after.processes[1].name)
        assertEquals("very-long-process-name", after.processes[3].name)
    }

    @Test
    fun groupsByOwnerAndCountsSharedMemoryOnce() {
        val groups = ProcessMonitor.snapshot(before, after, emptyMap()).groups.associateBy { it.owner }
        val nginx = groups.getValue(ProcessOwner(OwnerKind.SERVICE, "nginx"))
        assertEquals(2, nginx.processes.size)
        assertEquals((10L + 5 + 40) * 4096, nginx.memoryBytes)
        assertTrue(ProcessOwner(OwnerKind.CONTAINER, containerId.take(12)) in groups)
        assertTrue(ProcessOwner(OwnerKind.PROCESS, "very-long-process-name") in groups)
    }

    @Test
    fun ignoresOldTicksWhenPidIsReused() {
        val reused = ProcessMonitor.parse(output("200 0 200 1400 0 0 0 0 0 0", javaTicks = 90, workerTicks = 8, workerStart = 999))
        assertEquals(1.0, ProcessMonitor.snapshot(before, reused, emptyMap()).processes.first { it.pid == 200 }.cpuPercent, 0.001)
    }

    @Test
    fun readsProcessesFromRealLinuxHost() {
        assumeTrue(File("/proc/self/stat").exists())
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-s"))
        process.outputStream.use { it.write(ProcessMonitor.SCRIPT.toByteArray()) }
        val sample = ProcessMonitor.parse(process.inputStream.bufferedReader().readText())
        val self = sample.processes.first { it.pid == File("/proc/self").canonicalFile.name.toInt() }
        assertTrue(sample.totalTicks > 0)
        assertTrue(self.ticks > 0 && self.memoryBytes > 0)
        assertTrue(self.command.contains("java"))
    }
}
