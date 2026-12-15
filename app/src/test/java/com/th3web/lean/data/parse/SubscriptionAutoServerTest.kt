package com.th3web.lean.data.parse

import com.th3web.lean.core.OutboundGroupState
import com.th3web.lean.core.OutboundNode
import com.th3web.lean.core.SingBoxConfig
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.Settings
import com.th3web.lean.data.SubscriptionDiffEngine
import com.th3web.lean.data.model.AutoNode
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.ui.formatAutoGroup
import com.th3web.lean.ui.formatSelectedAutoLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionAutoServerTest {
    @Test
    fun xrayBalancerCreatesAutoServer() {
        val json = """
            [
              {
                "remarks": "⚡ Автовыбор",
                "inbounds": [{"tag":"socks-in","protocol":"socks","port":10808}],
                "outbounds": [
                  {
                    "tag": "proxy-de",
                    "protocol": "vless",
                    "settings": {"vnext":[{"address":"de.example.com","port":443,"users":[{"id":"b831381d-6324-4d53-ad4f-8cda48b30811","encryption":"none"}]}]},
                    "streamSettings": {"network":"tcp","security":"tls","tlsSettings":{"serverName":"de.example.com"}}
                  },
                  {
                    "tag": "proxy-nl",
                    "protocol": "vless",
                    "settings": {"vnext":[{"address":"nl.example.com","port":443,"users":[{"id":"b831381d-6324-4d53-ad4f-8cda48b30811","encryption":"none"}]}]},
                    "streamSettings": {"network":"xhttp","security":"tls","tlsSettings":{"serverName":"nl.example.com"},"xhttpSettings":{"path":"/x"}}
                  },
                  {
                    "tag": "unused-node",
                    "protocol": "trojan",
                    "settings": {"servers":[{"address":"unused.example.com","port":443,"password":"pw"}]},
                    "streamSettings": {"network":"tcp","security":"tls"}
                  },
                  {"tag":"direct","protocol":"freedom"},
                  {"tag":"block","protocol":"blackhole"}
                ],
                "routing": {
                  "balancers": [
                    {"tag":"auto-bal","selector":["proxy-"],"strategy":{"type":"leastPing"}}
                  ],
                  "rules": [
                    {"type":"field","network":"tcp,udp","balancerTag":"auto-bal"}
                  ]
                },
                "burstObservatory": {
                  "subjectSelector": ["proxy-"],
                  "pingConfig": {
                    "destination": "https://www.gstatic.com/generate_204",
                    "interval": "30s"
                  }
                }
              },
              {
                "remarks": "🇩🇪 Германия",
                "inbounds": [],
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": {"vnext":[{"address":"de.example.com","port":443,"users":[{"id":"b831381d-6324-4d53-ad4f-8cda48b30811","encryption":"none"}]}]},
                    "streamSettings": {"network":"tcp","security":"tls","tlsSettings":{"serverName":"de.example.com"}}
                  }
                ]
              },
              {
                "remarks": "🇳🇱 Нидерланды XHTTP",
                "inbounds": [],
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": {"vnext":[{"address":"nl.example.com","port":443,"users":[{"id":"b831381d-6324-4d53-ad4f-8cda48b30811","encryption":"none"}]}]},
                    "streamSettings": {"network":"xhttp","security":"tls","tlsSettings":{"serverName":"nl.example.com"},"xhttpSettings":{"path":"/x"}}
                  }
                ]
              }
            ]
        """.trimIndent()

        val profiles = Subscriptions.parseBody(json)
        assertEquals(3, profiles.size)
        assertEquals("⚡ Автовыбор", profiles[0].name)
        val auto = profiles[0].outbound as Outbound.Auto
        assertEquals("leastPing", auto.strategy)
        assertEquals("https://www.gstatic.com/generate_204", auto.probeUrl)
        assertEquals("30s", auto.probeInterval)
        assertEquals(listOf("🇩🇪 Германия", "🇳🇱 Нидерланды XHTTP"), auto.nodes.map { it.name })
        assertEquals("🇩🇪 Германия", profiles[1].name)
        assertEquals("🇳🇱 Нидерланды XHTTP", profiles[2].name)
        assertFalse(AutoPick.isAutoCompatible(profiles[0]))
        assertTrue(AutoPick.isAutoCompatible(profiles[1]))
    }

    @Test
    fun bareMultiOutboundXrayStaysSeparate() {
        val json = """
            {
              "outbounds": [
                {"tag":"A","protocol":"shadowsocks","settings":{"servers":[{"address":"a.example.com","port":8388,"method":"aes-256-gcm","password":"p1"}]}},
                {"tag":"B","protocol":"shadowsocks","settings":{"servers":[{"address":"b.example.com","port":8388,"method":"aes-256-gcm","password":"p2"}]}}
              ]
            }
        """.trimIndent()
        val profiles = XrayConfig.parse(json)
        assertEquals(2, profiles.size)
        assertTrue(profiles.all { it.outbound is Outbound.Shadowsocks })
    }

    @Test
    fun singBoxUrltestParsesAsAutoServer() {
        val json = """
            {
              "outbounds": [
                {"type":"urltest","tag":"⚡ Авто · ЕС","outbounds":["de","fi"],"url":"https://www.gstatic.com/generate_204","interval":"2m"},
                {"type":"vless","tag":"de","server":"de.example.com","server_port":443,"uuid":"b831381d-6324-4d53-ad4f-8cda48b30811","tls":{"enabled":true,"server_name":"de.example.com"}},
                {"type":"trojan","tag":"fi","server":"fi.example.com","server_port":443,"password":"pw","tls":{"enabled":true,"server_name":"fi.example.com"}},
                {"type":"direct","tag":"direct"}
              ]
            }
        """.trimIndent()
        val profiles = Subscriptions.parseBody(json)
        assertEquals(3, profiles.size)
        assertEquals("⚡ Авто · ЕС", profiles[0].name)
        val auto = profiles[0].outbound as Outbound.Auto
        assertEquals(2, auto.nodes.size)
        assertEquals("2m", auto.probeInterval)
        assertEquals(listOf("de", "fi"), auto.nodes.map { it.name })
    }

    @Test
    fun clashUrlTestAndFallbackParseAsAuto() {
        val yaml = """
            proxies:
              - { name: "DE", type: trojan, server: de.example.com, port: 443, password: pw1 }
              - { name: "NL", type: trojan, server: nl.example.com, port: 443, password: pw2 }
            proxy-groups:
              - name: "Auto Fastest"
                type: url-test
                url: https://www.gstatic.com/generate_204
                interval: 180
                proxies:
                  - DE
                  - NL
              - name: "Fallback"
                type: fallback
                proxies: [DE, NL, DIRECT]
        """.trimIndent()
        val profiles = Subscriptions.parseBody(yaml)
        assertEquals(4, profiles.size)
        val autoFast = profiles[0].outbound as Outbound.Auto
        assertEquals("Auto Fastest", profiles[0].name)
        assertEquals("leastPing", autoFast.strategy)
        assertEquals("180s", autoFast.probeInterval)
        assertEquals(listOf("DE", "NL"), autoFast.nodes.map { it.name })
        val fallback = profiles[1].outbound as Outbound.Auto
        assertEquals("Fallback", profiles[1].name)
        assertEquals("fallback", fallback.strategy)
        assertEquals(2, fallback.nodes.size)
    }

    @Test
    fun autoExpansionBuildsUrltestConfig() {
        val a = Outbound.Shadowsocks("a.example.com", 8388, "aes-256-gcm", "p1")
        val b = Outbound.Shadowsocks("b.example.com", 8388, "aes-256-gcm", "p2")
        val soloA = Profile(id = "solo-a", name = "A", outbound = a, latencyMs = 120)
        val soloB = Profile(id = "solo-b", name = "B", outbound = b, latencyMs = 35)
        val autoProfile = Profile(
            id = "sub-auto",
            name = "⚡ Авто",
            outbound = Outbound.Auto(
                nodes = listOf(AutoNode("raw-a", a), AutoNode("raw-b", b)),
                probeUrl = "https://www.gstatic.com/generate_204",
                probeInterval = "15s",
            ),
        )
        val expanded = AutoPick.expandAutoProfile(autoProfile, mapOf(a to soloA, b to soloB))
        assertEquals(listOf("A", "B"), expanded.map { it.name })
        val json = SingBoxConfig.buildJson(
            expanded,
            Settings(),
            autoUrl = (autoProfile.outbound as Outbound.Auto).probeUrl,
            autoInterval = (autoProfile.outbound as Outbound.Auto).probeInterval,
        )
        assertTrue(json.contains("\"type\": \"urltest\""))
        assertTrue(json.contains("\"interval\": \"1m\""))
        assertEquals("3m", SingBoxConfig.normalizeUrlTestInterval(""))
        assertEquals("1m", SingBoxConfig.normalizeUrlTestInterval("10s"))
        assertEquals("30m", SingBoxConfig.normalizeUrlTestInterval("2h"))
        assertEquals("5m", SingBoxConfig.normalizeUrlTestInterval("300s"))
    }

    @Test
    fun diffAndLiveStatusHandleAutoProfiles() {
        val a = Outbound.Shadowsocks("a.example.com", 8388, "aes-256-gcm", "p1")
        val b = Outbound.Shadowsocks("b.example.com", 8388, "aes-256-gcm", "p2")
        val c = Outbound.Shadowsocks("c.example.com", 8388, "aes-256-gcm", "p3")
        val oldP = Profile(id = "g1", name = "Auto", outbound = Outbound.Auto(listOf(AutoNode("A", a), AutoNode("B", b))))
        val newP = oldP.copy(outbound = Outbound.Auto(listOf(AutoNode("A", a), AutoNode("B", b), AutoNode("C", c)), strategy = "fallback"))
        val diff = SubscriptionDiffEngine.compute("sub", "Sub", listOf(oldP), listOf(newP))
        assertEquals(1, diff.updated.size)
        assertEquals(listOf("состав узлов", "стратегия"), diff.updated[0].changes)

        val groups = listOf(
            OutboundGroupState(
                tag = "auto",
                selected = "node-g1::1",
                items = listOf(
                    OutboundNode("node-g1::0", "Shadowsocks", null, name = "🇩🇪 DE"),
                    OutboundNode("node-g1::1", "Shadowsocks", 42, name = "🇳🇱 NL"),
                ),
                confirmed = true,
            ),
        )
        assertEquals("🇳🇱 NL · 42 мс", formatAutoGroup(groups, listOf(oldP)))
        assertEquals(
            "🇳🇱 NL · 42 мс",
            formatSelectedAutoLabel(VpnState.Connected("g1"), oldP, groups, listOf(oldP)),
        )
        val unconfirmedGroups = listOf(groups.single().copy(confirmed = false))
        assertEquals(
            "≈ 🇳🇱 NL · 42 мс",
            formatSelectedAutoLabel(VpnState.Connected("g1"), oldP, unconfirmedGroups, listOf(oldP)),
        )
    }

    @Test
    fun xrayFlattensNestedXhttpExtra() {
        val raw = """
            {
              "remarks": "CDN Node",
              "outbounds": [
                {
                  "tag": "proxy",
                  "protocol": "vless",
                  "settings": {
                    "vnext": [
                      {
                        "address": "cdn.example.com",
                        "port": 443,
                        "users": [ { "id": "b831381d-6324-4d53-ad4f-8cda48b30811", "encryption": "none" } ]
                      }
                    ]
                  },
                  "streamSettings": {
                    "network": "xhttp",
                    "security": "tls",
                    "tlsSettings": { "serverName": "cdn.example.com" },
                    "xhttpSettings": {
                      "path": "/p",
                      "host": "cdn.example.com",
                      "extra": {
                        "mode": "packet-up",
                        "uplinkHTTPMethod": "GET",
                        "xmux": { "maxConnections": "1", "hKeepAlivePeriod": 15 }
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = Subscriptions.parseBody(raw)
        assertEquals(1, parsed.size)
        val vless = parsed.single().outbound as Outbound.Vless
        assertEquals("packet-up", vless.transport?.mode)
        assertTrue(vless.transport!!.extra.contains("\"uplinkHTTPMethod\":\"GET\""))
        assertTrue(vless.transport!!.extra.contains("\"maxConnections\":\"1\""))
        assertFalse(vless.transport!!.extra.contains("\"extra\""))
    }
}
