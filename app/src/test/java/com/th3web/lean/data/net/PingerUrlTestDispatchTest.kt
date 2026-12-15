package com.th3web.lean.data.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import com.th3web.lean.data.model.Outbound

class PingerUrlTestDispatchTest {
    private val outbound = Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "u")

    @Test
    fun uRLTESTProtocolCallsTheInjectedProbeAndReturnsItsResult() = runBlocking {
        val ms = Pinger.measure(
            host = "v.example.com", port = 443, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            outbound = outbound,
            urlTestProbe = { o, url, _ -> if (o === outbound && url == "https://example.com/generate_204") 123 else -1 },
        )
        assertEquals(123, ms)
    }

    @Test
    fun uRLTESTProtocolIsCaseinsensitiveLikeEveryOtherProtocol() = runBlocking {
        val ms = Pinger.measure(
            host = "v.example.com", port = 443, protocol = "urltest",
            pingUrl = "https://example.com/generate_204",
            outbound = outbound,
            urlTestProbe = { _, _, _ -> 77 },
        )
        assertEquals(77, ms)
    }

    @Test
    fun aProbeThatCouldNotRunFallsBackInsteadOfReportingAMiss() = runBlocking {
        val ms = Pinger.measure(
            host = "203.0.113.1", port = 443, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            timeoutMs = 200,
            outbound = outbound,
            urlTestProbe = { _, _, _ -> null },
        )
        assertEquals(-1, ms)
    }

    @Test
    fun aNegativeFromTheProbeIsAREALMissAndIsKept() = runBlocking {
        val ms = Pinger.measure(
            host = "203.0.113.1", port = 443, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            timeoutMs = 200,
            outbound = outbound,
            urlTestProbe = { _, _, _ -> -1 },
        )
        assertEquals(-1, ms)
    }

    @Test
    fun uRLTESTWithNoOutboundWiredFallsBackToATCPstyleMissNotACrash() = runBlocking {
        val ms = Pinger.measure(
            host = "203.0.113.1", port = 443, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            timeoutMs = 200,
        )
        assertEquals(-1, ms)
    }

    @Test
    fun uRLTESTNeverCallsTheProbeForWireGuardAndFallsBackToTheRawProbe() = runBlocking {
        val wg = Outbound.WireGuard(
            server = "203.0.113.1", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
        )
        var called = false
        val ms = Pinger.measure(
            host = wg.server, port = wg.serverPort, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            timeoutMs = 200,
            udpService = Pinger.isUdpService(wg),
            outbound = wg,
            urlTestProbe = { _, _, _ -> called = true; 42 },
        )
        assertEquals("the URL Test probe must not be used for WireGuard", false, called)
        assertEquals(-1, ms)
    }

    @Test
    fun supportsUrlTestExcludesOnlyWireGuard() {
        assertEquals(true, Pinger.supportsUrlTest(outbound))
        assertEquals(
            false,
            Pinger.supportsUrlTest(
                Outbound.WireGuard(
                    server = "w.example.com", serverPort = 51820,
                    privateKey = "p", peerPublicKey = "k", localAddresses = listOf("10.0.0.2/32"),
                ),
            ),
        )
    }

    @Test
    fun uRLTESTWithABlankPingUrlFallsBackInsteadOfCallingTheProbe() = runBlocking {
        var called = false
        val ms = Pinger.measure(
            host = "203.0.113.1", port = 443, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "",
            timeoutMs = 200,
            outbound = outbound,
            urlTestProbe = { _, _, _ -> called = true; 999 },
        )
        assertEquals(false, called)
        assertEquals(-1, ms)
    }

    @Test
    fun wireGuardUnderUrlTestUsesDirectProbeWithoutSubstitutionWarning() = runBlocking {
        PingState.beginSweep()
        val wg = Outbound.WireGuard(
            server = "203.0.113.1", serverPort = 51820,
            privateKey = "priv", peerPublicKey = "pub", localAddresses = listOf("10.0.0.2/32"),
        )
        val ms = Pinger.measure(
            host = wg.server, port = wg.serverPort, protocol = Pinger.URL_TEST_PROTOCOL,
            pingUrl = "https://example.com/generate_204",
            timeoutMs = 200,
            udpService = Pinger.isUdpService(wg),
            outbound = wg,
            resolve = { throw ProbeRouteLost() },
            urlTestProbe = { _, _, _ -> 42 },
        )
        assertEquals(Pinger.NOT_MEASURED, ms)
        assertEquals(0, PingState.substituted.value)
        PingState.clear()
    }
}
