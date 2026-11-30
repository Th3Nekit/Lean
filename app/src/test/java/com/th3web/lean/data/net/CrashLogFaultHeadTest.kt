package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogFaultHeadTest {
    private fun goDump(appLines: Int = 20, tailGoroutines: Int = 400): List<String> = buildList {
        repeat(appLines) { add("INFO[0000] app line $it") }
        add("fatal error: unexpected signal during runtime execution")
        add("[signal SIGSEGV: segmentation violation code=0x1 addr=0x0]")
        add("goroutine 42 gp=0x74d4 m=7 [running]:")
        add("runtime.throw({0x1?, 0x2?})")
        repeat(tailGoroutines) { add("goroutine $it gp=0x0 m=nil [chan receive]:") }
    }

    @Test
    fun theFaultLineSurvivesADumpFarLongerThanTheCap() {
        val kept = CrashRedactor.logLines(goDump())
        assertTrue(
            "the fatal line must be kept — it is the whole diagnosis:\n" + kept.joinToString("\n"),
            kept.any { it.contains("fatal error") },
        )
        assertTrue(
            "the signal line names the fault kind",
            kept.any { it.contains("SIGSEGV") },
        )
    }

    @Test
    fun contextBeforeTheFaultIsKeptSoTheCrashCanBeTiedToWhatRan() {
        val kept = CrashRedactor.logLines(goDump())
        assertTrue(
            "some app lines before the fault must survive, otherwise the dump says " +
                "nothing about which connection produced it",
            kept.any { it.contains("app line") },
        )
    }

    @Test
    fun anOrdinaryLogWithNoFaultStillKeepsItsTail() {
        val ordinary = (1..200).map { "INFO[0000] line $it" }
        val kept = CrashRedactor.logLines(ordinary)
        assertTrue("the newest line must be present", kept.any { it.contains("line 200") })
        assertEquals(CrashRedactor.MAX_LOG_LINES, kept.size)
    }

    @Test
    fun theCapIsStillRespected() {
        val kept = CrashRedactor.logLines(goDump())
        assertTrue(kept.size <= CrashRedactor.MAX_LOG_LINES)
        assertTrue(kept.sumOf { it.length } <= CrashRedactor.MAX_LOG_TOTAL_CHARS)
    }
}
