package com.th3web.lean.core

import com.th3web.lean.data.net.Pinger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LoadPingPolicyTest {
    @Test
    fun aSweepNobodyAskedForFallsBackToURLTest() {
        assertEquals(
            Pinger.URL_TEST_PROTOCOL,
            ServerPing.effectiveProtocol(Pinger.LOAD_PROTOCOL, manual = false),
        )
    }

    @Test
    fun aPingTheUserPressedRunsTheRealThing() {
        assertEquals(
            Pinger.LOAD_PROTOCOL,
            ServerPing.effectiveProtocol(Pinger.LOAD_PROTOCOL, manual = true),
        )
    }

    @Test
    fun theStoredValueIsMatchedRegardlessOfCase() {
        assertEquals(
            Pinger.URL_TEST_PROTOCOL,
            ServerPing.effectiveProtocol("load", manual = false),
        )
    }

    @Test
    fun everyOtherPingTypeIsLeftExactlyAsChosen() {
        listOf("ICMP", "TCP", "GET", "HEAD", Pinger.URL_TEST_PROTOCOL).forEach { protocol ->
            assertEquals(protocol, ServerPing.effectiveProtocol(protocol, manual = false))
            assertEquals(protocol, ServerPing.effectiveProtocol(protocol, manual = true))
        }
    }

    @Test
    fun theLoadProbeNeedsNoDirectRouteOfItsOwn() {
        assertFalse(Pinger.usesRawSocket(Pinger.LOAD_PROTOCOL))
        assertFalse(Pinger.usesRawSocket("load"))
    }
}
