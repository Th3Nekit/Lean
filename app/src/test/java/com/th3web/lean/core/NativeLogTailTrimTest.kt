package com.th3web.lean.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NativeLogTailTrimTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file(lines: Int): File =
        folder.newFile("neko.log").apply {
            writeText((1..lines).joinToString("\n", postfix = "\n") { "line $it" })
        }

    @Test
    fun aFileUnderTheCapIsLeftAlone() {
        val log = file(10)
        val before = log.readText()

        assertEquals(0, NativeLogTail(log).trimTo(maxBytes = 1_000_000, keepBytes = 4_096))
        assertEquals(before, log.readText())
    }

    @Test
    fun anOversizedFileKeepsItsTailAndLosesTheRest() {
        val log = file(5_000)
        val sizeBefore = log.length()

        val freed = NativeLogTail(log).trimTo(maxBytes = 4_096, keepBytes = 1_024)

        assertTrue("nothing was reclaimed", freed > 0)
        assertTrue("not actually smaller", log.length() < sizeBefore)
        assertTrue("kept far more than asked", log.length() <= 1_024)
        val kept = log.readLines().filter { it.isNotEmpty() }
        assertEquals("line 5000", kept.last())
        assertTrue("first kept line is a fragment: ${kept.first()}", kept.first().startsWith("line "))
    }

    @Test
    fun theReadOffsetFollowsTheFileDown() {
        val log = file(5_000)
        val tail = NativeLogTail(log)
        tail.readNewLines()

        tail.trimTo(maxBytes = 4_096, keepBytes = 1_024)

        assertEquals("a trim must not look like new content", emptyList<String>(), tail.readNewLines())
    }
}
