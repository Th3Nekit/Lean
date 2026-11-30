package com.th3web.lean.core

import com.th3web.lean.data.RoutingMode
import com.th3web.lean.data.Settings
import org.junit.Assert.*
import org.junit.Test

class SettingsTunPolicyTest {
    @Test fun globalModeCarriesPrivateTraffic() {
        assertFalse(Settings(bypassLan = true, routingMode = RoutingMode.GLOBAL).toTunRuntimePolicy().bypassPrivateNetworks)
        assertTrue(Settings(bypassLan = true, routingMode = RoutingMode.RULE).toTunRuntimePolicy().bypassPrivateNetworks)
        assertFalse(Settings(bypassLan = false).toTunRuntimePolicy().bypassPrivateNetworks)
    }
    @Test fun proxyAddressExceptionSurvivesLanBypass() {
        val p = Settings(bypassLan = true, proxyIpAddresses = listOf("10.20.30.40")).toTunRuntimePolicy()
        assertTrue(p.bypassPrivateNetworks)
        assertEquals(listOf("10.20.30.40"), p.proxyIpAddresses)
    }
}
