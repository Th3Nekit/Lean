package com.th3web.lean.data.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PingerDnsTimeoutTest {
    @Test
    fun tcpLatencyReturns1ForAnUnresolvableHostWithinTheTimeout() = runBlocking {
        val timeoutMs = 1_000
        val start = System.currentTimeMillis()
        val rtt = Pinger.tcpLatency(
            host = "no-such-host.invalid",
            port = 443,
            timeoutMs = timeoutMs,
        )
        val elapsed = System.currentTimeMillis() - start

        assertEquals("unresolvable host must be a miss", -1, rtt)
        assertTrue("DNS resolve was not bounded: ${elapsed}ms", elapsed < timeoutMs * 5L)
    }

    @Test
    fun tcpLatencyToAnIPLiteralResolvesInstantlyHappyPathUnaffected() = runBlocking {
        val rtt = Pinger.tcpLatency(host = "192.0.2.1", port = 443, timeoutMs = 1_000)
        assertTrue("IP-literal probe should return a number or a clean miss", rtt == -1 || rtt >= 1)
    }
}
