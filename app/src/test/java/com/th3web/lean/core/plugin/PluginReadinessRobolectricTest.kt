package com.th3web.lean.core.plugin

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PluginReadinessRobolectricTest {
    private val session = PluginSession(RuntimeEnvironment.getApplication())

    private fun ready(port: Int): Boolean =
        runCatching { PluginSession.speaksSocks5(port) }.getOrDefault(false)

    @Test
    fun aPortSpeakingSOCKS5IsReady() {
        ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { server ->
            val accepting = thread {
                runCatching {
                    server.accept().use { client ->
                        client.getInputStream().read(ByteArray(3))
                        client.getOutputStream().apply {
                            write(byteArrayOf(0x05, 0x00))
                            flush()
                        }
                    }
                }
            }
            assertTrue(ready(server.localPort))
            accepting.join(2_000)
        }
    }

    @Test
    fun aPortThatAsksForTheSessionPasswordIsAlsoReady() {
        ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { server ->
            val accepting = thread {
                runCatching {
                    server.accept().use { client ->
                        client.getInputStream().read(ByteArray(4))
                        client.getOutputStream().apply {
                            write(byteArrayOf(0x05, 0x02))
                            flush()
                        }
                    }
                }
            }
            assertTrue(ready(server.localPort))
            accepting.join(2_000)
        }
    }

    @Test
    fun aPortThatRefusesEveryMethodIsNotReady() {
        ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { server ->
            val accepting = thread {
                runCatching {
                    server.accept().use { client ->
                        client.getInputStream().read(ByteArray(4))
                        client.getOutputStream().apply {
                            write(byteArrayOf(0x05, 0xFF.toByte()))
                            flush()
                        }
                    }
                }
            }
            assertFalse(ready(server.localPort))
            accepting.join(2_000)
        }
    }

    @Test
    fun aPortThatAcceptsButNeverAnswersIsNotReady() {
        ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { server ->
            val accepting = thread { runCatching { server.accept() } }
            assertFalse(ready(server.localPort))
            accepting.join(2_000)
        }
    }

    @Test
    fun aClosedPortIsNotReady() {
        val port = ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { it.localPort }
        assertFalse(ready(port))
    }

    @Test
    fun aPortAnsweringSomethingOtherThanSOCKS5IsNotReady() {
        ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { server ->
            val accepting = thread {
                runCatching {
                    server.accept().use { client ->
                        client.getInputStream().read(ByteArray(3))
                        client.getOutputStream().apply {
                            write("HT".toByteArray())
                            flush()
                        }
                    }
                }
            }
            assertFalse(ready(server.localPort))
            accepting.join(2_000)
        }
    }

    @Test
    fun severalHelpersShareOneReadinessBudgetInsteadOfEachPayingItsOwn() {
        val budgetMs = 1_000L
        val session = PluginSession(RuntimeEnvironment.getApplication(), readyTimeoutMs = budgetMs)
        val bindings = listOf(deadBinding("a"), deadBinding("b"))

        val startedAt = System.nanoTime()
        val failed = session.awaitAllReady(bindings)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000

        assertEquals(setOf("a", "b"), failed.map { it.profileId }.toSet())
        assertTrue(
            "two dead helpers took ${elapsedMs}ms — that is a per-helper budget, not a shared one",
            elapsedMs < budgetMs * 2,
        )
    }

    @Test
    fun noHelpersIsNotAFailure() {
        assertTrue(session.awaitAllReady(emptyList()).isEmpty())
    }

    @Test
    fun aHelperThatNeverBindsComesBackAsAFailureNotAnException() {
        val session = PluginSession(RuntimeEnvironment.getApplication(), readyTimeoutMs = 200L)

        val failed = session.awaitAllReady(listOf(deadBinding("mieru-node")))

        assertEquals(1, failed.size)
        assertEquals("mieru-node", failed.single().profileId)
        assertTrue(failed.single().reason.contains("Mieru"))
    }

    @Test
    fun awaitAllReadyStopsPromptlyWhenCancelled() {
        val session = PluginSession(RuntimeEnvironment.getApplication(), readyTimeoutMs = 5_000L)
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        thread {
            Thread.sleep(60)
            cancelled.set(true)
        }

        val startedAt = System.nanoTime()
        val failed = session.awaitAllReady(listOf(deadBinding("slow-node"))) { cancelled.get() }
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000

        assertTrue(failed.isEmpty())
        assertTrue("expected prompt cancel, took ${elapsedMs}ms", elapsedMs < 1_000L)
    }

    private fun deadBinding(profileId: String): PluginBinding {
        val port = ServerSocket(0, 1, InetAddress.getByName(LOCALHOST)).use { it.localPort }
        return PluginBinding(
            profileId = profileId,
            plugin = NativePlugin.Mieru,
            localPort = port,
            mappingPort = PluginSession.freePort(),
            serverHost = "example.com",
            serverPort = 443,
        )
    }

    private companion object {
        const val LOCALHOST = "127.0.0.1"
    }
}
