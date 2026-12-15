package com.th3web.lean.data.net

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SustainedCheckTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { server.shutdown() }

    private fun url() = server.url("/__down").toString()

    @Test
    fun fullPayloadIsSurvived() = runBlocking {
        val target = 8 * 1024
        server.enqueue(MockResponse().setBody("x".repeat(target)))
        val r = ConnectionChecker.sustainedCheck(url(), targetBytes = target, timeoutMs = 5_000)
        assertTrue("got $r", r is ConnectionChecker.SustainedResult.Survived)
        assertEquals(target, (r as ConnectionChecker.SustainedResult.Survived).bytes)
    }

    @Test
    fun aBodyCutShortBeforeTheTargetIsTorn() = runBlocking {
        val target = 64 * 1024
        server.enqueue(MockResponse().setBody("x".repeat(4 * 1024)))
        val r = ConnectionChecker.sustainedCheck(url(), targetBytes = target, timeoutMs = 5_000)
        assertTrue("got $r", r is ConnectionChecker.SustainedResult.Torn)
        assertEquals(4 * 1024, (r as ConnectionChecker.SustainedResult.Torn).bytes)
    }

    @Test
    fun aNon2xxResponseIsFailed() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))
        val r = ConnectionChecker.sustainedCheck(url(), targetBytes = 8 * 1024, timeoutMs = 5_000)
        assertEquals(ConnectionChecker.SustainedResult.Failed, r)
    }

    @Test
    fun probeUrlsDeduplicatesPrimaryAndIncludesDistinctFallbacks() {
        val urls = ConnectionChecker.probeUrls("https://www.gstatic.com/generate_204")

        assertEquals("https://www.gstatic.com/generate_204", urls.first())
        assertEquals(urls.distinct(), urls)
        assertTrue(urls.size >= 3)
    }

    @Test
    fun checkAnyFallsBackWhenPrimaryEndpointFails() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(204))

        val result = ConnectionChecker.checkAny(
            primaryUrl = server.url("/primary").toString(),
            timeoutMs = 3_000,
            urls = listOf(server.url("/primary").toString(), server.url("/backup").toString()),
        )

        assertTrue("expected Ok, got $result", result is ConnectionChecker.CheckResult.Ok)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun checkAnyReturnsNoInternetWhenAllEndpointsFail() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(403))

        val result = ConnectionChecker.checkAny(
            primaryUrl = server.url("/a").toString(),
            timeoutMs = 3_000,
            urls = listOf(server.url("/a").toString(), server.url("/b").toString()),
        )

        assertEquals(ConnectionChecker.CheckResult.NoInternet, result)
    }
}
