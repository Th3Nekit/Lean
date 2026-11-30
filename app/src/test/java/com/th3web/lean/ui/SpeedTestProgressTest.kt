package com.th3web.lean.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestProgressTest {
    private val start = 7_000_000_000L

    private fun at(ms: Long) = start + ms * 1_000_000L

    private data class Entered(
        val step: RunProgress.Step,
        val viaTunnel: Boolean,
        val atMs: Long,
    )

    private val run = listOf(
        Entered(RunProgress.Step.Search, viaTunnel = true, atMs = 0),
        Entered(RunProgress.Step.Latency, viaTunnel = true, atMs = 3_200),
        Entered(RunProgress.Step.Download, viaTunnel = true, atMs = 4_050),
        Entered(RunProgress.Step.Upload, viaTunnel = true, atMs = 12_400),
        Entered(RunProgress.Step.Search, viaTunnel = false, atMs = 21_000),
        Entered(RunProgress.Step.Latency, viaTunnel = false, atMs = 23_600),
        Entered(RunProgress.Step.Download, viaTunnel = false, atMs = 24_300),
        Entered(RunProgress.Step.Upload, viaTunnel = false, atMs = 32_500),
    )

    @Test
    fun theBarMovesWhileAServerIsBeingChosenWithNoSamplesAtAll() {
        val progress = RunProgress(legs = 1, startedAt = start)
        val early = progress.at(at(500))
        val later = progress.at(at(1_500))
        val muchLater = progress.at(at(9_000))
        assertTrue("после 500 мс поиска: $early", early > 0f)
        assertTrue("$later после $early", later > early)
        assertTrue("$muchLater после $later", muchLater > later)
    }

    @Test
    fun nothingInATwolegRunHoldsTheBarStillAndNothingPullsItBack() {
        val progress = RunProgress(legs = 2, startedAt = start)
        var previous = 0f
        var movedAt = 0L
        var longestStall = 0L
        for (ms in 0L..41_000L step STEP_MS) {
            run.filter { it.atMs == ms }.forEach { progress.enter(it.step, it.viaTunnel, at(ms)) }
            val now = progress.at(at(ms))
            assertTrue("$ms мс: $now после $previous", now >= previous)
            if (now > previous) {
                longestStall = maxOf(longestStall, ms - movedAt)
                movedAt = ms
            }
            previous = now
        }
        assertTrue("бар стоял $longestStall мс", longestStall <= 2 * STEP_MS)
        assertTrue("к концу прогона бар дошёл только до $previous", previous > 0.98f)
    }

    @Test
    fun theTunnelLegOwnsTheFirstHalfAndTheDirectLegTheSecond() {
        val first = RunProgress(legs = 2, startedAt = start)
        first.enter(RunProgress.Step.Upload, viaTunnel = true, nowNanos = at(0))
        assertEquals(0.5f, first.at(at(60_000)), 0.005f)

        val second = RunProgress(legs = 2, startedAt = start)
        second.enter(RunProgress.Step.Search, viaTunnel = false, nowNanos = at(0))
        assertEquals(0.5f, second.at(at(0)), 0.001f)
    }

    @Test
    fun aTransferWindowFillsItsShareAtAnEvenPace() {
        val progress = RunProgress(legs = 1, startedAt = start)
        progress.enter(RunProgress.Step.Download, viaTunnel = true, nowNanos = at(0))
        val opened = progress.at(at(0))
        val middle = progress.at(at(4_000))
        val closed = progress.at(at(8_000))
        assertEquals(middle - opened, closed - middle, 0.002f)
    }

    @Test
    fun aWindowThatOverrunsItsDeadlineKeepsTheBarMoving() {
        val progress = RunProgress(legs = 1, startedAt = start)
        progress.enter(RunProgress.Step.Upload, viaTunnel = true, nowNanos = at(0))
        val atDeadline = progress.at(at(8_000))
        val windingDown = progress.at(at(9_500))
        assertTrue("$windingDown после $atDeadline", windingDown > atDeadline)
        assertTrue("перебор дотянул бар до $windingDown", windingDown < 1f)
    }

    @Test
    fun theTwoTransfersOwnMostOfTheBarBecauseTheyAreMostOfTheRun() {
        val progress = RunProgress(legs = 1, startedAt = start)
        progress.enter(RunProgress.Step.Download, viaTunnel = true, nowNanos = at(0))
        val beforeTransfers = progress.at(at(0))
        assertTrue(
            "поиску и задержке досталось $beforeTransfers прогона",
            1f - beforeTransfers > 0.7f,
        )
    }

    @Test
    fun aStragglingSampleFromTheStepJustFinishedCannotPullTheBarBack() {
        val progress = RunProgress(legs = 2, startedAt = start)
        progress.enter(RunProgress.Step.Upload, viaTunnel = true, nowNanos = at(0))
        val reached = progress.at(at(4_000))
        progress.enter(RunProgress.Step.Latency, viaTunnel = true, nowNanos = at(4_100))
        assertTrue("$reached упало до ${progress.at(at(4_100))}", progress.at(at(4_100)) >= reached)
    }

    @Test
    fun theBarCannotPassTheEndHoweverLongAStepRuns() {
        val progress = RunProgress(legs = 1, startedAt = start)
        progress.enter(RunProgress.Step.Upload, viaTunnel = true, nowNanos = at(0))
        assertTrue(progress.at(at(10_000_000)) <= 1f)
    }

    private companion object {
        const val STEP_MS = 100L
    }
}
