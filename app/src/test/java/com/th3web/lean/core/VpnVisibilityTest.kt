package com.th3web.lean.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnVisibilityTest {
    @Test
    fun onlyInstalledAppsAreOffered() {
        val installed = setOf("ru.sberbankmobile", "com.example.notabank")
        assertEquals(setOf("ru.sberbankmobile"), VpnVisibility.installedCandidates(installed))
    }

    @Test
    fun nothingInstalledMeansNothingToDo() {
        assertTrue(VpnVisibility.installedCandidates(setOf("com.example.one")).isEmpty())
    }

    @Test
    fun userPicksSurviveTheMerge() {
        val current = setOf("org.telegram.messenger", "ru.sberbankmobile")
        val merged = VpnVisibility.withExcluded(current, setOf("ru.sberbankmobile", "ru.mkb.mobile"))
        assertTrue(merged.containsAll(current))
        assertTrue("ru.mkb.mobile" in merged)
    }

    @Test
    fun noChangeReturnsTheSameInstance() {
        val current = setOf("ru.sberbankmobile")
        assertSame(current, VpnVisibility.withExcluded(current, setOf("ru.sberbankmobile")))
        assertSame(current, VpnVisibility.withExcluded(current, emptySet()))
    }

    @Test
    fun rootIsGuessedFromFilesOrManagers() {
        assertTrue(VpnVisibility.rootLikely(emptySet()) { it == "/system/bin/su" })
        assertTrue(VpnVisibility.rootLikely(setOf("com.topjohnwu.magisk")) { false })
        assertFalse(VpnVisibility.rootLikely(setOf("org.telegram.messenger")) { false })
    }

    @Test
    fun hiderIsDetectedByPackage() {
        assertTrue(VpnVisibility.hiderInstalled(setOf("io.github.okhsunrog.vpnhide")))
        assertFalse(VpnVisibility.hiderInstalled(setOf("org.telegram.messenger")))
    }
}
