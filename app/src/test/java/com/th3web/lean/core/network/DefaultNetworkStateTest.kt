package com.th3web.lean.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNetworkStateTest {
    @Test
    fun lateLossOfOldNetworkKeepsReplacementCurrent() {
        val state = DefaultNetworkState()

        assertTrue(state.available(handle = 10, interfaceName = "wlan0"))
        assertTrue(state.available(handle = 20, interfaceName = "rmnet0"))
        assertFalse(state.lost(handle = 10))

        assertEquals(DefaultNetworkKey(20, "rmnet0"), state.current)
    }

    @Test
    fun duplicateCallbacksDoNotReportAnotherHandover() {
        val state = DefaultNetworkState()

        assertTrue(state.available(handle = 10, interfaceName = "wlan0"))
        assertFalse(state.available(handle = 10, interfaceName = "wlan0"))
        assertFalse(state.available(handle = 10, interfaceName = "wlan0"))
    }

    @Test
    fun losingTheAddressOnTheSameInterfaceIsAHandover() {
        val state = DefaultNetworkState()

        assertTrue(
            state.available(20, "rmnet_data0", setOf("10.2.3.4", "fe80::1")),
        )
        assertTrue(
            "the address the sockets were bound to is gone — they are dead",
            state.available(20, "rmnet_data0", setOf("10.9.9.9", "fe80::1")),
        )
        assertEquals(
            DefaultNetworkKey(20, "rmnet_data0", setOf("10.9.9.9", "fe80::1")),
            state.current,
        )
    }

    @Test
    fun gainingAnAddressIsNotAHandover() {
        val state = DefaultNetworkState()

        assertTrue(state.available(20, "rmnet_data0", setOf("10.2.3.4")))
        assertFalse(state.available(20, "rmnet_data0", setOf("10.2.3.4", "2a00::5")))
        assertEquals(
            "the newest set is still what we compare against next time",
            DefaultNetworkKey(20, "rmnet_data0", setOf("10.2.3.4", "2a00::5")),
            state.current,
        )
    }

    @Test
    fun anEmptyAddressListIsNotReadAsALoss() {
        val state = DefaultNetworkState()

        assertTrue(state.available(20, "rmnet_data0", setOf("10.2.3.4")))
        assertFalse(state.available(20, "rmnet_data0", emptySet()))
        assertEquals(
            "and it must not erase what we knew",
            DefaultNetworkKey(20, "rmnet_data0", setOf("10.2.3.4")),
            state.current,
        )
    }

    @Test
    fun newHandleOnSameInterfaceIsARealHandover() {
        val state = DefaultNetworkState()

        assertTrue(state.available(handle = 10, interfaceName = "wlan0"))
        assertTrue(state.available(handle = 11, interfaceName = "wlan0"))

        assertEquals(DefaultNetworkKey(11, "wlan0"), state.current)
    }

    @Test
    fun lossOfCurrentNetworkClearsStateOnce() {
        val state = DefaultNetworkState()
        state.available(handle = 10, interfaceName = "wlan0")

        assertTrue(state.lost(handle = 10))
        assertNull(state.current)
        assertFalse(state.lost(handle = 10))
    }

    @Test
    fun clearResetsCurrentState() {
        val state = DefaultNetworkState()
        state.available(handle = 10, interfaceName = "wlan0")

        state.clear()

        assertNull(state.current)
    }

    @Test
    fun registrationFollowsSupportedAPIBoundaries() {
        assertEquals(DefaultNetworkRegistration.DEFAULT, defaultNetworkRegistration(24))
        assertEquals(DefaultNetworkRegistration.DEFAULT_WITH_HANDLER, defaultNetworkRegistration(26))
        assertEquals(DefaultNetworkRegistration.DEFAULT_WITH_HANDLER, defaultNetworkRegistration(27))
        assertEquals(DefaultNetworkRegistration.REQUEST, defaultNetworkRegistration(28))
        assertEquals(DefaultNetworkRegistration.REQUEST, defaultNetworkRegistration(30))
        assertEquals(DefaultNetworkRegistration.BEST_MATCHING, defaultNetworkRegistration(31))
    }

    @Test
    fun firstNetworkIsInitialAndReplacementIsHandover() {
        val state = DefaultNetworkState()

        assertEquals(
            DefaultNetworkTransition.Initial(DefaultNetworkKey(10, "wlan0")),
            state.update(handle = 10, interfaceName = "wlan0"),
        )
        assertEquals(
            DefaultNetworkTransition.Duplicate,
            state.update(handle = 10, interfaceName = "wlan0"),
        )
        assertEquals(
            DefaultNetworkTransition.Handover(
                previous = DefaultNetworkKey(10, "wlan0"),
                current = DefaultNetworkKey(20, "rmnet0"),
            ),
            state.update(handle = 20, interfaceName = "rmnet0"),
        )
    }

    @Test
    fun networkLostThenReplacedIsAHandoverNotAFirstConnection() {
        val state = DefaultNetworkState()
        state.update(handle = 10, interfaceName = "wlan0")

        assertTrue(state.lost(handle = 10))

        assertEquals(
            DefaultNetworkTransition.Handover(
                previous = DefaultNetworkKey(10, "wlan0"),
                current = DefaultNetworkKey(20, "rmnet0"),
            ),
            state.update(handle = 20, interfaceName = "rmnet0"),
        )
    }

    @Test
    fun sameNetworkReturningAfterALossIsStillAHandover() {
        val state = DefaultNetworkState()
        state.update(handle = 10, interfaceName = "wlan0")
        state.lost(handle = 10)

        assertEquals(
            DefaultNetworkTransition.Handover(
                previous = DefaultNetworkKey(10, "wlan0"),
                current = DefaultNetworkKey(10, "wlan0"),
            ),
            state.update(handle = 10, interfaceName = "wlan0"),
        )
    }

    @Test
    fun clearForgetsTheLostNetworkToo() {
        val state = DefaultNetworkState()
        state.update(handle = 10, interfaceName = "wlan0")
        state.lost(handle = 10)

        state.clear()

        assertEquals(
            DefaultNetworkTransition.Initial(DefaultNetworkKey(20, "rmnet0")),
            state.update(handle = 20, interfaceName = "rmnet0"),
        )
    }

    @Test
    fun callbacksFromAClosedRegistrationCannotEnterANewSession() {
        val gate = DefaultNetworkCallbackGate()
        val first = gate.open()

        gate.close(first)
        val second = gate.open()

        assertFalse(gate.accepts(first))
        assertTrue(gate.accepts(second))
    }

    @Test
    fun closingStaleRegistrationDoesNotCloseCurrentSession() {
        val gate = DefaultNetworkCallbackGate()
        val first = gate.open()
        val second = gate.open()

        gate.close(first)

        assertTrue(gate.accepts(second))
    }
}
