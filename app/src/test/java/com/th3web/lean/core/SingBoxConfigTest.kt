package com.th3web.lean.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertThrows
import com.th3web.lean.data.RoutingMode
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.AmneziaParams
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings
import java.io.File

class SingBoxConfigTest {
    @Test
    fun privateProxyAddressOverridesLanBypass() {
        val p = profile("VLESS", Outbound.Vless(server = "proxy.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"))
        val config = kotlinx.serialization.json.Json.parseToJsonElement(
            SingBoxConfig.buildJson(p, Settings(bypassLan = true, proxyIpAddresses = listOf("10.20.30.40"))),
        ) as kotlinx.serialization.json.JsonObject
        val route = config["route"] as kotlinx.serialization.json.JsonObject
        val rules = route["rules"] as kotlinx.serialization.json.JsonArray
        val forced = rules.indexOfFirst { it.toString().contains("10.20.30.40/32") }
        val private = rules.indexOfFirst { it.toString().contains("ip_is_private") }
        assertTrue("private destination must reach proxy before LAN bypass", forced >= 0 && forced < private)
        assertTrue(rules[forced].toString().contains("proxy"))
    }

    private val outDir = File("build/generated-configs").apply { mkdirs() }
    private val smokeDir = File("build/generated-configs/smoke").apply { mkdirs() }
    private fun emit(name: String, profile: Profile, settings: Settings) {
        val json = SingBoxConfig.buildJson(profile, settings)
        File(outDir, "$name.json").writeText(json)
        File(smokeDir, "$name.json").writeText(SingBoxConfig.buildJson(profile, settings, smoke = true))
        assertTrue("$name: missing tun inbound", json.contains("\"type\": \"tun\""))
        assertTrue("$name: missing proxy outbound", json.contains("\"tag\": \"proxy\""))
        assertTrue("$name: missing final", json.contains("\"final\": \"proxy\""))
    }

    private fun profile(name: String, o: Outbound) = Profile(name = name, outbound = o)

    private fun emitPlugin(name: String, profile: Profile) {
        val ports = mapOf(profile.id to SingBoxConfig.PluginPorts(socksPort = 18080, mappingPort = 18081))
        val json = SingBoxConfig.buildJson(listOf(profile), Settings(), smoke = true, plugins = ports)
        File(outDir, "plugin-$name.json").writeText(json)
        File(smokeDir, "plugin-$name.json").writeText(json)

        assertTrue("$name: proxy must be a socks outbound to the helper", json.contains("\"type\": \"socks\""))
        assertTrue("$name: helper socks port missing", json.contains("\"server_port\": 18080"))
        assertTrue("$name: mapping inbound missing", json.contains("\"listen_port\": 18081"))
        assertTrue("$name: mapping must rewrite to the real server", json.contains("\"override_address\""))
        assertTrue("$name: mapping inbound must be routed direct", json.contains("\"plugin-map-${profile.id}\""))
    }

    @Test
    fun pluginNaive() = emitPlugin(
        "naive",
        profile(
            "naive",
            Outbound.Naive(
                server = "naive.example.com",
                serverPort = 443,
                username = "user",
                password = "pass",
                sni = "www.example.com",
            ),
        ),
    )

    @Test
    fun pluginMieru() = emitPlugin(
        "mieru",
        profile(
            "mieru",
            Outbound.Mieru(
                server = "mieru.example.com",
                serverPort = 9000,
                transport = "TCP",
                username = "user",
                password = "pass",
            ),
        ),
    )

    private fun emitSocksPlugin(name: String, profile: Profile) {
        val ports = mapOf(profile.id to SingBoxConfig.PluginPorts(socksPort = 18080, mappingPort = 18081))
        val json = SingBoxConfig.buildJson(listOf(profile), Settings(), smoke = true, plugins = ports)
        File(outDir, "plugin-$name.json").writeText(json)
        File(smokeDir, "plugin-$name.json").writeText(json)

        assertTrue("$name: proxy must be a socks outbound to the helper", json.contains("\"type\": \"socks\""))
        assertTrue("$name: mapping inbound must be a socks listener", json.contains("\"type\": \"mixed\""))
        assertTrue("$name: mapping port missing", json.contains("\"listen_port\": 18081"))
        assertTrue("$name: a socks mapping must not rewrite the destination", !json.contains("\"override_address\""))
        assertTrue("$name: mapping inbound must be routed direct", json.contains("\"plugin-map-${profile.id}\""))
    }

    @Test
    fun pluginVlessXhttp() = emitSocksPlugin(
        "vless-xhttp",
        profile(
            "VLESS XHTTP",
            Outbound.Vless(
                server = "cdn.example.com",
                serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "xhttp",
                tls = TlsSettings(enabled = true, serverName = "front.example.com", utlsFingerprint = "chrome"),
                transport = TransportSettings(
                    type = "xhttp",
                    path = "/download",
                    host = "real.example.com",
                    mode = "packet-up",
                ),
            ),
        ),
    )

    @Test
    fun pluginOutboundWithoutPortsIsRejected() {
        val p = profile("naive", Outbound.Naive(server = "naive.example.com", serverPort = 443))
        assertThrows(IllegalStateException::class.java) {
            SingBoxConfig.buildJson(listOf(p), Settings())
        }
    }

    @Test
    fun vlessReality() = emit(
        "vless-reality",
        profile(
            "VLESS Reality",
            Outbound.Vless(
                server = "reality.example.com",
                serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                flow = "xtls-rprx-vision",
                network = "tcp",
                tls = TlsSettings(
                    enabled = true,
                    serverName = "www.microsoft.com",
                    utlsFingerprint = "chrome",
                    reality = RealitySettings(
                        publicKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                        shortId = "0123abcd",
                    ),
                ),
            ),
        ),
        Settings(routingMode = RoutingMode.RULE),
    )

    @Test
    fun vlessWsTls() = emit(
        "vless-ws-tls",
        profile(
            "VLESS WS",
            Outbound.Vless(
                server = "1.2.3.4",
                serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "ws",
                tls = TlsSettings(enabled = true, serverName = "cdn.example.com"),
                transport = TransportSettings("ws", path = "/lean", host = "cdn.example.com"),
            ),
        ),
        Settings(routingMode = RoutingMode.GLOBAL, ipv6 = true),
    )

    @Test
    fun vmessWs() = emit(
        "vmess-ws",
        profile(
            "VMess WS",
            Outbound.Vmess(
                server = "1.2.3.4",
                serverPort = 8443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                security = "auto",
                network = "ws",
                tls = TlsSettings(enabled = true, serverName = "cdn.example.com"),
                transport = TransportSettings("ws", path = "/vm", host = "cdn.example.com"),
            ),
        ),
        Settings(),
    )

    @Test
    fun trojanTls() = emit(
        "trojan-tls",
        profile(
            "Trojan",
            Outbound.Trojan(
                server = "trojan.example.com",
                serverPort = 443,
                password = "correct-horse-battery-staple",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "trojan.example.com"),
            ),
        ),
        Settings(),
    )

    @Test
    fun shadowsocks() = emit(
        "shadowsocks",
        profile(
            "Shadowsocks",
            Outbound.Shadowsocks(
                server = "ss.example.com",
                serverPort = 8388,
                method = "aes-256-gcm",
                password = "lean-shadowsocks-password",
            ),
        ),
        Settings(),
    )

    @Test
    fun hysteria2() = emit(
        "hysteria2",
        profile(
            "Hysteria2",
            Outbound.Hysteria2(
                server = "hy2.example.com",
                serverPort = 443,
                password = "hunter2",
                obfsType = "salamander",
                obfsPassword = "obfs-secret",
                tls = TlsSettings(enabled = true, serverName = "hy2.example.com"),
            ),
        ),
        Settings(),
    )

    @Test
    fun tuic() = emit(
        "tuic",
        profile(
            "TUIC",
            Outbound.Tuic(
                server = "tuic.example.com",
                serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                password = "hunter2",
                congestionControl = "bbr",
                udpRelayMode = "native",
                tls = TlsSettings(enabled = true, serverName = "tuic.example.com"),
            ),
        ),
        Settings(),
    )

    @Test
    fun wireguardSingle() {
        val settings = Settings()
        val p = profile(
            "WireGuard",
            Outbound.WireGuard(
                server = "192.0.2.1",
                serverPort = 51820,
                privateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEA=",
                peerPublicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFA=",
                localAddresses = listOf("10.0.0.2/32", "fd00::2/128"),
                allowedIps = listOf("0.0.0.0/0", "::/0"),
                persistentKeepalive = 25,
                mtu = 1408,
            ),
        )
        val json = SingBoxConfig.buildJson(p, settings)
        File(outDir, "wireguard.json").writeText(json)
        File(smokeDir, "wireguard.json").writeText(SingBoxConfig.buildJson(p, settings, smoke = true))
        assertTrue("wireguard: missing endpoints array", json.contains("\"endpoints\""))
        assertTrue("wireguard: missing wireguard endpoint", json.contains("\"type\": \"wireguard\""))
        assertTrue("wireguard: endpoint must use proxy tag", json.contains("\"tag\": \"proxy\""))
        assertTrue("wireguard: missing final proxy", json.contains("\"final\": \"proxy\""))
        assertTrue("wireguard: must not emit a wg outbound under outbounds",
            !json.substringBefore("\"endpoints\"").contains("\"type\": \"wireguard\""))
    }

    @Test
    fun wireguardWithoutLocalAddressesIsRejected() {
        val p = profile(
            "WireGuard without interface address",
            Outbound.WireGuard(
                server = "192.0.2.1",
                serverPort = 51820,
                privateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEA=",
                peerPublicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFA=",
                localAddresses = emptyList(),
            ),
        )

        val error = assertThrows(IllegalArgumentException::class.java) {
            SingBoxConfig.buildJson(p, Settings())
        }

        assertTrue(error.message.orEmpty().contains("localAddresses"))
    }

    @Test
    fun wireguardMixedAuto() {
        val vless = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val wg = profile(
            "WireGuard",
            Outbound.WireGuard(
                server = "192.0.2.1",
                serverPort = 51820,
                privateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEA=",
                peerPublicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFA=",
                localAddresses = listOf("10.0.0.2/32"),
                persistentKeepalive = 25,
            ),
        )
        val settings = Settings()
        val json = SingBoxConfig.buildJson(listOf(vless, wg), settings)
        File(outDir, "wg-mixed-auto.json").writeText(json)
        File(smokeDir, "wg-mixed-auto.json").writeText(SingBoxConfig.buildJson(listOf(vless, wg), settings, smoke = true))
        assertTrue("wg-mixed: missing endpoints array", json.contains("\"endpoints\""))
        assertTrue("wg-mixed: missing wireguard endpoint", json.contains("\"type\": \"wireguard\""))
        assertTrue("wg-mixed: missing urltest", json.contains("\"type\": \"urltest\""))
        assertTrue("wg-mixed: missing selector", json.contains("\"type\": \"selector\""))
        assertTrue("wg-mixed: vless node tag missing", json.contains("\"node-${vless.id}\""))
        assertTrue("wg-mixed: wg node tag missing", json.contains("\"node-${wg.id}\""))
    }

    @Test
    fun amneziaWgIsRejectedByNekoConfig() {
        val p = profile(
            "AmneziaWG",
            Outbound.WireGuard(
                server = "192.0.2.1",
                serverPort = 51820,
                privateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEA=",
                peerPublicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFA=",
                preSharedKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAQA=",
                localAddresses = listOf("10.0.0.2/32", "fd00::2/128"),
                allowedIps = listOf("0.0.0.0/0", "::/0"),
                persistentKeepalive = 25,
                mtu = 1280,
                awg = AmneziaParams(
                    jc = 4, jmin = 40, jmax = 70,
                    s1 = 86, s2 = 574,
                    h1 = "1278178387", h2 = "2179286639",
                    h3 = "3344343040", h4 = "4286611653",
                ),
            ),
        )
        val error = assertThrows(IllegalArgumentException::class.java) {
            SingBoxConfig.buildJson(p, Settings())
        }
        assertTrue(
            "AWG must be routed to the separate Amnezia engine",
            error.message.orEmpty().contains("AmneziaWG"),
        )
    }

    @Test
    fun muxAndFragment() = emit(
        "vless-mux-fragment",
        profile(
            "VLESS mux+frag",
            Outbound.Vless(
                server = "m.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "m.example.com"),
            ),
        ),
        Settings(mux = true, fragment = true),
    )

    @Test
    fun autoFastest() {
        val profiles = listOf(
            profile(
                "A",
                Outbound.Vless(
                    server = "a.example.com", serverPort = 443,
                    uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                    network = "tcp",
                    tls = TlsSettings(enabled = true, serverName = "a.example.com"),
                ),
            ),
            profile(
                "B",
                Outbound.Trojan(
                    server = "b.example.com", serverPort = 443,
                    password = "correct-horse-battery-staple",
                    tls = TlsSettings(enabled = true, serverName = "b.example.com"),
                ),
            ),
            profile(
                "C",
                Outbound.Shadowsocks(
                    server = "c.example.com", serverPort = 8388,
                    method = "aes-256-gcm", password = "lean-ss-password",
                ),
            ),
        )
        val settings = Settings()
        val json = SingBoxConfig.buildJson(profiles, settings)
        File(outDir, "auto.json").writeText(json)
        File(smokeDir, "auto.json").writeText(SingBoxConfig.buildJson(profiles, settings, smoke = true))
        assertTrue("auto: missing urltest", json.contains("\"type\": \"urltest\""))
        assertTrue("auto: missing selector", json.contains("\"type\": \"selector\""))
        assertTrue("auto: missing auto tag", json.contains("\"tag\": \"auto\""))
        assertTrue("auto: missing final proxy", json.contains("\"final\": \"proxy\""))
    }

    @Test
    fun autoWithExcludedFromTest() {
        val a = profile(
            "A",
            Outbound.Vless(
                server = "a.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "a.example.com"),
            ),
        )
        val b = profile(
            "B",
            Outbound.Trojan(
                server = "b.example.com", serverPort = 443,
                password = "correct-horse-battery-staple",
                tls = TlsSettings(enabled = true, serverName = "b.example.com"),
            ),
        ).copy(excludedFromTest = true)
        val settings = Settings()
        val json = SingBoxConfig.buildJson(listOf(a, b), settings)
        File(outDir, "auto-excluded.json").writeText(json)
        File(smokeDir, "auto-excluded.json").writeText(SingBoxConfig.buildJson(listOf(a, b), settings, smoke = true))
        fun occurrences(id: String) = Regex("\"node-$id\"").findAll(json).count()
        assertTrue("auto-excluded: A must be in outbounds+urltest+selector", occurrences(a.id) == 3)
        assertTrue("auto-excluded: B must be outbound+selector only", occurrences(b.id) == 2)
    }

    @Test
    fun ruDirectRuleSets() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings(ruDirect = true, routingMode = RoutingMode.RULE))
        File(outDir, "ru-direct.json").writeText(json)
        assertTrue("ru-direct: geoip-ru url", json.contains("https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-ru.srs"))
        assertTrue("ru-direct: geosite-category-ru url", json.contains("https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-category-ru.srs"))
        assertTrue("ru-direct: must NOT reference the 404 geosite-ru.srs", !json.contains("geosite-ru.srs"))
        val dnsDirect = jsonAfterTag(json, "dns-direct")
        assertTrue("ru-direct: dns-direct is the platform resolver", dnsDirect.contains("\"type\": \"local\""))
        assertTrue("ru-direct: dns-direct has no detour", !dnsDirect.contains("\"detour\""))
    }

    @Test
    fun globalModeOverridesRuDirectAndCustomRuleSets() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val global = SingBoxConfig.buildJson(
            p,
            Settings(
                ruDirect = true,
                routingMode = RoutingMode.GLOBAL,
                customRuleSets = listOf("https://example.com/my-geoip.srs"),
            ),
        )
        File(outDir, "global-overrides-ru-direct.json").writeText(global)
        assertTrue("global: no .ru/.su direct rule", !global.contains("\"domain_suffix\""))
        assertTrue("global: no geoip-ru rule_set reference", !global.contains("geoip-ru"))
        assertTrue("global: no custom rule_set reference", !global.contains("custom-0"))

        val ruleMode = SingBoxConfig.buildJson(
            p,
            Settings(
                ruDirect = true,
                routingMode = RoutingMode.RULE,
                customRuleSets = listOf("https://example.com/my-geoip.srs"),
            ),
        )
        assertTrue("rule mode: .ru/.su direct rule present", ruleMode.contains("\"domain_suffix\""))
        assertTrue("rule mode: custom rule_set referenced", ruleMode.contains("custom-0"))
    }

    @Test
    fun selectiveModeProxiesOnlyRuleSets() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(
            p,
            Settings(
                ruDirect = true,
                routingMode = RoutingMode.SELECTIVE,
                customRuleSets = listOf("https://example.com/my-geosite.srs"),
            ),
        )
        File(outDir, "selective-rule-sets.json").writeText(json)
        assertTrue("selective: route.final must be direct", json.contains("\"final\": \"direct\""))
        assertTrue("selective: route.final must not be proxy", !json.contains("\"final\": \"proxy\""))
        assertTrue("selective: custom rule_set declared", json.contains("custom-0"))
        val rule = json.substringAfter("\"custom-0\"").substringBefore("}")
        assertTrue("selective: custom rule-set must route to the proxy", rule.contains("\"outbound\": \"proxy\""))
        assertTrue("selective: no .ru/.su direct rule", !json.contains("\"domain_suffix\""))
        assertTrue("selective: no geoip-ru rule_set", !json.contains("geoip-ru"))

        val bare = SingBoxConfig.buildJson(p, Settings(routingMode = RoutingMode.SELECTIVE))
        assertTrue("selective (bare): still direct final", bare.contains("\"final\": \"direct\""))
        assertTrue("selective (bare): proxy outbound still built", bare.contains("\"tag\": \"proxy\""))

        val ruleMode = SingBoxConfig.buildJson(
            p,
            Settings(
                ruDirect = true,
                routingMode = RoutingMode.RULE,
                customRuleSets = listOf("https://example.com/my-geosite.srs"),
            ),
        )
        assertTrue("rule mode: final stays proxy", ruleMode.contains("\"final\": \"proxy\""))
        val ruleModeRule = ruleMode.substringAfter("\"custom-0\"").substringBefore("}")
        assertTrue("rule mode: custom rule-set routes direct", ruleModeRule.contains("\"outbound\": \"direct\""))
    }

    @Test
    fun autoGroupListsTheFastestMeasuredNodeFirst() {
        fun node(id: String, latency: Int?, excluded: Boolean = false) = profile(
            id,
            Outbound.Vless(server = "$id.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"),
        ).copy(id = id, latencyMs = latency, excludedFromTest = excluded)

        val json = SingBoxConfig.buildJson(
            listOf(
                node("slow", 240),
                node("untested", null),
                node("fast", 31),
                node("excluded", 5, excluded = true),
            ),
            Settings(),
        )
        File(outDir, "auto-order.json").writeText(json)
        val config = kotlinx.serialization.json.Json.parseToJsonElement(json) as kotlinx.serialization.json.JsonObject
        val outbounds = config["outbounds"] as kotlinx.serialization.json.JsonArray
        val auto = outbounds.map { it as kotlinx.serialization.json.JsonObject }
            .first { (it["tag"] as kotlinx.serialization.json.JsonPrimitive).content == "auto" }
        val order = (auto["outbounds"] as kotlinx.serialization.json.JsonArray)
            .map { (it as kotlinx.serialization.json.JsonPrimitive).content }
        assertEquals(listOf("node-fast", "node-slow", "node-untested"), order)

        val selector = outbounds.map { it as kotlinx.serialization.json.JsonObject }
            .first { (it["tag"] as kotlinx.serialization.json.JsonPrimitive).content == "proxy" }
        val selectable = (selector["outbounds"] as kotlinx.serialization.json.JsonArray)
            .map { (it as kotlinx.serialization.json.JsonPrimitive).content }
        assertTrue("an excluded server stays selectable by hand", selectable.contains("node-excluded"))
    }

    @Test
    fun rootRedirectReplacesTunWithLoopbackListeners() {
        val p = profile("VLESS", Outbound.Vless(server = "de.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"))
        val ports = SingBoxConfig.RootPorts(tcp = 40001, dns = 40002, probe = 40003, ipv6 = true)
        val settings = Settings(rootRedirect = true, fakeDns = true)
        val json = SingBoxConfig.buildJson(listOf(p), settings, rootPorts = ports)
        File(outDir, "root-redirect.json").writeText(json)
        val config = kotlinx.serialization.json.Json.parseToJsonElement(json) as kotlinx.serialization.json.JsonObject
        val inbounds = (config["inbounds"] as kotlinx.serialization.json.JsonArray).map { it.toString() }
        assertTrue("root: no tun inbound", inbounds.none { it.contains("\"type\":\"tun\"") })
        assertTrue("root: v4 redirect", inbounds.any { it.contains("\"type\":\"redirect\"") && it.contains("\"127.0.0.1\"") && it.contains("40001") })
        assertTrue("root: v6 redirect", inbounds.any { it.contains("\"type\":\"redirect\"") && it.contains("\"::1\"") && it.contains("40001") })
        assertTrue("root: dns listener", inbounds.any { it.contains("\"tag\":\"dns-in\"") && it.contains("40002") })
        assertTrue("root: probe listener", inbounds.any { it.contains("\"tag\":\"probe-in\"") && it.contains("40003") })
        val rules = ((config["route"] as kotlinx.serialization.json.JsonObject)["rules"] as kotlinx.serialization.json.JsonArray).map { it.toString() }
        assertTrue("root: dns hijack is the first rule", rules.first().contains("dns-in") && rules.first().contains("hijack-dns"))
        assertTrue("root: no fakeip server", !json.contains("\"fakeip\""))
        assertTrue(
            "TEST-NET-1 probe is refused by the core, not dialed",
            rules.any { it.contains("192.0.2.0/24") && it.contains("\"reject\"") },
        )

        val noV6 = SingBoxConfig.buildJson(listOf(p), settings, rootPorts = ports.copy(ipv6 = false))
        assertTrue("root without ::1: no v6 listeners", !noV6.contains("redir-in6") && !noV6.contains("dns-in6"))

        val proxyOnly = SingBoxConfig.buildJson(
            listOf(p),
            settings.copy(serviceMode = com.th3web.lean.data.SettingsDefaults.SERVICE_MODE_PROXY),
            rootPorts = ports,
        )
        assertTrue("proxy mode: no redirect", !proxyOnly.contains("\"redirect\""))
        assertTrue("proxy mode: mixed listener kept", proxyOnly.contains("proxy-in"))

        val off = SingBoxConfig.buildJson(listOf(p), Settings(rootRedirect = false, fakeDns = true), rootPorts = ports)
        assertTrue("off: tun inbound", off.contains("\"type\": \"tun\""))
        assertTrue("off: no redirect", !off.contains("\"redirect\""))
        assertTrue("off: fakeip kept", off.contains("\"fakeip\""))
    }

    @Test
    fun customRuleSets() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(
            p,
            Settings(customRuleSets = listOf("https://example.com/my-geoip.srs", "   ", "not-a-url")),
        )
        File(outDir, "custom-rulesets.json").writeText(json)
        assertTrue("custom: url emitted", json.contains("https://example.com/my-geoip.srs"))
        assertTrue("custom: stable tag emitted", json.contains("\"tag\": \"custom-0\""))
        assertTrue("custom: junk lines dropped", !json.contains("custom-1"))
    }

    @Test
    fun wireguardDnsStaysInTheTunnelUnlessAskedOtherwise() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val tunnelled = SingBoxConfig.buildJson(p, Settings())
        assertTrue(
            "default: no blanket outbound rule sending lookups direct",
            !tunnelled.contains("\"any\""),
        )

        val direct = SingBoxConfig.buildJson(p, Settings(wgDnsThroughTunnel = false))
        File(outDir, "wg-dns-direct.json").writeText(direct)
        assertTrue("opt-out: the reference client's outbound rule is emitted", direct.contains("\"any\""))

        listOf(tunnelled, direct).forEach {
            assertTrue("dns-remote keeps its resolver", jsonAfterTag(it, "dns-remote", window = 300).contains("dns-direct"))
        }
    }

    @Test
    fun defaultDnsTunAndPinnedSchema() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings())
        val dnsDirect = jsonAfterTag(json, "dns-direct")
        assertTrue("default: dns-direct is the platform resolver", dnsDirect.contains("\"type\": \"local\""))
        assertTrue("default: dns-direct has no detour", !dnsDirect.contains("\"detour\""))
        val dnsLocal = jsonAfterTag(json, "dns-local")
        assertTrue("default: dns-local is the platform resolver", dnsLocal.contains("\"type\": \"local\""))
        assertTrue("default: Neko IPv4 address", json.contains("\"172.19.0.1/30\""))
        assertTrue("default: Neko MTU", json.contains("\"mtu\": 9000"))
        assertTrue("default: no clash API listener", !json.contains("\"clash_api\""))
        assertTrue("default: Neko endpoint-independent NAT", json.contains("\"endpoint_independent_nat\": true"))
        assertTrue("default: multicast is rejected", json.contains("\"224.0.0.0/3\""))
        assertTrue("default: native logger owns output", !json.contains("\"output\""))
        assertTrue("default: route detects the physical interface", json.contains("\"auto_detect_interface\": true"))
        assertTrue("default: cache file remains enabled", json.contains("\"cache_file\""))
    }

    @Test
    fun explicitDirectDnsIpLiteralStaysUdp() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings(directDns = "1.1.1.1"))
        val dnsDirect = jsonAfterTag(json, "dns-direct")
        assertTrue("explicit 1.1.1.1: dns-direct is plain udp", dnsDirect.contains("\"type\": \"udp\""))
        assertTrue("explicit 1.1.1.1: server is 1.1.1.1", dnsDirect.contains("\"server\": \"1.1.1.1\""))
        assertTrue("explicit 1.1.1.1: no detour", !dnsDirect.contains("\"detour\""))
    }

    @Test
    fun remoteDnsResolvesItsOwnHostnameThroughTheDirectResolver() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings())
        val remote = jsonAfterTag(json, "dns-remote", window = 300)
        assertTrue("remote: still a DoH on a hostname", remote.contains("\"server\": \"dns.google\""))
        assertTrue("remote: routed through the proxy", remote.contains("\"detour\": \"proxy\""))
        assertTrue("remote: its own host resolves via dns-direct", remote.contains("\"server\": \"dns-direct\""))

        val literal = SingBoxConfig.buildJson(p, Settings(remoteDns = "https://8.8.8.8/dns-query"))
        val literalRemote = jsonAfterTag(literal, "dns-remote", window = 300)
        assertTrue("literal remote: no resolver needed", !literalRemote.contains("\"domain_resolver\""))
    }

    @Test
    fun hostnameDirectDnsKeepsItsDohAndResolvesViaDnsLocal() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings(directDns = "https://dns.google/dns-query"))
        File(outDir, "direct-dns-hostname.json").writeText(json)
        val dnsDirect = jsonAfterTag(json, "dns-direct", window = 260)
        assertTrue("hostname DoH: kept as https", dnsDirect.contains("\"type\": \"https\""))
        assertTrue("hostname DoH: host preserved", dnsDirect.contains("\"server\": \"dns.google\""))
        assertTrue("hostname DoH: resolved by dns-local", dnsDirect.contains("\"server\": \"dns-local\""))
        assertTrue("hostname DoH: still no detour", !dnsDirect.contains("\"detour\""))
    }

    @Test
    fun blankRemoteDnsFallsBackToLocal() {
        val p = profile(
            "VLESS",
            Outbound.Vless(
                server = "de.example.com", serverPort = 443,
                uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
                network = "tcp",
                tls = TlsSettings(enabled = true, serverName = "de.example.com"),
            ),
        )
        listOf("blank" to "", "scheme-only" to "https://", "whitespace" to "   ").forEach { (name, spec) ->
            val json = SingBoxConfig.buildJson(p, Settings(remoteDns = spec))
            File(outDir, "remote-dns-$name.json").writeText(json)
            File(smokeDir, "remote-dns-$name.json").writeText(SingBoxConfig.buildJson(p, Settings(remoteDns = spec), smoke = true))
            assertTrue("$name remoteDns must not emit an empty server", !json.contains("\"server\": \"\""))
        }
    }

    private fun vlessP(name: String, host: String) = profile(
        name,
        Outbound.Vless(
            server = host, serverPort = 443,
            uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
            network = "tcp", tls = TlsSettings(enabled = true, serverName = host),
        ),
    )

    @Test
    fun mixedAutoWithWgLowersTunMtu() {
        val wg = profile(
            "WG",
            Outbound.WireGuard(
                server = "192.0.2.1", serverPort = 51820,
                privateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEA=",
                peerPublicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAFA=",
                localAddresses = listOf("10.0.0.2/32"), persistentKeepalive = 25,
            ),
        )
        val json = SingBoxConfig.buildJson(listOf(vlessP("A", "a.example.com"), wg), Settings())
        File(outDir, "mixed-wg-mtu.json").writeText(json)
        assertTrue("mixed-wg: TUN MTU must not keep the Neko default", !json.contains("\"mtu\": 9000"))
        assertTrue("mixed-wg: 1280 MTU present", json.contains("\"mtu\": 1280"))
    }

    private fun jsonAfterTag(json: String, tag: String, window: Int = 120): String {
        val i = json.indexOf("\"tag\": \"$tag\"")
        assertTrue("tag \"$tag\" not found in json", i >= 0)
        return json.substring(i, minOf(json.length, i + window))
    }

    @Test
    fun duplicateProfileIdsDeduped() {
        val a = vlessP("A", "a.example.com")
        val b = profile("B", Outbound.Trojan(server = "b.example.com", serverPort = 443, password = "pw", tls = TlsSettings(enabled = true, serverName = "b.example.com")))
        val json = SingBoxConfig.buildJson(listOf(a, b, a.copy(name = "A-dup")), Settings())
        File(outDir, "dup-id.json").writeText(json)
        assertTrue("dup-id: node-A must appear 3×", Regex("\"node-${a.id}\"").findAll(json).count() == 3)
    }

    @Test
    fun dohTrailingSlashPathDropped() {
        val json = SingBoxConfig.buildJson(vlessP("A", "a.example.com"), Settings(remoteDns = "https://dns.example/"))
        File(outDir, "doh-slash.json").writeText(json)
        assertTrue("doh: bare-slash path must not be emitted", !json.contains("\"path\": \"/\""))
    }

    @Test
    fun hysteria2ObfsTypeWithoutPasswordOmitsObfs() {
        val p = profile(
            "HY2",
            Outbound.Hysteria2(
                server = "hy2.example.com", serverPort = 443, password = "hunter2",
                obfsType = "salamander", obfsPassword = "",
                tls = TlsSettings(enabled = true, serverName = "hy2.example.com"),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings())
        File(outDir, "hy2-obfs-nopass.json").writeText(json)
        assertTrue("hy2: no obfs block without a password", !json.contains("\"obfs\""))
    }

    @Test
    fun realityNotEmittedOnQuic() {
        val p = profile(
            "HY2-reality",
            Outbound.Hysteria2(
                server = "h.example.com", serverPort = 443, password = "x",
                tls = TlsSettings(
                    enabled = true,
                    reality = RealitySettings(publicKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8", shortId = "0123abcd"),
                ),
            ),
        )
        val json = SingBoxConfig.buildJson(p, Settings())
        File(outDir, "reality-quic.json").writeText(json)
        assertTrue("reality: must not appear on a QUIC outbound", !json.contains("\"reality\""))
    }

    private fun emitUrlTest(name: String, o: Outbound, settings: Settings = Settings()) {
        val json = SingBoxConfig.buildUrlTestJson(o, settings)
        File(outDir, "urltest-$name.json").writeText(json)
        File(smokeDir, "urltest-$name.json").writeText(json)
        assertTrue("$name: must have no inbounds (headless)", !json.contains("\"inbounds\""))
        assertTrue("$name: missing proxy outbound", json.contains("\"tag\": \"proxy\""))
        assertTrue("$name: route.final must point at proxy", json.contains("\"final\": \"proxy\""))
        assertTrue("$name: must not reference dns-remote (bootstrap-only DNS)", !json.contains("dns-remote"))
        assertTrue(
            "$name: route.auto_detect_interface must be true, else the probe's sockets " +
                "are never protected and loop back through the active tunnel",
            json.contains("\"auto_detect_interface\": true"),
        )
    }

    @Test
    fun urlTestVlessReality() = emitUrlTest(
        "vless-reality",
        Outbound.Vless(
            server = "reality.example.com",
            serverPort = 443,
            uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
            flow = "xtls-rprx-vision",
            network = "tcp",
            tls = TlsSettings(
                enabled = true,
                serverName = "www.microsoft.com",
                utlsFingerprint = "chrome",
                reality = RealitySettings(
                    publicKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                    shortId = "0123abcd",
                ),
            ),
        ),
    )

    @Test
    fun urlTestShadowsocks() = emitUrlTest(
        "shadowsocks",
        Outbound.Shadowsocks(server = "ss.example.com", serverPort = 8388, method = "aes-256-gcm", password = "x"),
    )

    @Test
    fun urlTestRejectsWireGuard() {
        val wg = Outbound.WireGuard(
            server = "wg.example.com", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
        )
        assertThrows(IllegalArgumentException::class.java) {
            SingBoxConfig.buildUrlTestJson(wg, Settings())
        }
    }

    @Test
    fun transferTestAddsOneLoopbackSocksInbound() {
        val json = SingBoxConfig.buildUrlTestJson(
            Outbound.Shadowsocks(server = "ss.example.com", serverPort = 8388, method = "aes-256-gcm", password = "x"),
            Settings(),
            socksPort = 39517,
        )
        File(outDir, "urltest-transfer.json").writeText(json)
        File(smokeDir, "urltest-transfer.json").writeText(json)
        assertTrue("one inbound expected", json.contains("\"inbounds\""))
        assertTrue("SOCKS listener expected", json.contains("\"type\": \"socks\""))
        assertTrue("must listen on loopback only", json.contains("\"listen\": \"127.0.0.1\""))
        assertTrue(!json.contains("0.0.0.0"))
        assertTrue(json.contains("\"listen_port\": 39517"))
        assertTrue("route.final must point at proxy", json.contains("\"final\": \"proxy\""))
        assertTrue(json.contains("\"auto_detect_interface\": true"))
    }

    @Test
    fun urlTestHonoursACustomDirectDns() {
        val json = SingBoxConfig.buildUrlTestJson(
            Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"),
            Settings(directDns = "1.1.1.1"),
        )
        assertTrue("custom direct DNS must be honoured", json.contains("1.1.1.1"))
    }

    @Test
    fun urlTestWithHostnameDirectDnsIncludesLocalResolver() {
        val json = SingBoxConfig.buildUrlTestJson(
            Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"),
            Settings(directDns = "https://dns.google/dns-query"),
        )
        assertTrue("urltest hostname DoH needs dns-local server", json.contains("\"tag\": \"dns-local\""))
        assertTrue("urltest hostname DoH references dns-local", json.contains("\"server\": \"dns-local\""))
    }

    @Test
    fun urltestUsesCalmIntervalAndKeepsActiveConnectionsAlive() {
        val profiles = listOf(
            profile("A", Outbound.Shadowsocks(server = "a.example.com", serverPort = 8388, method = "aes-256-gcm", password = "x")),
            profile("B", Outbound.Shadowsocks(server = "b.example.com", serverPort = 8388, method = "aes-256-gcm", password = "y")),
        )
        val json = SingBoxConfig.buildJson(profiles, Settings())
        val autoBlock = jsonAfterTag(json, "auto", window = 480)
        assertTrue("urltest interval must be 3m", autoBlock.contains("\"interval\": \"3m\""))
        assertTrue("urltest tolerance must be 150", autoBlock.contains("\"tolerance\": 150"))
        assertTrue("urltest must not interrupt live connections", autoBlock.contains("\"interrupt_exist_connections\": false"))
        val selectorBlock = jsonAfterTag(json, "proxy", window = 480)
        assertTrue("selector keeps immediate manual switch", selectorBlock.contains("\"interrupt_exist_connections\": true"))
    }

    @Test
    fun ruDirectRoutesPunycodeRfAndResolvesRuDomainsDirectly() {
        val p = profile(
            "VLESS",
            Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"),
        )
        val json = SingBoxConfig.buildJson(p, Settings(ruDirect = true, routingMode = RoutingMode.RULE))
        assertTrue("ru-direct must include .xn--p1ai", json.contains("\".xn--p1ai\""))
        val dnsSection = json.substringBefore("\"inbounds\"")
        assertTrue("dns rules must route .ru/.su/.xn--p1ai directly", dnsSection.contains("\".ru\""))
        assertTrue("dns rules must target dns-direct", dnsSection.contains("\"server\": \"dns-direct\""))
    }

    @Test
    fun fakeDnsExcludesServerAndBootstrapDomainsBeforeFakeRule() {
        val p = profile(
            "VLESS",
            Outbound.Vless(server = "node.example.com", serverPort = 443, uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"),
        )
        val config = kotlinx.serialization.json.Json.parseToJsonElement(
            SingBoxConfig.buildJson(
                p,
                Settings(
                    fakeDns = true,
                    directDns = "https://dns.quad9.net/dns-query",
                    remoteDns = "https://dns.google/dns-query",
                ),
            ),
        ) as kotlinx.serialization.json.JsonObject
        val dns = config["dns"] as kotlinx.serialization.json.JsonObject
        val rules = (dns["rules"] as kotlinx.serialization.json.JsonArray).map { it.toString() }
        val localRule = rules.indexOfFirst { it.contains("dns.quad9.net") && it.contains("dns-local") }
        val directRule = rules.indexOfFirst {
            it.contains("node.example.com") && it.contains("dns.google") && it.contains("dns-direct")
        }
        val fakeRule = rules.indexOfFirst { it.contains("dns-fake") }
        assertTrue("directDns host must resolve via dns-local before dns-fake", localRule >= 0 && localRule < fakeRule)
        assertTrue("server and remoteDns hosts must resolve via dns-direct before dns-fake", directRule >= 0 && directRule < fakeRule)
    }
}
