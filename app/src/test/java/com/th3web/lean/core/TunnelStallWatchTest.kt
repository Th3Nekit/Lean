package com.th3web.lean.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelStallWatchTest {
    private val second = 1_000_000_000L
    private val watch = TunnelStallWatch(
        stallAfterMs = 45_000,
        minUplinkBytes = 16 * 1024,
        minFailures = 4,
        rearmAfterMs = 240_000,
    )

    private fun run(
        seconds: Int,
        up: (Int) -> Long,
        down: (Int) -> Long,
        failures: (Int) -> Long = { 0L },
    ): Int? {
        for (t in 0..seconds) {
            if (watch.sample(up(t), down(t), failures(t), t * second)) return t
        }
        return null
    }

    @Test
    fun itFiresOnceTrafficGoesOutAndNoneComesBack() {
        val at = run(120, up = { it * 4_096L }, down = { 100_000L })
        assertTrue("expected a stall, got none", at != null)
        assertTrue("fired too early at ${at}s", at!! >= 45)
    }

    @Test
    fun anIdleTunnelIsNeverTouched() {
        assertTrue(run(600, up = { 50_000L }, down = { 100_000L }) == null)
    }

    @Test
    fun aLiveTunnelIsNeverTouched() {
        assertTrue(run(600, up = { it * 4_096L }, down = { it * 512L }) == null)
    }

    @Test
    fun aTrickleOutIsNotEnoughToCallItStalled() {
        assertTrue(run(600, up = { 50_000L + it * 8L }, down = { 100_000L }) == null)
    }

    @Test
    fun itDoesNotFireAgainInsideTheCooldown() {
        val first = run(120, up = { it * 4_096L }, down = { 100_000L })
        assertTrue(first != null)
        var again = false
        for (t in 121..(first!! + 239)) {
            if (watch.sample(t * 4_096L, 100_000L, 0L, t * second)) again = true
        }
        assertFalse("fired again while the first reset was still settling", again)
    }

    @Test
    fun aTunnelStillWedgedAfterTheCooldownIsTriedAgain() {
        val first = run(120, up = { it * 4_096L }, down = { 100_000L })
        assertTrue(first != null)
        var again: Int? = null
        for (t in 121..900) {
            if (watch.sample(t * 4_096L, 100_000L, 0L, t * second)) {
                again = t
                break
            }
        }
        assertTrue("a tunnel wedged for a quarter of an hour was never retried", again != null)
        assertTrue("retried too soon at ${again}s", again!! - first!! >= 240)
    }

    @Test
    fun itArmsAgainAfterTheDownlinkRecovers() {
        assertTrue(run(120, up = { it * 4_096L }, down = { 100_000L }) != null)
        watch.sample(121 * 4_096L, 100_001L, 0L, 121 * second)
        var fired = false
        for (t in 122..400) {
            if (watch.sample(t * 4_096L, 100_001L, 0L, t * second)) fired = true
        }
        assertTrue("a second episode must be caught too", fired)
    }

    @Test
    fun countersGoingBackwardsStartTheMeasurementOver() {
        watch.sample(9_000_000L, 5_000_000L, 7L, 10 * second)
        assertFalse(watch.sample(0, 0, 0L, 11 * second))
        assertTrue(run(120, up = { it * 4_096L }, down = { 0L }) != null)
    }

    @Test
    fun aWedgeThatNeverCarriesAByteIsStillCaughtByItsFailures() {
        val at = run(
            120,
            up = { 50_000L },
            down = { 100_000L },
            failures = { it.toLong() / 4 },
        )
        assertTrue("a tunnel failing every connection must not pass as idle", at != null)
        assertTrue("fired too early at ${at}s", at!! >= 45)
    }

    @Test
    fun aLoneFailureIsNotAStall() {
        val at = run(
            600,
            up = { 50_000L },
            down = { 100_000L },
            failures = { if (it < 10) 0L else 1L },
        )
        assertTrue("one dead host must not count as a wedged tunnel", at == null)
    }
}
