package com.th3web.lean.core.tun

import org.junit.Assert.*
import org.junit.Test

class ProxyAddressRoutesTest {
    @Test fun acceptsExactLiteralAddressesOnly() {
        assertEquals(listOf(IpPrefix("10.20.30.40", 32)), ProxyAddressRoutes.hostRoutes(
            listOf("10.20.30.40", " 10.20.30.40 ", "localhost", "proxy.example.com", "10.20.30.999", "10.20.30.40/24", "", "1", "::zz"),
        ))
    }
    @Test fun privateIpv6IsAnExactHostRoute() {
        val routes = ProxyAddressRoutes.hostRoutes(listOf("[fd00::1]", "fd00::1"))
        assertEquals(1, routes.size)
        assertEquals(128, routes.single().prefixLength)
    }
    @Test fun defaultTunnelRestoresOnlyRequiredPrivateHost() {
        val excludes = listOf(IpPrefix("10.0.0.0", 8), IpPrefix("172.16.0.0", 12), IpPrefix("192.168.0.0", 16))
        assertEquals(listOf(IpPrefix("10.20.30.40", 32)), TunRouteRepair.restore(
            listOf(IpPrefix("0.0.0.0", 0)), excludes, listOf("10.20.30.40"),
        ))
    }
}
