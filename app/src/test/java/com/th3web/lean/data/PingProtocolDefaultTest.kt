package com.th3web.lean.data

import org.junit.Assert.assertEquals
import org.junit.Test
import com.th3web.lean.data.net.Pinger

class PingProtocolDefaultTest {
    @Test
    fun theDefaultPingProtocolIsTheURLTestValuePingerDispatchesOn() {
        assertEquals(Pinger.URL_TEST_PROTOCOL, SettingsDefaults.PING_PROTOCOL)
    }

    @Test
    fun theDefaultSettingsObjectExposesThatSameProtocol() {
        assertEquals(SettingsDefaults.PING_PROTOCOL, Settings().pingProtocol)
    }
}
