package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadReadingTest {
    private fun reading(idle: Int, loaded: Int, mbps: Double = 50.0, starved: Boolean = false) =
        LoadReading(idleMs = idle, loadedMs = loaded, mbps = mbps, bytes = 8L * 1024 * 1024, starved = starved)

    @Test
    fun twoServersWithTheSameQuietPingAreToldApartByWhatLoadDoesToThem() {
        val calm = reading(idle = 30, loaded = 44)
        val choking = reading(idle = 30, loaded = 620)
        assertEquals(calm.idleMs, choking.idleMs)
        assertEquals(LoadReading.Hold.Steady, calm.hold)
        assertEquals(LoadReading.Hold.Collapses, choking.hold)
    }

    @Test
    fun theVerdictFollowsTheAddedDelayNotTheAbsoluteLatency() {
        val farButSteady = reading(idle = 210, loaded = 240)
        val nearButSlipping = reading(idle = 20, loaded = 150)
        assertEquals(LoadReading.Hold.Steady, farButSteady.hold)
        assertEquals(LoadReading.Hold.Slips, nearButSlipping.hold)
    }

    @Test
    fun theThresholdsAreTheBoundariesTheyClaimToBe() {
        assertEquals(LoadReading.Hold.Steady, reading(idle = 10, loaded = 10 + LoadReading.STEADY_MS).hold)
        assertEquals(LoadReading.Hold.Slips, reading(idle = 10, loaded = 11 + LoadReading.STEADY_MS).hold)
        assertEquals(LoadReading.Hold.Slips, reading(idle = 10, loaded = 10 + LoadReading.SLIPS_MS).hold)
        assertEquals(LoadReading.Hold.Collapses, reading(idle = 10, loaded = 11 + LoadReading.SLIPS_MS).hold)
    }

    @Test
    fun answeringFasterUnderLoadIsNotNegativeDelay() {
        val reading = reading(idle = 90, loaded = 70)
        assertEquals(0, reading.deltaMs)
        assertEquals(LoadReading.Hold.Steady, reading.hold)
    }

    @Test
    fun aServerThatCarriesDataButAnswersNothingIsTheWorstCaseNotADeadOne() {
        val starved = reading(idle = 25, loaded = 3_000, mbps = 94.0, starved = true)
        assertEquals(LoadReading.Hold.Collapses, starved.hold)
        assertTrue(starved.mbps > 0)
        assertTrue(starved.loadedMs > 0)
    }

    @Test
    fun theTestAdmitsToTheTrafficItIsAllowedToSpend() {
        assertEquals(16L * 1024 * 1024, LoadCheck.MAX_BYTES)
        assertTrue("one stream never fills a queue", LoadCheck.STREAMS > 1)
        assertTrue("the ramp has to fit inside the window", LoadCheck.RAMP_MS < LoadCheck.WINDOW_MS)
    }
}
