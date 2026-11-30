package com.th3web.lean.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeanVpnServiceStartPolicyTest {
    @Test
    fun onlyExplicitStartActionCanStartVpn() {
        assertTrue(isExplicitVpnStartAction(LeanVpnService.ACTION_START))
        assertFalse(isExplicitVpnStartAction(null))
        assertFalse(isExplicitVpnStartAction(LeanVpnService.ACTION_STOP))
        assertFalse(isExplicitVpnStartAction(LeanVpnService.ACTION_PAUSE))
        assertFalse(isExplicitVpnStartAction("unexpected"))
    }

    @Test
    fun aStartCarryingNoneOfOurActionsIsTheSystemsAndMustConnect() {
        assertTrue(isSystemVpnStart(null))
        assertTrue(isSystemVpnStart("android.net.VpnService"))
        assertTrue(isSystemVpnStart("unexpected"))
    }

    @Test
    fun theAppsOwnActionsAreNeverMistakenForTheSystems() {
        assertFalse(isSystemVpnStart(LeanVpnService.ACTION_START))
        assertFalse(isSystemVpnStart(LeanVpnService.ACTION_STOP))
        assertFalse(isSystemVpnStart(LeanVpnService.ACTION_PAUSE))
    }
}
