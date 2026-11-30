package com.th3web.lean.core.tun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunSpecParserTest {
    @Test
    fun jsonNullsAreTreatedAsAbsentNotAsTheStringNull() {
        val spec = TunSpecParser.parse(
            """
            {
              "MTU": 1500,
              "Inet4Address": ["172.19.0.1/30"],
              "Inet6Address": null,
              "AutoRoute": true,
              "Inet4RouteAddress": null,
              "Inet6RouteAddress": [null],
              "Inet4RouteExcludeAddress": null,
              "Inet6RouteExcludeAddress": null,
              "StrictRoute": false
            }
            """.trimIndent(),
            """{"http_proxy":{"enabled":true,"server":null,"host":"127.0.0.1","server_port":7890}}""",
        )

        assertTrue(spec.ipv6Addresses.isEmpty())
        assertTrue(spec.ipv6Routes.isEmpty())
        assertTrue(spec.ipv4RouteExcludes.isEmpty())
        assertEquals(listOf(IpPrefix("0.0.0.0", 0)), spec.ipv4Routes)
        assertEquals("172.19.0.1", spec.ipv4Addresses.single().address)
        assertEquals("127.0.0.1", spec.httpProxy?.host)
    }

    @Test
    fun parsesCanonicalGoJSONAndDerivesIpv4PeerAndDns() {
        val spec = TunSpecParser.parse(
            """
            {
              "MTU": 9000,
              "Inet4Address": ["172.19.0.1/30"],
              "Inet6Address": ["fdfe:dcba:9876::1/126"],
              "AutoRoute": true,
              "Inet4RouteAddress": [],
              "Inet6RouteAddress": [],
              "Inet4RouteExcludeAddress": ["10.0.0.0/8"],
              "Inet6RouteExcludeAddress": ["fd00::/8"],
              "StrictRoute": true
            }
            """.trimIndent(),
            """{"http_proxy":{"enabled":true,"server":"127.0.0.1","server_port":7890,"bypass_domain":["localhost"]}}""",
        )

        assertEquals(9000, spec.mtu)
        assertEquals("172.19.0.1", spec.ipv4Addresses.single().address)
        assertEquals(30, spec.ipv4Addresses.single().prefixLength)
        assertEquals("172.19.0.2", spec.ipv4Peer)
        assertEquals("172.19.0.2", spec.ipv4Dns)
        assertEquals(listOf(IpPrefix("0.0.0.0", 0)), spec.ipv4Routes)
        assertEquals(listOf(IpPrefix("::", 0)), spec.ipv6Routes)
        assertEquals("127.0.0.1", spec.httpProxy?.host)
        assertEquals(7890, spec.httpProxy?.port)
        assertEquals(listOf("localhost"), spec.httpProxy?.bypassDomains)
        assertTrue(spec.strictRoute)
    }

    @Test
    fun lowercaseProxyWrapperIsOptionalAndDisabledProxyIsIgnored() {
        val canonical = """{"MTU":1500,"Inet4Address":["172.19.0.1/30"],"AutoRoute":false}"""

        assertNull(TunSpecParser.parse(canonical, null).httpProxy)
        assertNull(
            TunSpecParser.parse(
                canonical,
                """{"http_proxy":{"enabled":false,"server":"127.0.0.1","server_port":8080}}""",
            ).httpProxy,
        )
    }

    @Test
    fun explicitRoutesArePreservedWhenAutoRouteIsDisabled() {
        val spec = TunSpecParser.parse(
            """
            {
              "MTU": 1280,
              "Inet4Address": ["10.0.0.1/24"],
              "AutoRoute": false,
              "Inet4RouteAddress": ["1.1.1.0/24"],
              "StrictRoute": false
            }
            """.trimIndent(),
        )

        assertEquals(listOf(IpPrefix("1.1.1.0", 24)), spec.ipv4Routes)
        assertTrue(spec.ipv6Routes.isEmpty())
        assertFalse(spec.strictRoute)
    }

    @Test
    fun rejectsInvalidCidrAndIpv4Slash32() {
        assertFails("CIDR") {
            TunSpecParser.parse("""{"MTU":1500,"Inet4Address":["not-a-cidr"],"AutoRoute":true}""")
        }
        assertFails("/32") {
            TunSpecParser.parse("""{"MTU":1500,"Inet4Address":["172.19.0.1/32"],"AutoRoute":true}""")
        }
    }

    private fun assertFails(fragment: String, block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull()
        checkNotNull(error)
        assertTrue(error.message.orEmpty().contains(fragment, ignoreCase = true))
    }
}
