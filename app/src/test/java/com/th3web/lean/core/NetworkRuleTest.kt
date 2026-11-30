package com.th3web.lean.core

import com.th3web.lean.data.Settings
import com.th3web.lean.data.net.PhysicalNetwork.Link
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkRuleTest {
    private fun rules(
        on: Boolean = true,
        wifi: String = "",
        mobile: String = "",
    ) = Settings(networkRules = on, wifiProfileId = wifi, mobileProfileId = mobile)

    @Test
    fun oneServerOnWifiAndAnotherOnMobileWhichIsTheWholePoint() {
        val settings = rules(wifi = "home", mobile = "road")
        assertEquals(
            NetworkRule.Action.Switch("home"),
            NetworkRule.decide(settings, Link.Wifi, running = "road"),
        )
        assertEquals(
            NetworkRule.Action.Switch("road"),
            NetworkRule.decide(settings, Link.Cellular, running = "home"),
        )
    }

    @Test
    fun aRuleThatNamesWhatIsAlreadyRunningDoesNothing() {
        val settings = rules(wifi = "home", mobile = "road")
        assertEquals(NetworkRule.Action.Stay, NetworkRule.decide(settings, Link.Wifi, running = "home"))
        assertEquals(NetworkRule.Action.Stay, NetworkRule.decide(settings, Link.Cellular, running = "road"))
    }

    @Test
    fun switchedOffTheRulesAreSilentEvenWhenFilledIn() {
        val settings = rules(on = false, wifi = "home", mobile = "road")
        assertNull(NetworkRule.target(settings, Link.Wifi))
        assertEquals(NetworkRule.Action.Stay, NetworkRule.decide(settings, Link.Wifi, running = "road"))
    }

    @Test
    fun aLinkWithNoRuleIsLeftAlone() {
        val settings = rules(wifi = "home")
        assertEquals(NetworkRule.Action.Stay, NetworkRule.decide(settings, Link.Cellular, running = "home"))
        assertNull(NetworkRule.target(settings, Link.Cellular))
    }

    @Test
    fun turnOffHereTakesTheTunnelDownAndOnlyWhenItIsUp() {
        val settings = rules(wifi = NetworkRule.OFF, mobile = "road")
        assertEquals(
            NetworkRule.Action.Disconnect,
            NetworkRule.decide(settings, Link.Wifi, running = "road"),
        )
        assertEquals(NetworkRule.Action.Stay, NetworkRule.decide(settings, Link.Wifi, running = null))
    }

    @Test
    fun aWiredLinkFollowsTheWifiRule() {
        val settings = rules(wifi = "home", mobile = "road")
        assertEquals("home", NetworkRule.target(settings, Link.Ethernet))
    }

    @Test
    fun anUnknownTransportHasNoRuleAtAll() {
        assertNull(NetworkRule.target(rules(wifi = "home", mobile = "road"), Link.Other))
    }

    @Test
    fun theConnectButtonFollowsTheRuleButAServerTapDoesNot() {
        val settings = rules(wifi = "home", mobile = "road")
        assertEquals(
            "road",
            NetworkRule.onConnect(settings, Link.Cellular, fallback = CoreManager.AUTO_PROFILE_ID),
        )
        assertEquals(
            CoreManager.AUTO_PROFILE_ID,
            NetworkRule.onConnect(rules(on = false, mobile = "road"), Link.Cellular, CoreManager.AUTO_PROFILE_ID),
        )
    }

    @Test
    fun turnOffHereDoesNotForbidConnectingByHand() {
        assertEquals(
            "picked",
            NetworkRule.onConnect(rules(wifi = NetworkRule.OFF), Link.Wifi, fallback = "picked"),
        )
    }

    @Test
    fun nothingIsRunningAndTheRuleNamesAServerSoItStarts() {
        assertEquals(
            NetworkRule.Action.Switch("road"),
            NetworkRule.decide(rules(mobile = "road"), Link.Cellular, running = null),
        )
    }
}
