package com.th3web.lean.data.net

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HttpRedirectTest {
    private lateinit var origin: MockWebServer
    private lateinit var target: MockWebServer

    @Before
    fun setUp() {
        origin = MockWebServer().apply { start() }
        target = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        origin.shutdown()
        target.shutdown()
    }

    @Test
    fun getFullFollows301ToADifferentOriginAndResendsHeaders() = runBlocking {
        Http.hwid = "HWID-TEST-123"
        Http.sendHwid = true
        Http.userAgent = "Lean/test"

        val finalBody = "[{\"ok\":true}]"
        origin.enqueue(
            MockResponse()
                .setResponseCode(301)
                .setHeader("Location", target.url("/sub").toString()),
        )
        target.enqueue(MockResponse().setResponseCode(200).setBody(finalBody))

        val result = Http.getFull(origin.url("/sub").toString())

        assertTrue("getFull should succeed after following the redirect: $result", result.isSuccess)
        assertEquals(finalBody, result.getOrNull()?.body)

        assertEquals(1, origin.requestCount)
        assertEquals(1, target.requestCount)

        val firstHop = origin.takeRequest()
        val followed = target.takeRequest()
        for (header in listOf("User-Agent", "x-hwid")) {
            assertNotNull("$header must be sent on hop 1", firstHop.getHeader(header))
            assertNotNull("$header must be RE-SENT on the followed hop", followed.getHeader(header))
            assertTrue("$header must not be empty on the followed hop", followed.getHeader(header)!!.isNotEmpty())
        }
        assertEquals("LEAN", followed.getHeader("x-client"))
    }

    @Test
    fun identityHeadersDoNotFollowARedirectToAnotherHost() = runBlocking {
        Http.hwid = "HWID-TEST-123"
        Http.sendHwid = true
        Http.userAgent = "Lean/test"

        val start = origin.url("/sub").toString()
        val otherHost = if (start.contains("localhost")) "127.0.0.1" else "localhost"
        origin.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "http://$otherHost:${target.port}/sub"),
        )
        target.enqueue(MockResponse().setResponseCode(200).setBody("body"))

        val result = Http.getFull(start)

        assertTrue("the redirect must still be followed: $result", result.isSuccess)
        origin.takeRequest()
        val followed = target.takeRequest()
        assertNull(
            "a hardware id must not be handed to a host the user never named",
            followed.getHeader("x-hwid"),
        )
        assertNull(followed.getHeader("x-device-model"))
        assertEquals("LEAN", followed.getHeader("x-client"))
        assertNotNull(followed.getHeader("User-Agent"))
    }

    @Test
    fun getFullHappyPathWithNoRedirectFetchesBodyDirectly() = runBlocking {
        Http.hwid = ""
        Http.sendHwid = false
        Http.userAgent = "Lean/test"
        val body = "plain-body"
        origin.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val result = Http.getFull(origin.url("/sub").toString())

        assertTrue(result.isSuccess)
        assertEquals(body, result.getOrNull()?.body)
        assertEquals(1, origin.requestCount)
    }
}
