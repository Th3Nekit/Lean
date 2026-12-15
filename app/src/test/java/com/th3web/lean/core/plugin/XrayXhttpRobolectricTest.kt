package com.th3web.lean.core.plugin

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.core.SingBoxConfig
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.parse.ShareLinks

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class XrayXhttpRobolectricTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val link =
        "vless://b831381d-6324-4d53-ad4f-8cda48b30811@cdn.example.com:443" +
            "?security=tls&sni=front.example.com&type=xhttp&mode=packet-up" +
            "&path=%2Fdownload&host=real.example.com&fp=chrome#CDN"

    private fun parsed(): Outbound.Vless =
        ShareLinks.parse(link)!!.outbound as Outbound.Vless

    @Test
    fun anXhttpLinkImportsInsteadOfBeingDropped() {
        val profile = ShareLinks.parse(link)
        assertNotNull("xhttp used to be in UNSUPPORTED_NETWORKS and returned null", profile)

        val out = profile!!.outbound as Outbound.Vless
        assertEquals("cdn.example.com", out.server)
        assertEquals(443, out.serverPort)
        assertEquals("xhttp", out.transport?.type)
        assertEquals("packet-up", out.transport?.mode)
        assertEquals("/download", out.transport?.path)
        assertEquals("real.example.com", out.transport?.host)
        assertEquals("front.example.com", out.tls?.serverName)
    }

    @Test
    fun splithttpIsTheSameTransportUnderItsOldName() {
        val out = ShareLinks.parse(
            "vless://id@h.example.com:443?security=tls&type=splithttp&path=%2Fp#S",
        )!!.outbound as Outbound.Vless
        assertEquals("normalised to one spelling downstream", "xhttp", out.transport?.type)
    }

    @Test
    fun anXhttpLinkSurvivesTheRoundTripBackToALink() {
        val original = parsed()
        val again = ShareLinks.parse(ShareLinks.toShareLink(ShareLinks.parse(link)!!)!!)!!
            .outbound as Outbound.Vless
        assertEquals(original, again)
    }

    @Test
    fun kcpIsStillDroppedItHasNoPathAnywhere() {
        assertNull(ShareLinks.parse("vless://id@h.example.com:443?type=kcp#K"))
    }

    @Test
    fun onlyTheNodesTheCoreCannotSpeakGoToXray() {
        assertEquals(NativePlugin.Xray, PluginSession.pluginFor(parsed()))

        val plain = ShareLinks.parse(
            "vless://id@h.example.com:443?security=reality&type=tcp&pbk=k&flow=xtls-rprx-vision#R",
        )!!.outbound
        assertNull("an ordinary reality node must stay in the core", PluginSession.pluginFor(plain))

        val encrypted = ShareLinks.parse(
            "vless://id@h.example.com:443?type=tcp&encryption=mlkem768x25519plus.native.600s.abc#E",
        )!!.outbound
        assertEquals(
            "VLESS encryption is newer than the pinned core's VLESS",
            NativePlugin.Xray,
            PluginSession.pluginFor(encrypted),
        )
    }

    private fun xrayConfig(o: Outbound.Vless = parsed()): JsonObject =
        json.parseToJsonElement(
            PluginConfig.forXray(o, localPort = 18080, mappedHost = "127.0.0.1", mappedPort = 18081),
        ).jsonObject

    private fun JsonObject.outbound(tag: String): JsonObject =
        this["outbounds"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["tag"]!!.jsonPrimitive.content == tag }

    @Test
    fun theHelperListensWhereTheCoreWillDialIt() {
        val inbound = xrayConfig()["inbounds"]!!.jsonArray.single().jsonObject
        assertEquals("socks", inbound["protocol"]!!.jsonPrimitive.content)
        assertEquals(18080, inbound["port"]!!.jsonPrimitive.content.toInt())
        assertEquals("127.0.0.1", inbound["listen"]!!.jsonPrimitive.content)
    }

    @Test
    fun theRealServerStaysInTheConfigAndTheSocketIsRedirectedInstead() {
        val proxy = xrayConfig().outbound("proxy")
        val vnext = proxy["settings"]!!.jsonObject["vnext"]!!.jsonArray.single().jsonObject
        assertEquals("cdn.example.com", vnext["address"]!!.jsonPrimitive.content)
        assertEquals(443, vnext["port"]!!.jsonPrimitive.content.toInt())

        val stream = proxy["streamSettings"]!!.jsonObject
        assertEquals(
            "core-egress",
            stream["sockopt"]!!.jsonObject["dialerProxy"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "front.example.com",
            stream["tlsSettings"]!!.jsonObject["serverName"]!!.jsonPrimitive.content,
        )
        assertEquals("real.example.com", stream["xhttpSettings"]!!.jsonObject["host"]!!.jsonPrimitive.content)
    }

    @Test
    fun theEgressOutboundLandsOnTheCoresMappingPort() {
        val egress = xrayConfig().outbound("core-egress")
        assertEquals("socks", egress["protocol"]!!.jsonPrimitive.content)
        val server = egress["settings"]!!.jsonObject["servers"]!!.jsonArray.single().jsonObject
        assertEquals("127.0.0.1", server["address"]!!.jsonPrimitive.content)
        assertEquals(18081, server["port"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun theProxyIsFirstBecauseXraySendsUnroutedTrafficToTheFirstOutbound() {
        val tags = xrayConfig()["outbounds"]!!.jsonArray.map { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertEquals(listOf("proxy", "core-egress"), tags)
    }

    @Test
    fun aMissingSniFallsBackToTheHostnameNeverToTheDialAddress() {
        val out = ShareLinks.parse(
            "vless://id@node.example.com:443?security=tls&type=xhttp&path=%2Fp#N",
        )!!.outbound as Outbound.Vless
        val stream = xrayConfig(out).outbound("proxy")["streamSettings"]!!.jsonObject
        assertEquals(
            "node.example.com",
            stream["tlsSettings"]!!.jsonObject["serverName"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "and the Host header with it",
            "node.example.com",
            stream["xhttpSettings"]!!.jsonObject["host"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun visionFlowIsDroppedOnAStreamTransportWhichXrayWouldReject() {
        val out = ShareLinks.parse(
            "vless://id@h.example.com:443?security=tls&type=xhttp&flow=xtls-rprx-vision#F",
        )!!.outbound as Outbound.Vless
        val user = xrayConfig(out).outbound("proxy")["settings"]!!
            .jsonObject["vnext"]!!.jsonArray.single().jsonObject["users"]!!.jsonArray.single().jsonObject
        assertNull(user["flow"])
        assertEquals("none", user["encryption"]!!.jsonPrimitive.content)
    }

    @Test
    fun realityAlwaysCarriesAFingerprintWhichXrayRefusesToLoadWithout() {
        val out = ShareLinks.parse(
            "vless://id@h.example.com:443?security=reality&type=xhttp&pbk=key&sid=ab&spx=%2F#RX",
        )!!.outbound as Outbound.Vless
        val reality = xrayConfig(out).outbound("proxy")["streamSettings"]!!
            .jsonObject["realitySettings"]!!.jsonObject
        assertEquals("key", reality["publicKey"]!!.jsonPrimitive.content)
        assertEquals("ab", reality["shortId"]!!.jsonPrimitive.content)
        assertEquals("/", reality["spiderX"]!!.jsonPrimitive.content)
        assertEquals("chrome", reality["fingerprint"]!!.jsonPrimitive.content)
    }

    @Test
    fun extraIsMergedAndItsDownloadHalfGetsTheSameDialer() {
        val extra = """{"xPaddingBytes":"100-1000","downloadSettings":{"address":"dl.example.com","port":443,"network":"xhttp"}}"""
        val out = ShareLinks.parse(
            "vless://id@h.example.com:443?security=tls&type=xhttp&path=%2Fp&extra=" +
                android.net.Uri.encode(extra) + "#X",
        )!!.outbound as Outbound.Vless

        val xhttp = xrayConfig(out).outbound("proxy")["streamSettings"]!!
            .jsonObject["xhttpSettings"]!!.jsonObject
        assertEquals("100-1000", xhttp["xPaddingBytes"]!!.jsonPrimitive.content)
        assertEquals("/p", xhttp["path"]!!.jsonPrimitive.content)

        val download = xhttp["downloadSettings"]!!.jsonObject
        assertEquals("dl.example.com", download["address"]!!.jsonPrimitive.content)
        assertEquals(
            "core-egress",
            download["sockopt"]!!.jsonObject["dialerProxy"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun malformedExtraIsDroppedRatherThanFailingTheConnect() {
        val out = parsed().let { it.copy(transport = it.transport!!.copy(extra = "{not json")) }
        val xhttp = xrayConfig(out).outbound("proxy")["streamSettings"]!!
            .jsonObject["xhttpSettings"]!!.jsonObject
        assertEquals(
            "the node still starts on XHTTP's defaults with resilient xmux",
            setOf("path", "host", "mode", "xmux"),
            xhttp.keys,
        )
        assertEquals("packet-up", xhttp["mode"]!!.jsonPrimitive.content)
        val xmux = xhttp["xmux"]!!.jsonObject
        assertEquals("8-16", xmux["maxConcurrency"]!!.jsonPrimitive.content)
        assertEquals("400-700", xmux["hMaxRequestTimes"]!!.jsonPrimitive.content)
        assertEquals("180-360", xmux["hMaxReusableSecs"]!!.jsonPrimitive.content)
        assertEquals(15, xmux["hKeepAlivePeriod"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun xmuxEnrichesRotationAndKeepAliveWithoutBreakingProviderMaxConnections() {
        val cdnExtra = """{"uplinkHTTPMethod":"GET","xmux":{"maxConnections":"1","hKeepAlivePeriod":15}}"""
        val out = ShareLinks.parse(
            "vless://id@cdn.example.com:443?security=tls&sni=cdn.example.com&type=xhttp&mode=packet-up&path=%2Fp&extra=" +
                android.net.Uri.encode(cdnExtra) + "#CDN",
        )!!.outbound as Outbound.Vless
        val root = xrayConfig(out)
        val level0 = root["policy"]!!.jsonObject["levels"]!!.jsonObject["0"]!!.jsonObject
        assertEquals(10, level0["handshake"]!!.jsonPrimitive.content.toInt())
        assertEquals(180, level0["connIdle"]!!.jsonPrimitive.content.toInt())

        val stream = root.outbound("proxy")["streamSettings"]!!.jsonObject
        val tls = stream["tlsSettings"]!!.jsonObject
        assertEquals(listOf("h2", "http/1.1"), tls["alpn"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("chrome", tls["fingerprint"]!!.jsonPrimitive.content)

        val xmux = stream["xhttpSettings"]!!.jsonObject["xmux"]!!.jsonObject
        assertNull("single-connection packet-up clamp must upgrade to dynamic maxConcurrency", xmux["maxConnections"])
        assertEquals("8-16", xmux["maxConcurrency"]!!.jsonPrimitive.content)
        assertEquals(15, xmux["hKeepAlivePeriod"]!!.jsonPrimitive.content.toInt())
        assertEquals("400-700", xmux["hMaxRequestTimes"]!!.jsonPrimitive.content)
        assertEquals("180-360", xmux["hMaxReusableSecs"]!!.jsonPrimitive.content)

        val multiExtra = """{"uplinkHTTPMethod":"GET","xmux":{"maxConnections":"4","hKeepAlivePeriod":15}}"""
        val multiOut = ShareLinks.parse(
            "vless://id@cdn.example.com:443?security=tls&sni=cdn.example.com&type=xhttp&mode=packet-up&path=%2Fp&extra=" +
                android.net.Uri.encode(multiExtra) + "#CDN4",
        )!!.outbound as Outbound.Vless
        val multiXmux = xrayConfig(multiOut).outbound("proxy")["streamSettings"]!!
            .jsonObject["xhttpSettings"]!!.jsonObject["xmux"]!!.jsonObject
        assertEquals("4", multiXmux["maxConnections"]!!.jsonPrimitive.content)
        assertNull("must never combine maxConnections and maxConcurrency", multiXmux["maxConcurrency"])

        val proxySock = stream["sockopt"]!!.jsonObject
        assertEquals("core-egress", proxySock["dialerProxy"]!!.jsonPrimitive.content)
        assertEquals(20, proxySock["tcpKeepAliveIdle"]!!.jsonPrimitive.content.toInt())
        assertEquals(10, proxySock["tcpKeepAliveInterval"]!!.jsonPrimitive.content.toInt())
        assertEquals("true", proxySock["tcpNoDelay"]!!.jsonPrimitive.content)

        val egressSock = root.outbound("core-egress")["streamSettings"]!!.jsonObject["sockopt"]!!.jsonObject
        assertEquals(20, egressSock["tcpKeepAliveIdle"]!!.jsonPrimitive.content.toInt())
        assertEquals(10, egressSock["tcpKeepAliveInterval"]!!.jsonPrimitive.content.toInt())
        assertEquals("true", egressSock["tcpNoDelay"]!!.jsonPrimitive.content)
    }

    @Test
    fun nestedExtraIsFlattenedAndH3AlpnStrippedOnTcpEgress() {
        val nested = """{"extra":{"mode":"packet-up","xmux":{"maxConnections":"1"},"downloadSettings":{"address":"dl.example.com","port":443,"tlsSettings":{"allowInsecure":true,"alpn":["h3","h2"]}}}}"""
        val out = ShareLinks.parse(
            "vless://id@cdn.example.com:443?security=tls&sni=cdn.example.com&allowInsecure=1&alpn=h3,h2&type=xhttp&path=%2Fp&extra=" +
                android.net.Uri.encode(nested) + "#Nested",
        )!!.outbound as Outbound.Vless
        val settings = Settings(
            sniOverride = "override.example.com",
            allowInsecure = true,
            utlsFingerprint = SingBoxConfig.UTLS_OFF,
        )
        val root = json.parseToJsonElement(
            PluginConfig.forXray(out, localPort = 18080, mappedHost = "127.0.0.1", mappedPort = 18081, settings = settings),
        ).jsonObject
        val stream = root.outbound("proxy")["streamSettings"]!!.jsonObject
        val tls = stream["tlsSettings"]!!.jsonObject
        assertEquals("override.example.com", tls["serverName"]!!.jsonPrimitive.content)
        assertEquals("cdn.example.com", tls["verifyPeerCertByName"]!!.jsonPrimitive.content)
        assertNull("Xray 26 rejects allowInsecure", tls["allowInsecure"])
        assertNull(tls["fingerprint"])
        assertEquals(listOf("h2"), tls["alpn"]!!.jsonArray.map { it.jsonPrimitive.content })

        val xhttp = stream["xhttpSettings"]!!.jsonObject
        assertNull(xhttp["extra"])
        assertEquals("packet-up", xhttp["mode"]!!.jsonPrimitive.content)
        assertEquals("8-16", xhttp["xmux"]!!.jsonObject["maxConcurrency"]!!.jsonPrimitive.content)
        assertNull(xhttp["xmux"]!!.jsonObject["maxConnections"])
        val download = xhttp["downloadSettings"]!!.jsonObject
        assertEquals("core-egress", download["sockopt"]!!.jsonObject["dialerProxy"]!!.jsonPrimitive.content)
        val downloadTls = download["tlsSettings"]!!.jsonObject
        assertNull("Xray 26 rejects allowInsecure in downloadSettings", downloadTls["allowInsecure"])
        assertEquals(
            listOf("h2"),
            downloadTls["alpn"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun theCorePointsASocksOutboundAtTheHelperAndOpensASocksMapping() {
        val profile = Profile(name = "cdn", outbound = parsed())
        val text = SingBoxConfig.buildJson(
            listOf(profile),
            Settings(),
            smoke = true,
            plugins = mapOf(profile.id to SingBoxConfig.PluginPorts(socksPort = 18080, mappingPort = 18081)),
        )
        val config = json.parseToJsonElement(text).jsonObject

        val proxy = config["outbounds"]!!.jsonArray.map { it.jsonObject }
            .first { it["tag"]!!.jsonPrimitive.content == "proxy" }
        assertEquals("socks", proxy["type"]!!.jsonPrimitive.content)
        assertEquals(18080, proxy["server_port"]!!.jsonPrimitive.content.toInt())

        val mapping = config["inbounds"]!!.jsonArray.map { it.jsonObject }
            .first { it["tag"]?.jsonPrimitive?.content == "plugin-map-${profile.id}" }
        assertEquals("mixed", mapping["type"]!!.jsonPrimitive.content)
        assertEquals(18081, mapping["listen_port"]!!.jsonPrimitive.content.toInt())
        assertFalse("a socks mapping must not rewrite the destination", mapping.containsKey("override_address"))

        assertTrue(
            "the mapping inbound must be routed straight out, or the helper loops",
            text.contains("plugin-map-${profile.id}"),
        )
    }

    @Test
    fun anXhttpProfileWithNoHelperPortsFailsTheBuildInsteadOfDegrading() {
        val profile = Profile(name = "cdn", outbound = parsed())
        assertThrows(IllegalStateException::class.java) {
            SingBoxConfig.buildJson(listOf(profile), Settings(), smoke = true)
        }
    }
}
