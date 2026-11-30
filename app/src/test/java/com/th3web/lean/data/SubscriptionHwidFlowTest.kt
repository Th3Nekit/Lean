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
import com.th3web.lean.data.net.SubscriptionHwidRequired

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubscriptionHwidFlowTest {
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

    private val placeholder =
        "vless://00000000-0000-0000-0000-000000000000@0.0.0.0:443?type=tcp#App%20not%20supported"

    private val realList = (1..3).joinToString("\n") { i ->
        "vless://%08d-1111-1111-1111-111111111111@host$i.example.com:443?type=tcp#Node$i".format(i)
    }

    @Test
    fun aPlaceholderServerIsAHWIDRefusalAndTheRetryLoadsTheRealList() = runBlocking {
        val repo = repo()
        repeat(2) { server.enqueue(MockResponse().setBody(placeholder)) }

        val added = repo.addSubscription("Lean", server.url("/sub").toString())

        assertTrue("got ${added.exceptionOrNull()}", added.exceptionOrNull() is SubscriptionHwidRequired)
        val retry = repo.hwidFailures.value.values.single()

        server.enqueue(MockResponse().setBody(realList))
        val retried = repo.retryHwidFailure(retry)

        assertEquals(3, retried.getOrThrow())
        assertTrue("a success clears the card", repo.hwidFailures.value.isEmpty())
    }

    @Test
    fun anEmptyAnswerFlaggedByThePanelsHeaderIsAHWIDRefusalToo() = runBlocking {
        val repo = repo()
        repeat(2) {
            server.enqueue(MockResponse().setBody("").setHeader("x-hwid-not-supported", "true"))
        }

        val added = repo.addSubscription("Lean", server.url("/sub").toString())

        assertTrue("got ${added.exceptionOrNull()}", added.exceptionOrNull() is SubscriptionHwidRequired)
        assertEquals(1, repo.hwidFailures.value.size)
    }

    @Test
    fun anEmptyAnswerWithoutTheHeaderStaysAnOrdinaryFailure() = runBlocking {
        val repo = repo()
        repeat(2) { server.enqueue(MockResponse().setBody("")) }

        val added = repo.addSubscription("Lean", server.url("/sub").toString())

        assertTrue(added.isFailure)
        assertTrue(added.exceptionOrNull() !is SubscriptionHwidRequired)
        assertTrue(repo.hwidFailures.value.isEmpty())
    }
}
