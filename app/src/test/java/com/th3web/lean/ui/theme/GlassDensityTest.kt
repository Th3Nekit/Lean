package com.th3web.lean.ui.theme

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlassDensityTest {
    private val backgroundBlur = 20

    @After
    fun reset() {
        LeanOptions.glassPanels = false
        LeanOptions.glassTint = 60
        LeanOptions.bgImageBlur = 0
    }

    private fun blurAt(density: Int): Int {
        LeanOptions.bgImageBlur = backgroundBlur
        LeanOptions.glassTint = density
        return glassBlur()
    }

    @Test
    fun aLowDensityAddsNoFrostingOfItsOwn() {
        assertEquals(backgroundBlur, blurAt(1))
    }

    @Test
    fun fullDensityIsTheFullFrosting() {
        assertTrue("expected a real frost, got ${blurAt(100)}", blurAt(100) >= 45)
    }

    @Test
    fun theFrostingOnlyEverGrowsWithTheDensity() {
        val samples = (0..100 step 5).map(::blurAt)
        assertEquals(samples.sorted(), samples)
    }

    @Test
    fun aHeavilyBlurredBackgroundIsNeverSharpenedByThePanel() {
        LeanOptions.bgImageBlur = 80
        listOf(0, 1, 50, 100).forEach { density ->
            LeanOptions.glassTint = density
            assertEquals("at $density%", 80, glassBlur())
        }
    }

    @Test
    fun zeroDensityMeansThePanelPaintsNothingAtAll() {
        LeanOptions.glassPanels = true
        LeanOptions.glassTint = 0
        assertTrue(glassPanelIsInvisible())

        LeanOptions.glassTint = 1
        assertTrue("1% is a panel, however faint", !glassPanelIsInvisible())

        LeanOptions.glassPanels = false
        LeanOptions.glassTint = 0
        assertTrue(!glassPanelIsInvisible())
    }
}
