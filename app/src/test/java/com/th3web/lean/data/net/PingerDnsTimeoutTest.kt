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

    @Test
    fun blockingUninterruptibleResolverStillReturnsWithinTimeout() = runBlocking {
        val gate = java.util.concurrent.CountDownLatch(1)
        val timeoutMs = 200
        val start = System.currentTimeMillis()
        val rtt = try {
            Pinger.tcpLatency(
                host = "slow-dns.invalid",
                port = 443,
                timeoutMs = timeoutMs,
                resolve = {
                    val deadline = System.nanoTime() + 3_000_000_000L
                    while (gate.count > 0 && System.nanoTime() < deadline) {
                        try {
                            gate.await(100, java.util.concurrent.TimeUnit.MILLISECONDS)
                        } catch (_: InterruptedException) {
                        }
                    }
                    java.net.InetAddress.getByName("192.0.2.1")
                },
            )
        } finally {
            gate.countDown()
        }
        val elapsed = System.currentTimeMillis() - start

        assertEquals(-1, rtt)
        assertTrue("blocking DNS took ${elapsed}ms", elapsed < 1_000L)
    }
}
