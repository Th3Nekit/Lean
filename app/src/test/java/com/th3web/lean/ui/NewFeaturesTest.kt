package com.th3web.lean.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {

    @Test
    fun freshInstallStartsWithEverythingSeen() {
        assertEquals(NewFeature.entries.map { it.key }.toSet(), NewFeatures.initialSeen(fresh = true))
    }

    @Test
    fun updateStartsWithNothingSeen() {
        assertTrue(NewFeatures.initialSeen(fresh = false).isEmpty())
    }

    @Test
    fun keysAreUnique() {
        assertEquals(NewFeature.entries.size, NewFeature.entries.map { it.key }.toSet().size)
    }

    @Test
    fun nothingIsNewBeforeInit() {
        NewFeature.entries.forEach { assertTrue(!NewFeatures.isNew(it)) }
    }
}
