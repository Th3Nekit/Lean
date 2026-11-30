package com.th3web.lean.core

import com.th3web.lean.data.Serialization
import com.th3web.lean.data.Settings
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelPresetTest {
    private val opposite = Settings(
        pingProtocol = "ICMP",
        pingTimeoutMs = 8_000,
        autoFailover = false,
        autoRecover = false,
        resetConnectionsOnNetworkChange = false,
        wakeLock = false,
        dozePause = true,
    )

    private fun fieldsChangedBy(before: Settings, after: Settings): Set<String> {
        val a = Serialization.json.encodeToJsonElement(before).jsonObject
        val b = Serialization.json.encodeToJsonElement(after).jsonObject
        return (a.keys + b.keys).filter { a[it] != b[it] }.toSet()
    }

    @Test
    fun thePresetWritesExactlyTheFieldsItDeclaresByTheirRealJsonNames() {
        assertEquals(TravelPreset.FIELDS, fieldsChangedBy(opposite, TravelPreset.apply(opposite)))
    }

    @Test
    fun itSetsWhatItPromises() {
        val road = TravelPreset.apply(opposite)
        assertEquals(TravelPreset.PING_PROTOCOL, road.pingProtocol)
        assertEquals(TravelPreset.PING_TIMEOUT_MS, road.pingTimeoutMs)
        assertTrue(road.autoFailover)
        assertTrue(road.autoRecover)
        assertTrue(road.resetConnectionsOnNetworkChange)
        assertTrue(road.wakeLock)
        assertFalse(road.dozePause)
    }

    @Test
    fun nothingOutsideThoseSevenIsTouched() {
        val mine = Settings(accentColor = 0xFF123456L, remoteDns = "https://mine.example/dns-query")
        val road = TravelPreset.apply(mine)
        assertEquals(mine.accentColor, road.accentColor)
        assertEquals(mine.remoteDns, road.remoteDns)
        assertEquals(mine.selectedProfileId, road.selectedProfileId)
    }

    @Test
    fun applyingItTwiceChangesNothingTheSecondTime() {
        val once = TravelPreset.apply(opposite)
        assertEquals(once, TravelPreset.apply(once))
        assertTrue(TravelPreset.holds(once))
        assertFalse(TravelPreset.holds(opposite))
    }

    @Test
    fun itDoesNotDecideWhetherItIsAppliedTheCallerRecordsThat() {
        assertFalse(TravelPreset.apply(opposite).travelMode)
        assertEquals(opposite.travelMode, TravelPreset.apply(opposite).travelMode)
    }
}
