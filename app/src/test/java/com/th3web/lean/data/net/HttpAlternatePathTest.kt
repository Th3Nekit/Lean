package com.th3web.lean.data.net

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpAlternatePathTest {
    private class StubConnection(
        url: URL,
        private val code: Int,
        private val payload: String,
        private val failWith: Throwable? = null,
    ) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int {
            failWith?.let { throw it }
            return code
        }

        override fun getInputStream(): InputStream = ByteArrayInputStream(payload.toByteArray())

        override fun getErrorStream(): InputStream? =
            if (code >= 400) ByteArrayInputStream(payload.toByteArray()) else null

        override fun getHeaderFields(): MutableMap<String, MutableList<String>> = mutableMapOf()
    }

    @Test
    fun fallsBackToAlternateOpenerWhenPrimaryPathFails() {
        val alternateCalls = AtomicInteger(0)
        val result = Http.fetchWithAlternatePath(
            url = "https://sub.example.test/api",
            userAgentOverride = "Lean/test",
            primaryOpener = { url -> StubConnection(url, 200, "", failWith = IOException("tunnel dead")) },
            alternateOpener = { url ->
                alternateCalls.incrementAndGet()
                StubConnection(url, 200, "vless://ok")
            },
        )

        assertTrue("fallback failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals("vless://ok", result.getOrThrow().body)
        assertEquals(1, alternateCalls.get())
    }

    @Test
    fun doesNotRetryAlternatePathWhenServerRejectsHwid() {
        val alternateCalls = AtomicInteger(0)
        val result = Http.fetchWithAlternatePath(
            url = "https://sub.example.test/api",
            userAgentOverride = "Lean/test",
            primaryOpener = { url -> StubConnection(url, 403, "device limit reached hwid required") },
            alternateOpener = { url ->
                alternateCalls.incrementAndGet()
                StubConnection(url, 200, "vless://should-not-run")
            },
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SubscriptionHwidRequired)
        assertEquals(0, alternateCalls.get())
    }
}
