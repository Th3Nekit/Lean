package com.th3web.lean.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CorePauseGuardTest {
    private val allowed = setOf("DozePause.kt", "NekoEngine.kt", "LeanNativePlatform.kt")

    private val sources: List<File> by lazy {
        val root = File("src/main/java")
        assertTrue("cannot find sources from ${File(".").absolutePath}", root.isDirectory)
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun onlyTheDozeSwitchMayPutTheCoreToSleep() {
        val callers = sources.filter { file ->
            file.name !in allowed && file.readLines().any { line ->
                Regex("""\.(sleep|wake)\(\)""").containsMatchIn(line.substringBefore("//"))
            }
        }.map { it.name }.sorted()

        assertEquals(
            "these pause the core outside [DozePause]; see this test for why that is fatal",
            emptyList<String>(),
            callers,
        )
    }

    @Test
    fun nothingPausesOnTheScreenTurningOff() {
        val watchers = sources.filter { it.readText().contains("ACTION_SCREEN_OFF") }
            .map { it.name }
            .sorted()

        assertEquals(
            "a screen watcher is back; it is how the core got paused in a pocket",
            emptyList<String>(),
            watchers,
        )
    }

    @Test
    fun theSwitchShipsOff() {
        assertEquals(false, com.th3web.lean.data.Settings().dozePause)
    }
}
