package com.th3web.lean.data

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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.th3web.lean.data.net.Http

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubscriptionShrinkRetryTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        Http.hwid = ""
        Http.sendHwid = false
        Http.userAgent = "Lean/test"
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun repo() = ProfileRepository(RuntimeEnvironment.getApplication())

    private fun links(count: Int) = (1..count).joinToString("\n") { i ->
        val uuid = "%08d-1111-1111-1111-111111111111".format(i)
        "vless://$uuid@host$i.example.com:443?type=tcp#Node$i"
    }

    @Test
    fun refreshThatCollapsesTo1ServerRetriesAndRecoversTheFullList() = runBlocking {
        val repo = repo()
        val url = server.url("/sub").toString()

        server.enqueue(MockResponse().setResponseCode(200).setBody(links(20)))
        val seeded = repo.addSubscription("Test", url)
        assertEquals(20, seeded.getOrThrow())
        val subId = repo.state.value.subscriptions.single().id

        server.enqueue(MockResponse().setResponseCode(200).setBody(links(1)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(links(20)))

        val updated = repo.updateSubscription(subId)

        assertTrue(updated.isSuccess)
        assertEquals(20, updated.getOrThrow())
        assertEquals(20, repo.state.value.profiles.count { it.subscriptionId == subId })
        assertEquals(3, server.requestCount)
    }

    @Test
    fun aMildLegitimateTrimDoesNotTriggerARetry() = runBlocking {
        val repo = repo()
        val url = server.url("/sub").toString()

        server.enqueue(MockResponse().setResponseCode(200).setBody(links(20)))
        repo.addSubscription("Test", url)
        val subId = repo.state.value.subscriptions.single().id

        server.enqueue(MockResponse().setResponseCode(200).setBody(links(15)))

        val updated = repo.updateSubscription(subId)

        assertTrue(updated.isSuccess)
        assertEquals(15, updated.getOrThrow())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun aBrandNewSubscriptionWithFewServersIsAcceptedWithoutASpuriousRetry() = runBlocking {
        val repo = repo()
        val url = server.url("/sub").toString()

        server.enqueue(MockResponse().setResponseCode(200).setBody(links(1)))
        val result = repo.addSubscription("Test", url)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow())
        assertEquals(1, server.requestCount)
    }
}
