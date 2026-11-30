package com.th3web.lean.ui.screen

import kotlin.math.exp
import kotlin.math.ln
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedDialTest {
    private val ramp = listOf(0.0, 4.2, 31.0, 96.0, 180.0, 255.0, 298.0, 305.0)

    private fun needle(rate: Double, peak: Double): Float = dialFraction(rate, dialMax(peak))

    @Test
    fun aDialOpenedAtTheLastRunsRangeFollowsARisingRateUpwardsOnly() {
        var peak = 305.0
        var previous = 0f
        ramp.forEach { rate ->
            peak = maxOf(peak, rate)
            val now = needle(rate, peak)
            assertTrue("на $rate Мбит/с стрелка ушла с $previous на $now", now >= previous)
            previous = now
        }
        assertTrue("стрелка дошла только до $previous", previous > 0.5f)
    }

    @Test
    fun theRangeOnlyEverGrowsWithWhatTheDialHasToFit() {
        val ranges = (0..4_000 step 25).map { dialMax(it.toDouble()) }
        assertEquals(ranges.sorted(), ranges)
    }

    @Test
    fun everyRangeTheDialCanSettleOnCarriesItsNumberAtTheEndOfTheArc() {
        DIAL_STEPS.forEach { range ->
            val labelled = dialLabels(range).any { (fraction, text) ->
                fraction >= 0.999f && text.isNotEmpty()
            }
            assertTrue("$range Мбит/с: конец дуги без подписи", labelled)
        }
    }

    @Test
    fun aRangeTheDialZoomedToIsStillTheSameRange() {
        DIAL_STEPS.forEach { range ->
            val settled = exp(ln(range.toFloat())).toDouble()
            val labelled = dialLabels(settled).any { (fraction, text) ->
                fraction >= 0.999f && text.isNotEmpty()
            }
            assertTrue("$range Мбит/с после зума ($settled): конец дуги без подписи", labelled)
        }
    }

    @Test
    fun theNeedleNeverLeavesTheArcWhateverItIsHanded() {
        listOf(-5.0, 0.0, 0.004, 99.9, 1_000_000.0).forEach { rate ->
            val fraction = dialFraction(rate, 100.0)
            assertTrue("$rate Мбит/с -> $fraction", fraction >= 0f && fraction <= 1f)
        }
        assertEquals(0f, dialFraction(50.0, 0.0), 0.0001f)
    }

    @Test
    fun theBottomOfARangeGetsAReadablePartOfTheArc() {
        val low = dialFraction(8.0, 100.0)
        val higher = dialFraction(25.0, 100.0)
        assertTrue("8 -> $low, 25 -> $higher", higher - low > 0.15f)
    }
}
