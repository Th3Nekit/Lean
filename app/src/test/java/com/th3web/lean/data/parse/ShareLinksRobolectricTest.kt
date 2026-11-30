package com.th3web.lean.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.data.model.Outbound

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareLinksRobolectricTest {
    @Test
    fun parsesAVlessShareLinkViaRealAndroidUri() {
        val link = "vless://b831381d-6324-4d53-ad4f-8cda48b30811@1.2.3.4:443?security=tls&type=tcp#Test"

        val profile = ShareLinks.parse(link)

        assertNotNull("parse returned null — android.net.Uri likely not active", profile)
        assertEquals("Test", profile!!.name)
        val out = profile.outbound
        assertTrue("expected a VLESS outbound, got ${out::class.simpleName}", out is Outbound.Vless)
        out as Outbound.Vless
        assertEquals("1.2.3.4", out.server)
        assertEquals(443, out.serverPort)
        assertEquals("b831381d-6324-4d53-ad4f-8cda48b30811", out.uuid)
        assertEquals("tcp", out.network)
        assertNotNull("security=tls should produce TlsSettings", out.tls)
    }

    @Test
    fun parsesANaiveShareLinkAndKeepsTheTransportFromTheScheme() {
        val link = "naive+https://user:p%40ss@example.com:443?sni=www.example.com#Naive%20RU"

        val profile = ShareLinks.parse(link)

        assertNotNull(profile)
        val out = profile!!.outbound
        assertTrue("expected a Naive outbound, got ${out::class.simpleName}", out is Outbound.Naive)
        out as Outbound.Naive
        assertEquals("example.com", out.server)
        assertEquals(443, out.serverPort)
        assertEquals("https", out.proto)
        assertEquals("user", out.username)
        assertEquals("p@ss", out.password)
        assertEquals("www.example.com", out.sni)
    }

    @Test
    fun naiveQuicSchemeSurvivesARoundTrip() {
        val profile = ShareLinks.parse("naive+quic://u:p@example.com:8443#Q")
        assertNotNull(profile)
        assertEquals("quic", (profile!!.outbound as Outbound.Naive).proto)

        val reparsed = ShareLinks.parse(ShareLinks.toShareLink(profile)!!)
        assertNotNull(reparsed)
        val out = reparsed!!.outbound as Outbound.Naive
        assertEquals("quic", out.proto)
        assertEquals("example.com", out.server)
        assertEquals(8443, out.serverPort)
        assertEquals("u", out.username)
        assertEquals("p", out.password)
    }

    @Test
    fun parsesAMierusShareLinkDefaultingTheTransportToTCP() {
        val profile = ShareLinks.parse("mierus://alice:secret@10.0.0.1?profile=default&port=9000#Mieru")

        assertNotNull(profile)
        val out = profile!!.outbound
        assertTrue("expected a Mieru outbound, got ${out::class.simpleName}", out is Outbound.Mieru)
        out as Outbound.Mieru
        assertEquals("10.0.0.1", out.server)
        assertEquals(9000, out.serverPort)
        assertEquals("alice", out.username)
        assertEquals("secret", out.password)
        assertEquals("TCP", out.transport)
    }

    @Test
    fun mieruUdpTransportSurvivesARoundTrip() {
        val profile = ShareLinks.parse("mierus://a:b@10.0.0.1?profile=default&port=9000&protocol=UDP&mtu=1280#M")
        assertNotNull(profile)

        val exported = ShareLinks.toShareLink(profile!!)!!
        assertTrue("expected a mierus:// link, got $exported", exported.startsWith("mierus://"))

        val reparsed = ShareLinks.parse(exported)
        assertNotNull(reparsed)
        val out = reparsed!!.outbound as Outbound.Mieru
        assertEquals("UDP", out.transport)
        assertEquals(1280, out.mtu)
        assertEquals(9000, out.serverPort)
    }

    @Test
    fun olcrtcLinkParsesProviderTransportRoomAndKey() {
        val link = "olcrtc://wbstream?datachannel@room-01#" +
            "d823fa01cb3e0609b67322f7cf984c4ee2e4ce2e294936fc24ef38c9e59f4799" +
            "${'$'}RU / olc free sub / IPv6"

        val profile = ShareLinks.parse(link)
        assertNotNull(profile)
        val out = profile!!.outbound as Outbound.Olcrtc
        assertEquals("wbstream", out.provider)
        assertEquals("datachannel", out.transport)
        assertEquals("room-01", out.roomId)
        assertEquals(
            "d823fa01cb3e0609b67322f7cf984c4ee2e4ce2e294936fc24ef38c9e59f4799",
            out.key,
        )
        assertTrue(out.options.isEmpty())
        assertEquals("RU / olc free sub / IPv6", profile.name)
    }

    @Test
    fun olcrtcLinkCarriesTransportTuningAndRoundtrips() {
        val link = "olcrtc://jitsi?vp8channel<vp8-fps=60&vp8-batch=64>@" +
            "https://meet.example.org/lean-room#" +
            "d823fa01cb3e0609b67322f7cf984c4ee2e4ce2e294936fc24ef38c9e59f4799" +
            "${'$'}Frankfurt"

        val profile = ShareLinks.parse(link)
        assertNotNull(profile)
        val out = profile!!.outbound as Outbound.Olcrtc
        assertEquals("vp8channel", out.transport)
        assertEquals(mapOf("vp8-fps" to "60", "vp8-batch" to "64"), out.options)
        assertEquals("https://meet.example.org/lean-room", out.roomId)
        assertEquals("meet.example.org", out.server)

        val reparsed = ShareLinks.parse(ShareLinks.toShareLink(profile)!!)
        assertNotNull(reparsed)
        val again = reparsed!!.outbound as Outbound.Olcrtc
        assertEquals(out.roomId, again.roomId)
        assertEquals(out.key, again.key)
        assertEquals(out.options, again.options)
        assertEquals("Frankfurt", reparsed.name)
    }

    @Test
    fun olcrtcLinkWithoutAKeyIsRejected() {
        assertNull(ShareLinks.parse("olcrtc://jitsi?datachannel@room-01"))
        assertNull(ShareLinks.parse("olcrtc://?datachannel@room-01#abc"))
    }

    @Test
    fun hysteria2LinkSurvivesTheSlashAPanelPutsBetweenPortAndQuery() {
        val link = "hysteria2://7449d1d9-1111-2222-3333-444455556666@zh.example.com:8454/" +
            "?sni=zh.example.com&alpn=h3&insecure=1" +
            "#LTE PRO Hysteria2"

        val profile = ShareLinks.parse(link)
        assertNotNull(profile)
        val out = profile!!.outbound as Outbound.Hysteria2
        assertEquals("zh.example.com", out.server)
        assertEquals(8454, out.serverPort)
        assertEquals("7449d1d9-1111-2222-3333-444455556666", out.password)
        assertEquals("zh.example.com", out.tls?.serverName)
        assertEquals(listOf("h3"), out.tls?.alpn)
        assertEquals(true, out.tls?.insecure)
        assertEquals("LTE PRO Hysteria2", profile.name)
    }

    @Test
    fun hysteria2LineFromTheLivePanelKeepsItsNameAndSni() {
        val link = "hysteria2://7449d1d9-1111-2222-3333-444455556666@zh.example.com:8454/" +
            "?sni=zh.example.com" +
            "#%F0%9F%93%B1%20%F0%9F%87%B7%F0%9F%87%BA%20LTE%20PRO%20Hysteria2"

        val profile = ShareLinks.parse(link)
        assertNotNull(profile)
        val out = profile!!.outbound as Outbound.Hysteria2
        assertEquals("zh.example.com", out.server)
        assertEquals(8454, out.serverPort)
        assertEquals("7449d1d9-1111-2222-3333-444455556666", out.password)
        assertEquals("zh.example.com", out.tls?.serverName)
        assertTrue("name fell back to the host: '${profile.name}'", profile.name != out.server)
        assertTrue(profile.name.endsWith("LTE PRO Hysteria2"))
    }

    @Test
    fun hysteria2LinesDifferingOnlyByPortStayTwoServers() {
        val body = listOf(
            "hysteria2://7449d1d9-1111-2222-3333-444455556666@zh.example.com:8454/" +
                "?sni=zh.example.com#%F0%9F%87%B7%F0%9F%87%BA%20LTE%20PRO%20Hysteria2",
            "hysteria2://7449d1d9-1111-2222-3333-444455556666@zh.example.com:8455/" +
                "?sni=zh.example.com#%F0%9F%87%A9%F0%9F%87%AA%20LTE%20PRO%20Hysteria2",
        ).joinToString("\n")

        val profiles = ShareLinks.parseMany(body)
        assertEquals(2, profiles.size)
        assertEquals(listOf(8454, 8455), profiles.map { (it.outbound as Outbound.Hysteria2).serverPort })
        assertTrue(profiles.none { it.name == it.outbound.server })
    }

    @Test
    fun hysteria2LinkKeepsItsPortWithABareTrailingSlash() {
        val profile = ShareLinks.parse("hysteria2://secret@example.org:8454/#Node")
        assertNotNull(profile)
        val out = profile!!.outbound as Outbound.Hysteria2
        assertEquals(8454, out.serverPort)
        assertEquals("Node", profile.name)
    }
}
