package com.th3web.lean.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.data.model.Outbound

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyConfigFilesRobolectricTest {
    @Test
    fun mierusLinkYieldsOneProfilePerPortBinding() {
        val link = "mierus://baozi:manlianpenfen@1.2.3.4?handshake-mode=HANDSHAKE_NO_WAIT" +
            "&mtu=1400&multiplexing=MULTIPLEXING_HIGH" +
            "&port=6666&port=9998-9999&port=6489&port=4896" +
            "&profile=default&protocol=TCP&protocol=TCP&protocol=UDP&protocol=UDP"

        val profiles = ShareLinks.parseAll(link)

        assertEquals(4, profiles.size)
        val outbounds = profiles.map { it.outbound as Outbound.Mieru }
        assertEquals(listOf(6666, 9998, 6489, 4896), outbounds.map { it.serverPort })
        assertEquals(listOf("TCP", "TCP", "UDP", "UDP"), outbounds.map { it.transport })
        outbounds.forEach {
            assertEquals("1.2.3.4", it.server)
            assertEquals("baozi", it.username)
            assertEquals("manlianpenfen", it.password)
            assertEquals(1400, it.mtu)
        }
    }

    @Test
    fun mierusPortRangeTakesTheFirstPort() {
        val profiles = ShareLinks.parseAll("mierus://u:p@example.com?profile=x&port=2012-2022&protocol=TCP")
        assertEquals(1, profiles.size)
        assertEquals(2012, (profiles[0].outbound as Outbound.Mieru).serverPort)
    }

    @Test
    fun mieruProtobufLinkDecodesToItsEndpoints() {
        val link = "mieru://CpsBCgdkZWZhdWx0ElgKBWJhb3ppEg1tYW5saWFucGVuZmVuGkA0MGFiYWM0MGY1" +
            "OWRhNTVkYWQ2YTk5ODMxYTUxMTY1MjJmYmM4MGUzODViYjFhYjE0ZGM1MmRiMzY4ZjczOGE0Gi8SCWxvY2Fs" +
            "aG9zdBoFCIo0EAIaDRACGgk5OTk5LTk5OTkaBQjZMhABGgUIoCYQASD4CioCCAQSB2RlZmF1bHQYnUYguAgw" +
            "BTgA"

        val profiles = ShareLinks.parseAll(link)

        assertEquals(4, profiles.size)
        val outbounds = profiles.map { it.outbound as Outbound.Mieru }
        outbounds.forEach {
            assertEquals("localhost", it.server)
            assertEquals("baozi", it.username)
            assertEquals("manlianpenfen", it.password)
        }
        assertEquals(listOf(6666, 9999, 6489, 4896), outbounds.map { it.serverPort })
        assertEquals(1400, outbounds[0].mtu)
        assertEquals(listOf("TCP", "TCP", "UDP", "UDP"), outbounds.map { it.transport })
    }

    @Test
    fun malformedMieruProtobufLinkYieldsNothing() {
        assertTrue(ShareLinks.parseAll("mieru://not-base64-at-all!!").isEmpty())
    }

    @Test
    fun mieruClientJsonFansOutProfilesServersAndPortBindings() {
        val text = """
            {
              "profiles": [{
                "profileName": "default",
                "user": { "name": "alice", "password": "secret" },
                "servers": [{
                  "ipAddress": "12.34.56.78",
                  "domainName": "",
                  "portBindings": [
                    { "portRange": "2012-2022", "protocol": "TCP" },
                    { "port": 2027, "protocol": "UDP" }
                  ]
                }],
                "mtu": 1380
              }],
              "activeProfile": "default",
              "socks5Port": 1080
            }
        """.trimIndent()

        val profiles = ProxyConfigFiles.parse(text)

        assertEquals(2, profiles.size)
        val outbounds = profiles.map { it.outbound as Outbound.Mieru }
        assertEquals(listOf(2012, 2027), outbounds.map { it.serverPort })
        assertEquals(listOf("TCP", "UDP"), outbounds.map { it.transport })
        assertEquals("alice", outbounds[0].username)
        assertEquals(1380, outbounds[0].mtu)
    }

    @Test
    fun mieruJsonPrefersTheDomainNameOverTheIp() {
        val text = """
            {"profiles":[{"profileName":"p","user":{"name":"u","password":"p"},
             "servers":[{"ipAddress":"1.2.3.4","domainName":"real.example.com",
             "portBindings":[{"port":443,"protocol":"TCP"}]}]}],"activeProfile":"p"}
        """.trimIndent()

        val out = ProxyConfigFiles.parse(text).single().outbound as Outbound.Mieru

        assertEquals("real.example.com", out.server)
    }

    @Test
    fun naiveJsonSplitsThePinnedIpFromTheSniHost() {
        val text = """
            {
              "listen": "socks://127.0.0.1:1080",
              "proxy": "https://user:pa%40ss@sni.example.com:443",
              "host-resolver-rules": "MAP sni.example.com 1.2.3.4",
              "extra-headers": "User-Agent: Mozilla/5.0",
              "insecure-concurrency": 2
            }
        """.trimIndent()

        val out = ProxyConfigFiles.parse(text).single().outbound as Outbound.Naive

        assertEquals("1.2.3.4", out.server)
        assertEquals("sni.example.com", out.sni)
        assertEquals(443, out.serverPort)
        assertEquals("https", out.proto)
        assertEquals("user", out.username)
        assertEquals("pa@ss", out.password)
        assertEquals(2, out.insecureConcurrency)
    }

    @Test
    fun naiveJsonWithoutResolverRulesUsesTheProxyHostDirectly() {
        val text = """{"listen":"socks://127.0.0.1:1080","proxy":"quic://u:p@example.com:8443"}"""

        val out = ProxyConfigFiles.parse(text).single().outbound as Outbound.Naive

        assertEquals("example.com", out.server)
        assertEquals("", out.sni)
        assertEquals("quic", out.proto)
        assertEquals(8443, out.serverPort)
    }

    @Test
    fun mihomoYamlMieruProxiesImport() {
        val text = """
            proxies:
              - name: server1
                type: mieru
                server: 12.34.56.78
                port-range: 2012-2022
                transport: TCP
                udp: true
                username: ducaiguozei
                password: xijinping
                multiplexing: MULTIPLEXING_HIGH
              - name: server2
                type: mieru
                server: 12.34.56.78
                port: 2027
                transport: UDP
                username: ducaiguozei
                password: xijinping
        """.trimIndent()

        val profiles = ProxyConfigFiles.parse(text)

        assertEquals(2, profiles.size)
        assertEquals(listOf("server1", "server2"), profiles.map { it.name })
        val outbounds = profiles.map { it.outbound as Outbound.Mieru }
        assertEquals(listOf(2012, 2027), outbounds.map { it.serverPort })
        assertEquals(listOf("TCP", "UDP"), outbounds.map { it.transport })
        assertEquals("ducaiguozei", outbounds[0].username)
    }

    @Test
    fun mihomoYamlFlowStyleEntriesImport() {
        val text = """
            proxies:
              - {name: flow, type: mieru, server: 1.2.3.4, port: 9000, transport: TCP, username: u, password: p}
            rules:
              - MATCH,DIRECT
        """.trimIndent()

        val profiles = ProxyConfigFiles.parse(text)

        assertEquals(1, profiles.size)
        val out = profiles.single().outbound as Outbound.Mieru
        assertEquals("1.2.3.4", out.server)
        assertEquals(9000, out.serverPort)
        assertEquals("flow", profiles.single().name)
    }

    @Test
    fun mihomoYamlKeepsEveryProxyTypeAsItself() {
        val text = """
            proxies:
              - name: ss
                type: ss
                server: 1.2.3.4
                port: 8388
                cipher: aes-256-gcm
                password: p
              - name: m
                type: mieru
                server: 5.6.7.8
                port: 9000
                transport: TCP
                username: u
                password: p
        """.trimIndent()

        val profiles = ProxyConfigFiles.parse(text)

        assertEquals(2, profiles.size)
        val ss = profiles[0].outbound as Outbound.Shadowsocks
        assertEquals("1.2.3.4", ss.server)
        assertEquals("aes-256-gcm", ss.method)
        val mieru = profiles[1].outbound as Outbound.Mieru
        assertEquals("5.6.7.8", mieru.server)
        assertEquals(9000, mieru.serverPort)
    }

    @Test
    fun singboxStyleConfigImportsItsMieruAndNaiveOutbounds() {
        val text = """
            {
              "inbounds": [
                { "type": "mixed", "tag": "mixed-in", "listen": "127.0.0.1", "listen_port": 2080 }
              ],
              "outbounds": [
                { "type": "selector", "tag": "LeanVPN", "outbounds": ["mieru-de", "naive-de"], "default": "mieru-de" },
                { "type": "mieru", "tag": "mieru-de", "server": "203.0.113.10", "server_port": 2027,
                  "username": "u1", "password": "p1", "transport": "TCP" },
                { "type": "naive", "tag": "naive-de", "server": "sub.example.com", "server_port": 8443,
                  "username": "u2", "password": "p2",
                  "tls": { "enabled": true, "server_name": "sub.example.com" } },
                { "type": "direct", "tag": "direct" }
              ],
              "route": { "final": "LeanVPN" }
            }
        """.trimIndent()

        val profiles = ProxyConfigFiles.parse(text)

        assertEquals(2, profiles.size)
        assertEquals(listOf("mieru-de", "naive-de"), profiles.map { it.name })

        val mieru = profiles[0].outbound as Outbound.Mieru
        assertEquals("203.0.113.10", mieru.server)
        assertEquals(2027, mieru.serverPort)
        assertEquals("TCP", mieru.transport)
        assertEquals("u1", mieru.username)
        assertEquals("p1", mieru.password)

        val naive = profiles[1].outbound as Outbound.Naive
        assertEquals("sub.example.com", naive.server)
        assertEquals(8443, naive.serverPort)
        assertEquals("https", naive.proto)
        assertEquals("u2", naive.username)
        assertEquals("", naive.sni)
    }

    @Test
    fun singboxNaiveKeepsAnSniThatDiffersFromTheAddress() {
        val text = """
            {"outbounds":[{"type":"naive","tag":"n","server":"1.2.3.4","server_port":443,
             "username":"u","password":"p","tls":{"server_name":"front.example.com"}}]}
        """.trimIndent()

        val out = ProxyConfigFiles.parse(text).single().outbound as Outbound.Naive

        assertEquals("1.2.3.4", out.server)
        assertEquals("front.example.com", out.sni)
    }

    @Test
    fun clashYamlImportsTheOrdinaryProtocols() {
        val text = """
            proxies:
              - name: "DE Reality"
                type: vless
                server: de.example.com
                port: 443
                uuid: b831381d-6324-4d53-ad4f-8cda48b30811
                flow: xtls-rprx-vision
                tls: true
                servername: www.microsoft.com
                client-fingerprint: chrome
                reality-opts:
                  public-key: xh4pOJ0DHCE8mVJhSUxCUXjBTLZ3TbQOxTFXSyGoLg
                  short-id: 6ba85179e30d4fc2
              - name: "WS node"
                type: trojan
                server: tr.example.com
                port: 8443
                password: sekret
                network: ws
                sni: cdn.example.com
                skip-cert-verify: true
                ws-opts:
                  path: /ws
                  headers:
                    Host: cdn.example.com
              - name: "SS node"
                type: ss
                server: ss.example.com
                port: 8388
                cipher: aes-256-gcm
                password: ssword
            rules:
              - MATCH,DIRECT
        """.trimIndent()

        val out = ProxyConfigFiles.parse(text)
        assertEquals(3, out.size)

        val vless = out[0].outbound as Outbound.Vless
        assertEquals("DE Reality", out[0].name)
        assertEquals("de.example.com", vless.server)
        assertEquals(443, vless.serverPort)
        assertEquals("xtls-rprx-vision", vless.flow)
        assertEquals("www.microsoft.com", vless.tls?.serverName)
        assertEquals("chrome", vless.tls?.utlsFingerprint)
        assertEquals("xh4pOJ0DHCE8mVJhSUxCUXjBTLZ3TbQOxTFXSyGoLg", vless.tls?.reality?.publicKey)
        assertEquals("6ba85179e30d4fc2", vless.tls?.reality?.shortId)

        val trojan = out[1].outbound as Outbound.Trojan
        assertEquals("sekret", trojan.password)
        assertEquals("ws", trojan.network)
        assertEquals("/ws", trojan.transport?.path)
        assertEquals("cdn.example.com", trojan.transport?.host)
        assertEquals(true, trojan.tls?.insecure)

        val ss = out[2].outbound as Outbound.Shadowsocks
        assertEquals("aes-256-gcm", ss.method)
        assertEquals("ssword", ss.password)
    }

    @Test
    fun unrelatedJsonYieldsNothing() {
        assertTrue(ProxyConfigFiles.parse("""{"outbounds":[{"type":"vless"}]}""").isEmpty())
        assertTrue(ProxyConfigFiles.parse("""{"hello":"world"}""").isEmpty())
    }
}
