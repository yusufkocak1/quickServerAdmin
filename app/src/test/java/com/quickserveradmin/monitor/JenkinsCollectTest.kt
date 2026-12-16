package com.quickserveradmin.monitor

import com.quickserveradmin.jenkins.JenkinsBuild
import com.quickserveradmin.jenkins.JenkinsJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class JenkinsCollectTest {

    private val folder = "com.cloudbees.hudson.plugins.folder.Folder"
    private val multibranch = "org.jenkinsci.plugins.workflow.multibranch.WorkflowMultiBranchProject"
    private val pipeline = "org.jenkinsci.plugins.workflow.job.WorkflowJob"

    private val tree = mapOf(
        emptyList<String>() to listOf(
            JenkinsJob("deploy", color = "blue", type = pipeline, lastBuild = JenkinsBuild(12, "SUCCESS", timestamp = 100)),
            JenkinsJob("team", type = folder),
            JenkinsJob("never-built", color = "notbuilt", type = pipeline),
        ),
        listOf("team") to listOf(
            JenkinsJob("api", type = multibranch),
            JenkinsJob("nightly", color = "red", type = pipeline, lastBuild = JenkinsBuild(7, "FAILURE", timestamp = 50)),
        ),
        listOf("team", "api") to listOf(
            JenkinsJob("main", color = "blue_anime", type = pipeline, lastBuild = JenkinsBuild(31, null, building = true, timestamp = 300)),
            JenkinsJob("feature%2Flogin", color = "red", type = pipeline, lastBuild = JenkinsBuild(4, "FAILURE", timestamp = 200)),
            JenkinsJob("deep", type = folder),
        ),
        listOf("team", "api", "deep") to listOf(
            JenkinsJob("too-deep", color = "blue", type = pipeline, lastBuild = JenkinsBuild(1, "SUCCESS")),
        ),
    )

    @Test
    fun walksFoldersAndMultibranchUpToTwoLevels() = runBlocking {
        val builds = MonitorCollector.collectJenkins { path -> tree[path].orEmpty() }.associateBy { it.job }
        assertEquals(setOf("deploy", "team / nightly", "team / api / main", "team / api / feature/login"), builds.keys)
        assertEquals(true, builds.getValue("team / api / main").building)
        assertEquals(null, builds.getValue("team / api / main").result)
        assertEquals("FAILURE", builds.getValue("team / api / feature/login").result)
        assertEquals(300, builds.getValue("team / api / main").timestamp)
    }

    @Test
    fun stopsAtJobLimit() = runBlocking {
        assertEquals(2, MonitorCollector.collectJenkins(maxJobs = 2) { path -> tree[path].orEmpty() }.size)
    }
}
