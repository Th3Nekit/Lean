package com.th3web.lean.core.plugin

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PluginProcessStopRobolectricTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun stoppingAHelperThatNeverStartedStillRemovesItsConfig() {
        val work = folder.newFolder("work")
        val config = File(work, "naive.json").apply { writeText("""{"listen":"socks://127.0.0.1:1"}""") }
        val process = PluginProcess(
            context = RuntimeEnvironment.getApplication(),
            plugin = NativePlugin.Naive,
            configFile = config,
            arguments = listOf(config.absolutePath),
            environment = emptyMap(),
            workingDirectory = work,
        )

        runCatching { process.start() }
        process.stop()

        assertFalse("a config holding credentials must not outlive the session", config.exists())
    }

    @Test
    fun stoppingAHelperAlsoRemovesTrackedExtraFiles() {
        val work = folder.newFolder("work-extra")
        val config = File(work, "naive.json").apply { writeText("""{"listen":"socks://127.0.0.1:1"}""") }
        val cert = File(work, "naive-1.crt").apply { writeText("cert-data") }
        val process = PluginProcess(
            context = RuntimeEnvironment.getApplication(),
            plugin = NativePlugin.Naive,
            configFile = config,
            arguments = listOf(config.absolutePath),
            environment = emptyMap(),
            workingDirectory = work,
            extraFiles = listOf(cert),
        )

        runCatching { process.start() }
        process.stop()

        assertFalse(config.exists())
        assertFalse(cert.exists())
    }
}
