package com.th3web.lean.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.data.AppearanceNorm
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.data.model.AmneziaParams
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerTagsTest {
    private fun vless(tls: TlsSettings? = null, transport: TransportSettings? = null) =
        Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "u", tls = tls, transport = transport)

    private val everyOutbound: List<Outbound> = listOf(
        vless(),
        vless(tls = TlsSettings(enabled = true)),
        vless(tls = TlsSettings(enabled = true, reality = RealitySettings(publicKey = "k", shortId = "s"))),
        vless(transport = TransportSettings(type = "ws")),
        Outbound.Vmess(server = "m.example.com", serverPort = 443, uuid = "u", security = "auto", alterId = 0),
        Outbound.Trojan(server = "t.example.com", serverPort = 443, password = "p"),
        Outbound.Shadowsocks(server = "s.example.com", serverPort = 8388, method = "aes-256-gcm", password = "p"),
        Outbound.Hysteria2(server = "h.example.com", serverPort = 443, password = "p"),
        Outbound.Tuic(server = "tu.example.com", serverPort = 443, uuid = "u", password = "p"),
        Outbound.WireGuard(
            server = "w.example.com", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
        ),
    )

    @Test
    fun everyOutboundStatesAllThreeKindsExactlyOnce() {
        for (o in everyOutbound) {
            val kinds = tagsFor(o).map { it.kind }
            assertEquals(
                "${o.protocol} must state protocol, security and transport in order",
                listOf(TagKind.Protocol, TagKind.Security, TagKind.Transport),
                kinds,
            )
        }
    }

    @Test
    fun noTagCarriesADecorativeEmojiMarker() {
        for (o in everyOutbound) {
            for (tag in tagsFor(o)) {
                assertTrue(
                    "tag «${tag.label}» still carries an emoji marker",
                    tag.label.none { it.code > 0x2000 && it != '·' },
                )
            }
        }
    }

    @Test
    fun aRealityNodeOverWebsocketStatesBOTHFacts() {
        val tags = tagsFor(
            vless(
                tls = TlsSettings(enabled = true, reality = RealitySettings(publicKey = "k", shortId = "s")),
                transport = TransportSettings(type = "ws"),
            ),
        )
        assertEquals("REALITY", tags.first { it.kind == TagKind.Security }.label)
        assertEquals("WS", tags.first { it.kind == TagKind.Transport }.label)
    }

    @Test
    fun aPlainNodeNamesItsTransportInsteadOfLeavingItBlank() {
        assertEquals("TCP", tagsFor(vless()).first { it.kind == TagKind.Transport }.label)
        assertEquals("NONE", tagsFor(vless()).first { it.kind == TagKind.Security }.label)
    }

    @Test
    fun amneziaObfuscationIsSurfacedOnTheTransportAxis() {
        val awg = Outbound.WireGuard(
            server = "w.example.com", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
            awg = AmneziaParams(jc = 4),
        )
        assertEquals("UDP · AWG", tagsFor(awg).first { it.kind == TagKind.Transport }.label)
    }

    @Test
    fun flagsSelectExactlyTheKindsTheyName() {
        assertEquals(setOf(TagKind.Protocol), keptTagKinds("p"))
        assertEquals(setOf(TagKind.Security, TagKind.Transport), keptTagKinds("st"))
        assertEquals(
            setOf(TagKind.Protocol, TagKind.Security, TagKind.Transport),
            keptTagKinds(SettingsDefaults.SERVER_TAG_KINDS),
        )
    }

    @Test
    fun normalisationOrdersTheFlagsAndDropsJunk() {
        assertEquals("pst", AppearanceNorm.serverTagKinds("tsp"))
        assertEquals("pt", AppearanceNorm.serverTagKinds("TPx"))
    }

    @Test
    fun aValueThatWouldKeepNothingFallsBackToTheDefault() {
        assertEquals(SettingsDefaults.SERVER_TAG_KINDS, AppearanceNorm.serverTagKinds(""))
        assertEquals(SettingsDefaults.SERVER_TAG_KINDS, AppearanceNorm.serverTagKinds("xyz"))
        assertEquals(SettingsDefaults.SERVER_TAG_KINDS, AppearanceNorm.serverTagKinds(null))
    }
}
