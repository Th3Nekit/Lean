package com.th3web.lean.core.tun

import org.junit.Assert.assertEquals
import org.junit.Test

class TunRouteRepairTest {
    private val lanBypass = listOf(
        IpPrefix("10.0.0.0", 8),
        IpPrefix("172.16.0.0", 12),
        IpPrefix("192.168.0.0", 16),
    )
    private val everything = listOf(IpPrefix("0.0.0.0", 0))

    @Test
    fun aTunnelDnsInsideTheBypassedRangeIsPutBackAsAHostRoute() {
        assertEquals(
            listOf(IpPrefix("10.8.1.1", 32)),
            TunRouteRepair.restore(everything, lanBypass, listOf("10.8.1.1")),
        )
    }

    @Test
    fun aPublicResolverIsLeftAlone() {
        assertEquals(
            emptyList<IpPrefix>(),
            TunRouteRepair.restore(everything, lanBypass, listOf("1.1.1.1")),
        )
    }

    @Test
    fun anAddressTheTunnelNeverClaimedStaysOut() {
        assertEquals(
            emptyList<IpPrefix>(),
            TunRouteRepair.restore(
                routes = listOf(IpPrefix("10.8.1.0", 24)),
                excludes = lanBypass,
                needed = listOf("192.168.1.1"),
            ),
        )
    }

    @Test
    fun aRouteThatAlreadyOutranksTheExclusionNeedsNoRepair() {
        assertEquals(
            emptyList<IpPrefix>(),
            TunRouteRepair.restore(
                routes = listOf(IpPrefix("0.0.0.0", 0), IpPrefix("10.8.1.0", 24)),
                excludes = lanBypass,
                needed = listOf("10.8.1.1"),
            ),
        )
    }

    @Test
    fun aPaddedAddressComesBackInTheFormThePlatformWillAccept() {
        assertEquals(
            listOf(IpPrefix("10.8.1.1", 32)),
            TunRouteRepair.restore(everything, lanBypass, listOf("  10.8.1.1  ")),
        )
    }

    @Test
    fun ipv6IsHandledOnItsOwnFamilyAndNeverMixedWithV4() {
        assertEquals(
            listOf(IpPrefix("fd00:0:0:0:0:0:0:1", 128)),
            TunRouteRepair.restore(
                routes = listOf(IpPrefix("::", 0), IpPrefix("0.0.0.0", 0)),
                excludes = listOf(IpPrefix("fd00::", 8), IpPrefix("10.0.0.0", 8)),
                needed = listOf("fd00::1"),
            ),
        )
    }

    @Test
    fun aNonliteralAddressIsSkippedRatherThanResolved() {
        assertEquals(
            emptyList<IpPrefix>(),
            TunRouteRepair.restore(everything, lanBypass, listOf("dns.example.com", "")),
        )
    }

    @Test
    fun withNothingExcludedThereIsNothingToRepair() {
        assertEquals(
            emptyList<IpPrefix>(),
            TunRouteRepair.restore(everything, emptyList(), listOf("10.8.1.1")),
        )
    }
}
