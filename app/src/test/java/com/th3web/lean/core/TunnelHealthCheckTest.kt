package com.th3web.lean.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelHealthCheckTest {
    @Test
    fun aPassingProbeAsksForNothing() {
        val health = TunnelHealthCheck()

        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = true))
        assertEquals(0, health.failures)
    }

    @Test
    fun oneFailureIsNotEnoughToTouchTheTunnel() {
        val health = TunnelHealthCheck()

        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = false))
    }

    @Test
    fun twoFailuresInARowResetTheConnections() {
        val health = TunnelHealthCheck()

        health.onProbe(ok = false)

        assertEquals(TunnelHealthCheck.Action.Reset, health.onProbe(ok = false))
    }

    @Test
    fun theResetIsAskedForOnceNotOnEveryLaterFailure() {
        val health = TunnelHealthCheck()

        health.onProbe(ok = false)
        assertEquals(TunnelHealthCheck.Action.Reset, health.onProbe(ok = false))

        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = false))
    }

    @Test
    fun aTunnelThatStaysSilentAfterTheResetIsRestarted() {
        val health = TunnelHealthCheck()

        repeat(3) { health.onProbe(ok = false) }

        assertEquals(TunnelHealthCheck.Action.Restart, health.onProbe(ok = false))
    }

    @Test
    fun aRestartStartsTheEvidenceOverSoTheNewSessionIsJudgedOnItsOwn() {
        val health = TunnelHealthCheck()
        repeat(4) { health.onProbe(ok = false) }

        assertEquals(0, health.failures)
        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = false))
    }

    @Test
    fun aSingleSuccessClearsTheHistory() {
        val health = TunnelHealthCheck()
        health.onProbe(ok = false)

        health.onProbe(ok = true)

        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = false))
    }

    @Test
    fun resetForgetsTheHistoryToo() {
        val health = TunnelHealthCheck()
        health.onProbe(ok = false)

        health.reset()

        assertEquals(TunnelHealthCheck.Action.None, health.onProbe(ok = false))
    }

    @Test
    fun theEscalationThresholdsAreTheOnesTheServiceReliesOn() {
        assertEquals(2, TunnelHealthCheck.FAILURES_BEFORE_RESET)
        assertEquals(4, TunnelHealthCheck.FAILURES_BEFORE_RESTART)
    }

    @Test
    fun aQuietTunnelNobodyDoubtsWaitsOutTheIdleThreshold() {
        val idleMs = TunnelHealthCheck.IDLE_BEFORE_PROBE_MS
        val start = 1_000_000_000L

        assertFalse(TunnelHealthCheck.probeDue(start + ms(idleMs - 1), start, start, null, idleMs))
        assertTrue(TunnelHealthCheck.probeDue(start + ms(idleMs), start, start, null, idleMs))
    }

    @Test
    fun trafficArrivingKeepsAnUndoubtedTunnelFromBeingProbed() {
        val idleMs = TunnelHealthCheck.IDLE_BEFORE_PROBE_MS
        val start = 1_000_000_000L
        val now = start + ms(idleMs * 3)

        assertFalse(TunnelHealthCheck.probeDue(now, now - ms(1_000), start, null, idleMs))
    }

    @Test
    fun aFailedProbeIsConfirmedOnTheShortClockNotAfterAnotherIdleWait() {
        val idleMs = TunnelHealthCheck.IDLE_BEFORE_PROBE_IDLE_MS
        val failedAt = 5_000_000_000L
        val retry = TunnelHealthCheck.RETRY_AFTER_FAILURE_MS

        assertFalse(TunnelHealthCheck.probeDue(failedAt + ms(retry - 1), failedAt, failedAt, failedAt, idleMs))
        assertTrue(TunnelHealthCheck.probeDue(failedAt + ms(retry), failedAt, failedAt, failedAt, idleMs))
        assertTrue(retry < TunnelHealthCheck.IDLE_BEFORE_PROBE_MS)
    }

    private fun ms(value: Long) = value * 1_000_000L
}
