package com.th3web.lean.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.data.model.Outbound

class UrlTestPingerSupportsTest {
    @Test
    fun everyProxyOutboundIsSupported() {
        assertTrue(UrlTestPinger.supports(Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "u")))
        assertTrue(
            UrlTestPinger.supports(
                Outbound.Shadowsocks(server = "s.example.com", serverPort = 8388, method = "aes-256-gcm", password = "x"),
            ),
        )
        assertTrue(UrlTestPinger.supports(Outbound.Trojan(server = "t.example.com", serverPort = 443, password = "x")))
    }

    @Test
    fun anXhttpNodeIsTestableThroughTheXrayProbeRatherThanTheCore() {
        val plain = Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "u")
        assertTrue(UrlTestPinger.supports(plain))
        assertTrue(
            UrlTestPinger.supports(
                plain.copy(transport = com.th3web.lean.data.model.TransportSettings(type = "xhttp", path = "/p")),
            ),
        )
        assertTrue(UrlTestPinger.supports(plain.copy(encryption = "mlkem768x25519plus.native.600s.abc")))
    }

    @Test
    fun helperProtocolsWithoutAProbeStayOutOfTheURLTest() {
        assertFalse(
            UrlTestPinger.supports(
                Outbound.Mieru(
                    server = "m.example.com", serverPort = 9000,
                    transport = "TCP", username = "u", password = "p",
                ),
            ),
        )
        assertFalse(
            UrlTestPinger.supports(
                Outbound.Naive(server = "n.example.com", serverPort = 443),
            ),
        )
    }

    @Test
    fun wireguardIsNotSupported() {
        val wg = Outbound.WireGuard(
            server = "wg.example.com", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
        )
        assertFalse(UrlTestPinger.supports(wg))
    }
}
