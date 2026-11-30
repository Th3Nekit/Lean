package com.th3web.lean.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PingerProbeRouteTest {
    @Test
    fun rawProtocolsNeedADirectRouteCoremeasuredOnesDoNot() {
        listOf("TCP", "icmp", "Tcp").forEach { assertTrue(it, Pinger.usesRawSocket(it)) }
        listOf(Pinger.URL_TEST_PROTOCOL, "urltest", "GET", "head").forEach {
            assertFalse(it, Pinger.usesRawSocket(it))
        }
    }

    @Test
    fun aProbeWithNoRouteIsToldApartFromAServerThatDidNotAnswer() {
        assertTrue(Pinger.NOT_MEASURED < 0)
        assertNotEquals(-1, Pinger.NOT_MEASURED)
    }
}
