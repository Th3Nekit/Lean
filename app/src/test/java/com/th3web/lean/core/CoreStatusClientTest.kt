package com.th3web.lean.core

import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.core.engine.NekoBox
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

class CoreStatusClientTest {
    @Test
    fun failureTailKeepsOnlyNewestSanitizedNativeLines() {
        val file = Files.createTempFile("lean-native-log", ".log").toFile()
        file.writeText(
            (0..9).joinToString("\n") { "$it token=secret-$it" },
        )

        val lines = NativeLogTail(file).readLastLines(3)

        assertEquals(listOf("7 token=<redacted>", "8 token=<redacted>", "9 token=<redacted>"), lines)
    }

    @Test
    fun nativeLogTailStartAtEndSkipsPreexistingHistoryAndReadsOnlyNewLines() {
        val file = Files.createTempFile("lean-native-log-end", ".log").toFile()
        file.writeText((1..2_000).joinToString("\n", postfix = "\n") { "old error line $it" })

        val tail = NativeLogTail(file, startAtEnd = true)
        assertEquals(emptyList<String>(), tail.readNewLines())

        file.appendText("fresh line token=abc123\nsecond line\n")
        assertEquals(listOf("fresh line token=<redacted>", "second line"), tail.readNewLines())
        assertEquals(emptyList<String>(), tail.readNewLines())
    }

    @Test
    fun closeDoesNotWaitForBlockedUrlTestProbe() = runBlocking {
        val probeEntered = CountDownLatch(1)
        val releaseProbe = CountDownLatch(1)
        val box = object : NekoBox by IdleBox {
            override fun urlTest(url: String, timeoutMs: Int): Int {
                probeEntered.countDown()
                releaseProbe.await(5, TimeUnit.SECONDS)
                return -1
            }
        }
        val client = CoreStatusClient(
            parentScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default),
            generation = 1L,
            isCurrent = { true },
            box = box,
            profiles = listOf(profile("a")),
            cacheDir = Files.createTempDirectory("lean-status-close-probe").toFile(),
            healthCheckEnabled = { true },
        )
        client.start("a")
        CoreManager.retestAuto()
        assertTrue(probeEntered.await(2, TimeUnit.SECONDS))

        val started = System.nanoTime()
        client.close()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L
        releaseProbe.countDown()

        assertTrue("close waited on blocked probe (${elapsedMs}ms)", elapsedMs < 200L)
    }

    @Test
    fun nativeLogSanitizerRemovesCredentialsFromStructuredAndQueryValues() {
        val cases = listOf(
            """private_key="private-value", peer=public""",
            "preshared-key=psk-value peer=public",
            "password: password-value host=example.com",
            """{"token":"token-value","event":"connected"}""",
            "https://example.com/path?access_token=query-value&mode=safe",
            "uuid=12345678-1234-1234-1234-123456789abc node=one",
        )
        val secrets = listOf(
            "private-value",
            "psk-value",
            "password-value",
            "token-value",
            "query-value",
            "12345678-1234-1234-1234-123456789abc",
        )

        cases.zip(secrets).forEach { (line, secret) ->
            val sanitized = CoreStatusLogSanitizer.sanitize(line)

            assertFalse("$secret leaked in $sanitized", sanitized.contains(secret))
            assertTrue(sanitized.contains("<redacted>"))
        }
    }

    @Test
    fun nativeLogSanitizerRemovesAuthenticationHeadersAndCookies() {
        listOf(
            "Authorization: Bearer bearer-value",
            "Proxy-Authorization: Basic proxy-value",
            "Cookie: session=cookie-value; theme=dark",
            "Set-Cookie: session=set-cookie-value; Secure",
        ).forEach { line ->
            val sanitized = CoreStatusLogSanitizer.sanitize(line)

            assertFalse(sanitized.contains("value"))
            assertTrue(sanitized.endsWith("<redacted>"))
        }
    }

    @Test
    fun nativeLogSanitizerRemovesShareLinksAndGenericUriUserInfo() {
        val share = CoreStatusLogSanitizer.sanitize(
            "dial failed vless://user-secret@example.com:443?security=tls#node",
        )
        val generic = CoreStatusLogSanitizer.sanitize(
            "upstream https://api-user:api-password@example.com/path unavailable",
        )

        assertEquals("dial failed <redacted>", share)
        assertEquals("upstream https://<redacted>@example.com/path unavailable", generic)
    }

    @Test
    fun nativeLogSanitizerBoundsHostileLinesBeforePublishing() {
        val sanitized = CoreStatusLogSanitizer.sanitize("x".repeat(8_192))

        assertEquals(4_096, sanitized.length)
    }

    @Test
    fun closeWaitsForInFlightNativeQueryBeforeReturning() = runBlocking {
        val queryEntered = CountDownLatch(1)
        val releaseQuery = CountDownLatch(1)
        val client = client(
            box = BlockingBox(queryEntered, releaseQuery),
            profiles = listOf(profile("a")),
        )
        client.start("a")
        assertTrue(queryEntered.await(5, TimeUnit.SECONDS))

        val closing = async(Dispatchers.Default) { client.close() }
        delay(100)

        assertFalse("close returned while JNI query was still running", closing.isCompleted)
        releaseQuery.countDown()
        closing.await()
    }

    @Test
    fun automaticProfilePublishesTheAutoGroupContract() = runBlocking {
        val client = client(
            box = IdleBox,
            profiles = listOf(profile("a"), profile("b")),
        )

        client.start(CoreManager.AUTO_PROFILE_ID)

        assertEquals("auto", CoreManager.groups.value.single().tag)
        client.selectorChanged("proxy", "node-b")
        assertEquals("node-b", CoreManager.groups.value.single().selected)
        client.close()
    }

    @Test
    fun theAutoGroupFollowsTheNodeThatActuallyCarriesTraffic() = runBlocking {
        val activeNode = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val box = object : NekoBox by IdleBox {
            override fun queryStats(tag: String, direction: String): Long =
                if (tag == activeNode.get()) 1_024L else 0L
        }
        val client = client(
            box = box,
            profiles = listOf(profile("a"), profile("b")),
        )

        client.start(CoreManager.AUTO_PROFILE_ID)
        assertEquals("node-a", CoreManager.groups.value.single().selected)
        activeNode.set("node-b")
        val followed = withTimeoutOrNull(5_000) {
            while (CoreManager.groups.value.single().selected != "node-b") delay(50)
            true
        }

        assertTrue("the auto group never followed the node with traffic", followed == true)
        assertTrue(CoreManager.groups.value.single().confirmed)
        client.close()
    }

    @Test
    fun nativeLogSanitizerRedactsSessionProxyPasswordAndSocksCredentials() {
        val secret = LocalProxyAuth.password
        val line = "helper listen=socks://lean:custom-pass@127.0.0.1:20001 secret=$secret raw $secret"

        val sanitized = CoreStatusLogSanitizer.sanitize(line)

        assertFalse(sanitized.contains("custom-pass"))
        assertFalse(sanitized.contains(secret))
        assertTrue(sanitized.contains("socks://<redacted>@127.0.0.1:20001"))
    }

    @Test
    fun multiNodeAutoStartsUnconfirmedWithoutTrafficAndConfirmsAfterTraffic() = runBlocking {
        val activeNode = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val box = object : NekoBox by IdleBox {
            override fun queryStats(tag: String, direction: String): Long =
                if (tag == activeNode.get()) 512L else 0L
        }
        val client = client(box = box, profiles = listOf(profile("a"), profile("b")))
        try {
            client.start(CoreManager.AUTO_PROFILE_ID)
            val initial = CoreManager.groups.value.single()
            assertEquals("auto", initial.tag)
            assertEquals("node-a", initial.selected)
            assertFalse(initial.confirmed)

            delay(150)
            client.trackLiveNode()
            assertFalse(CoreManager.groups.value.single().confirmed)

            activeNode.set("node-a")
            client.trackLiveNode()
            assertTrue(CoreManager.groups.value.single().confirmed)
            assertEquals("node-a", CoreManager.groups.value.single().selected)
        } finally {
            client.close()
        }
    }

    @Test
    fun singleNodeAutoStartsConfirmed() = runBlocking {
        val client = client(box = IdleBox, profiles = listOf(profile("only")))
        try {
            client.start(CoreManager.AUTO_PROFILE_ID)
            val group = CoreManager.groups.value.single()
            assertEquals("auto", group.tag)
            assertEquals("node-only", group.selected)
            assertTrue(group.confirmed)
        } finally {
            client.close()
        }
    }

    @Test
    fun manualModeSkipsPerNodeTrafficPolling() = runBlocking {
        val queried = CopyOnWriteArrayList<String>()
        val box = object : NekoBox by IdleBox {
            override fun queryStats(tag: String, direction: String): Long {
                queried += tag
                return 0L
            }
        }
        val client = client(box = box, profiles = listOf(profile("a"), profile("b")))
        try {
            client.start("a")
            delay(150)
            assertTrue(queried.contains("proxy"))
            assertFalse(queried.any { it.startsWith("node-") })
        } finally {
            client.close()
        }
    }

    @Test
    fun networkHandoverClearsAutoConfirmationUntilTrafficResumes() = runBlocking {
        val client = client(box = IdleBox, profiles = listOf(profile("a"), profile("b")))
        try {
            client.start(CoreManager.AUTO_PROFILE_ID)
            client.selectorChanged("proxy", "node-b")
            assertTrue(CoreManager.groups.value.single().confirmed)

            client.onNetworkHandover()
            val after = CoreManager.groups.value.single()
            assertEquals("node-b", after.selected)
            assertFalse(after.confirmed)
        } finally {
            client.close()
        }
    }

    @Test
    fun healthProbeFallsBackToSecondUrlAndTreatsFailedStressHostAsHealthy() = runBlocking {
        val testedUrls = CopyOnWriteArrayList<String>()
        val healthyCalls = AtomicInteger()
        val restartCalls = AtomicInteger()
        val resetCalled = AtomicBoolean(false)
        val box = object : NekoBox by IdleBox {
            override fun urlTest(url: String, timeoutMs: Int): Int {
                testedUrls += url
                return if (url.endsWith("/primary")) -1 else 42
            }

            override fun resetNetwork() {
                resetCalled.set(true)
            }
        }
        val client = CoreStatusClient(
            parentScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default),
            generation = 1L,
            isCurrent = { true },
            box = box,
            profiles = listOf(profile("a")),
            cacheDir = Files.createTempDirectory("lean-status-probe-test").toFile(),
            healthCheckEnabled = { true },
            requestRestart = { restartCalls.incrementAndGet() },
            verifyTransfer = { null },
            onHealthy = { healthyCalls.incrementAndGet() },
            probeUrls = { listOf("https://check.invalid/primary", "https://check.invalid/backup") },
        )
        try {
            client.runProbe()
            assertEquals(
                listOf("https://check.invalid/primary", "https://check.invalid/backup"),
                testedUrls,
            )
            assertEquals(1, healthyCalls.get())
            assertEquals(0, restartCalls.get())
            assertFalse(resetCalled.get())
        } finally {
            client.close()
        }
    }

    @Test
    fun wakeProbeResetsNetworkImmediatelyWhenTunnelIsUnresponsiveAfterSleep() = runBlocking {
        val resetCount = AtomicInteger()
        val healthyCount = AtomicInteger()
        var reachable = false
        val box = object : NekoBox by IdleBox {
            override fun urlTest(url: String, timeoutMs: Int): Int = if (reachable) 35 else -1
            override fun resetNetwork() {
                resetCount.incrementAndGet()
            }
        }
        val client = CoreStatusClient(
            parentScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default),
            generation = 1L,
            isCurrent = { true },
            box = box,
            profiles = listOf(profile("a")),
            cacheDir = Files.createTempDirectory("lean-status-wake-test").toFile(),
            healthCheckEnabled = { true },
            onHealthy = { healthyCount.incrementAndGet() },
            probeUrls = { listOf("https://check.invalid/204") },
        )
        try {
            client.runWakeProbe()
            assertEquals(1, resetCount.get())
            assertEquals(0, healthyCount.get())

            reachable = true
            client.runWakeProbe()
            assertEquals(1, resetCount.get())
            assertEquals(1, healthyCount.get())
        } finally {
            client.close()
        }
    }

    @Test
    fun closeNeverThrowsClosedChannelException() = runBlocking {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val handler = kotlinx.coroutines.CoroutineExceptionHandler { _, error -> uncaught += error }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default + handler)
        val client = CoreStatusClient(
            parentScope = scope,
            generation = 1L,
            isCurrent = { true },
            box = IdleBox,
            profiles = listOf(profile("a")),
            cacheDir = Files.createTempDirectory("lean-status-close-channel").toFile(),
        )
        client.start("a")
        delay(80)
        client.close()
        delay(50)
        assertTrue("unexpected uncaught exception on close: $uncaught", uncaught.isEmpty())
    }

    private fun client(box: NekoBox, profiles: List<Profile>) = CoreStatusClient(
        parentScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default),
        generation = 1L,
        isCurrent = { true },
        box = box,
        profiles = profiles,
        cacheDir = Files.createTempDirectory("lean-status-test").toFile(),
    )

    private fun profile(id: String) = Profile(
        id = id,
        name = id,
        outbound = Outbound.WireGuard(
            server = "1.2.3.4",
            serverPort = 51820,
            privateKey = "private",
            peerPublicKey = "public",
            localAddresses = listOf("10.0.0.2/32"),
        ),
    )

    private class BlockingBox(
        private val entered: CountDownLatch,
        private val release: CountDownLatch,
    ) : NekoBox by IdleBox {
        override fun queryStats(tag: String, direction: String): Long {
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
            return 1L
        }
    }

    private object IdleBox : NekoBox {
        override fun setAsMain() = Unit
        override fun setV2rayStats(tags: String) = Unit
        override fun start() = Unit
        override fun close() = Unit
        override fun queryStats(tag: String, direction: String): Long = 0L
        override fun selectOutbound(tag: String): Boolean = true
    }
}
