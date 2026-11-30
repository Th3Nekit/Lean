package com.th3web.lean.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ServerRowTest {
    @Test
    fun fastestLatencyUsesTheSynchronousThemeAccent() {
        val accent = Color(0xFF12ABEF)

        assertEquals(
            accent,
            latencyTier(ms = 120, accent = accent).first,
        )
    }

    @Test
    fun slowerLatencyLeavesTheCallerAccentForThePublishedRamp() {
        val accent = Color(0xFF12ABEF)
        val fast = latencyTier(ms = 120, accent = accent)
        val slower = latencyTier(ms = 250, accent = accent)

        assertEquals(4, fast.second)
        assertEquals(3, slower.second)
        assertNotEquals(accent, slower.first)
    }

    @Test
    fun thresholdsAndTheUntestedTierComeFromTheKnobs() {
        val accent = Color(0xFF12ABEF)

        assertEquals(3, latencyTier(ms = 200, accent = accent).second)
        assertEquals(4, latencyTier(ms = 200, accent = accent, t1 = 250).second)

        assertEquals(0, latencyTier(ms = null, accent = accent).second)
        assertEquals(0, latencyTier(ms = -1, accent = accent).second)
    }
}
