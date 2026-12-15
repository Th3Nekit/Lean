package com.th3web.lean.core

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalResolverTest {
    @Test
    fun isFakeIpAddressMatchesIpv4AndIpv6FakeIpRangesOnly() {
        assertTrue(isFakeIpAddress(InetAddress.getByName("198.18.0.6")))
        assertTrue(isFakeIpAddress(InetAddress.getByName("198.19.255.254")))
        assertTrue(isFakeIpAddress(InetAddress.getByName("fc00::1")))
        assertTrue(isFakeIpAddress(InetAddress.getByName("fc00:3fff::1")))
        assertFalse(isFakeIpAddress(InetAddress.getByName("198.17.255.254")))
        assertFalse(isFakeIpAddress(InetAddress.getByName("198.20.0.1")))
        assertFalse(isFakeIpAddress(InetAddress.getByName("109.65.13.80")))
        assertFalse(isFakeIpAddress(InetAddress.getByName("fd00::1")))
        assertFalse(isFakeIpAddress(InetAddress.getByName("2001:4860:4860::8888")))
    }
    @Test
    fun cancelInterruptsLookupAndSuppressesALateNativeCallback() {
        var interrupts = 0
        var reports = 0
        val completion = DnsLookupCompletion { interrupts++ }

        completion.cancel()
        val reported = completion.report { reports++ }
        completion.cancel()

        assertEquals(1, interrupts)
        assertEquals(0, reports)
        assertFalse(reported)
    }

    @Test
    fun completedLookupSuppressesALateCancellation() {
        var interrupts = 0
        var reports = 0
        val completion = DnsLookupCompletion { interrupts++ }

        assertTrue(completion.report { reports++ })
        completion.cancel()

        assertEquals(1, reports)
        assertEquals(0, interrupts)
    }

    @Test
    fun aLastresortFailureCannotAnswerAnAlreadyAnsweredLookup() {
        var answers = 0
        var failures = 0
        val completion = DnsLookupCompletion { }

        completion.report { answers++ }
        val late = completion.report { failures++ }

        assertEquals(1, answers)
        assertEquals(0, failures)
        assertFalse("the second report must be refused outright", late)
    }

    @Test
    fun rawDnsAnswerHasFakeIpDetectsFakeIpv4AndIpv6Only() {
        fun buildDnsResponse(type: Int, rdata: ByteArray): ByteArray {
            val header = byteArrayOf(
                0x12, 0x34, 0x81.toByte(), 0x80.toByte(),
                0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00,
            )
            val qname = byteArrayOf(4, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(), 0)
            val question = qname + byteArrayOf(0x00, type.toByte(), 0x00, 0x01)
            val answer = byteArrayOf(
                0xC0.toByte(), 0x0C,
                0x00, type.toByte(),
                0x00, 0x01,
                0x00, 0x00, 0x00, 0x3C,
                0x00, rdata.size.toByte(),
            ) + rdata
            return header + question + answer
        }

        assertTrue(rawDnsAnswerHasFakeIp(buildDnsResponse(1, InetAddress.getByName("198.18.0.4").address)))
        assertTrue(rawDnsAnswerHasFakeIp(buildDnsResponse(1, InetAddress.getByName("198.19.255.254").address)))
        assertTrue(rawDnsAnswerHasFakeIp(buildDnsResponse(28, InetAddress.getByName("fc00::4").address)))
        assertFalse(rawDnsAnswerHasFakeIp(buildDnsResponse(1, InetAddress.getByName("109.65.13.80").address)))
        assertFalse(rawDnsAnswerHasFakeIp(buildDnsResponse(28, InetAddress.getByName("2001:4860:4860::8888").address)))
        assertFalse(rawDnsAnswerHasFakeIp(byteArrayOf()))
        assertFalse(rawDnsAnswerHasFakeIp(byteArrayOf(0, 1, 2, 3)))
    }
}
