package com.th3web.lean.data.net

import com.th3web.lean.data.net.PhysicalNetwork.Link
import com.th3web.lean.data.net.PhysicalNetwork.rank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicalNetworkRankTest {
    @Test
    fun wifiWinsOverACellularRadioThatIsAlsoUp() {
        assertTrue(
            "Wi-Fi ${rank(Link.Wifi, validated = true)} против " +
                "мобильной ${rank(Link.Cellular, validated = true)}",
            rank(Link.Wifi, validated = true) > rank(Link.Cellular, validated = true),
        )
    }

    @Test
    fun aWiredLinkWinsOverWifi() {
        assertTrue(rank(Link.Ethernet, validated = true) > rank(Link.Wifi, validated = true))
    }

    @Test
    fun aValidatedRadioBeatsAWifiThatCannotReachAnything() {
        assertTrue(
            rank(Link.Cellular, validated = true) > rank(Link.Wifi, validated = false),
        )
    }

    @Test
    fun anUnknownTransportIsALastResortNotAFirstGuess() {
        assertTrue(rank(Link.Other, validated = true) < rank(Link.Cellular, validated = true))
        assertTrue(rank(Link.Other, validated = true) > rank(Link.Ethernet, validated = false))
    }

    @Test
    fun noTwoKindsOfLinkScoreTheSame() {
        val scores = Link.entries.flatMap { link ->
            listOf(rank(link, validated = true), rank(link, validated = false))
        }
        assertEquals(scores.size, scores.distinct().size)
    }
}
