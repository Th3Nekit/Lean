package com.th3web.lean.core.engine

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.core.connection.ConnectionCommand
import com.th3web.lean.core.connection.DesiredConnection
import com.th3web.lean.data.model.AmneziaParams
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

class NekoEngineTest {
    @Test
    fun standardStartupFollowsNativeOrderAndClosesInNativeBeforeTunOrder() = runBlocking {
        val events = mutableListOf<String>()
        val box = FakeBox(events)
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), "{}") },
            core = FakeCore(box, events),
            generationIsCurrent = { true },
            tunnel = FakeTunnel(events),
        )

        val session = engine.start(command(7))
        assertEquals(
            listOf("tun.begin:7", "core.new", "box.main", "box.stats:proxy", "box.start"),
            events,
        )

        session.close()
        session.close()
        assertEquals("box.close", events[5])
        assertEquals("tun.close:7", events[6])
        assertEquals(7, events.size)
    }

    @Test
    fun sessionAwaitsObserverShutdownBeforeClosingNativeBox() = runBlocking {
        val events = mutableListOf<String>()
        val observerClosing = CompletableDeferred<Unit>()
        val allowObserverClose = CompletableDeferred<Unit>()
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), "{}") },
            core = FakeCore(FakeBox(events), events),
            generationIsCurrent = { true },
            tunnel = FakeTunnel(events),
            onStarted = { _, _, _ ->
                NekoSessionObserver {
                    events += "observer.close.start"
                    observerClosing.complete(Unit)
                    allowObserverClose.await()
                    events += "observer.close.end"
                }
            },
        )
        val session = engine.start(command(7))

        val closing = async { session.close() }
        observerClosing.await()

        assertTrue("native box closed while observer was active", "box.close" !in events)
        allowObserverClose.complete(Unit)
        closing.await()
        assertEquals(
            listOf("observer.close.start", "observer.close.end", "box.close", "tun.close:7"),
            events.takeLast(4),
        )
    }

    @Test
    fun failureRollsBackPartialNativeInstanceAndTunnel() = runBlocking {
        val events = mutableListOf<String>()
        val box = FakeBox(events, failAt = "box.start")
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), "{}") },
            core = FakeCore(box, events),
            generationIsCurrent = { true },
            tunnel = FakeTunnel(events),
        )

        checkNotNull(runCatching { engine.start(command(8)) }.exceptionOrNull())
        assertEquals(
            listOf(
                "tun.begin:8",
                "core.new",
                "box.main",
                "box.stats:proxy",
                "box.start",
                "box.close",
                "tun.close:8",
            ),
            events,
        )
    }

    @Test
    fun staleGenerationClosesImmediatelyAfterNativeBoundary() = runBlocking {
        val events = mutableListOf<String>()
        var checks = 0
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), "{}") },
            core = FakeCore(FakeBox(events), events),
            generationIsCurrent = { ++checks < 5 },
            tunnel = FakeTunnel(events),
        )

        checkNotNull(runCatching { engine.start(command(9)) }.exceptionOrNull())
        assertEquals(listOf("tun.begin:9", "core.new", "box.close", "tun.close:9"), events)
    }

    @Test
    fun awgIsBlockedBeforeConfigGenerationOrNativeCreation() = runBlocking {
        var configCalled = false
        var coreCalled = false
        val awg = standardProfile().copy(
            outbound = (standardProfile().outbound as Outbound.WireGuard).copy(awg = AmneziaParams(jc = 4)),
        )
        val engine = NekoEngine(
            configProvider = {
                configCalled = true
                EngineConfig("awg", listOf(awg), "{}")
            },
            core = object : NekoCore {
                override fun newInstance(config: String): NekoBox {
                    coreCalled = true
                    error("must not reach native")
                }
            },
            generationIsCurrent = { true },
            tunnel = FakeTunnel(mutableListOf()),
            profileProvider = { listOf(awg) },
        )

        val error = runCatching { engine.start(command(10, "awg")) }.exceptionOrNull()
        checkNotNull(error)
        assertTrue(error.message.orEmpty().contains("AmneziaWG"))
        assertTrue(error.message.orEmpty().contains("отдель"))
        assertTrue(!configCalled)
        assertTrue(!coreCalled)
    }

    @Test
    fun failedRulesetDownloadRetriesTheStartOnceWithoutRemoteRulesets() = runBlocking {
        val events = mutableListOf<String>()
        val configs = mutableListOf<String>()
        var starts = 0
        val box = object : NekoBox {
            override fun setAsMain() = Unit
            override fun setV2rayStats(tags: String) = Unit
            override fun start() {
                starts++
                if (starts == 1) error(
                    "initialize rule-set[0]: initial rule-set: geoip-ru: Get \"https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-ru.srs\": read: connection reset by peer",
                )
            }
            override fun close() { events += "box.close" }
            override fun queryStats(tag: String, direction: String): Long = 0
            override fun selectOutbound(tag: String): Boolean = true
        }
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), RULE_SET_CONFIG) },
            core = object : NekoCore {
                override fun newInstance(config: String): NekoBox {
                    configs += config
                    return box
                }
            },
            generationIsCurrent = { true },
            tunnel = FakeTunnel(events),
        )

        engine.start(command(11))

        assertEquals(2, starts)
        assertEquals(RULE_SET_CONFIG, configs[0])
        assertTrue(!configs[1].contains("geoip-ru"))
        assertTrue(!configs[1].contains("raw.githubusercontent.com"))
        assertTrue(configs[1].contains("\".ru\""))
        assertEquals(listOf("tun.begin:11", "box.close", "tun.close:11", "tun.begin:11"), events)
    }

    @Test
    fun otherStartFailuresAreNotRetriedWithoutRulesets() = runBlocking {
        val events = mutableListOf<String>()
        val box = FakeBox(events, failAt = "box.start")
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), RULE_SET_CONFIG) },
            core = FakeCore(box, events),
            generationIsCurrent = { true },
            tunnel = FakeTunnel(events),
        )

        checkNotNull(runCatching { engine.start(command(12)) }.exceptionOrNull())
        assertEquals(1, events.count { it == "box.start" })
    }

    @Test
    fun strippingRemoteRulesetsKeepsLocalSetsAndMixedRules() {
        val json = """{"route":{"rules":[{"domain_suffix":[".ru"],"outbound":"direct"},""" +
            """{"rule_set":["geoip-ru","custom-local"],"outbound":"direct"},""" +
            """{"rule_set":["geosite-category-ru"],"domain":["a.example"],"outbound":"direct"},""" +
            """{"rule_set":["geosite-category-ru"],"outbound":"direct"}],""" +
            """"rule_set":[{"type":"remote","tag":"geoip-ru","url":"u1"},""" +
            """{"type":"remote","tag":"geosite-category-ru","url":"u2"},""" +
            """{"type":"local","tag":"custom-local","path":"p"}],"final":"proxy"}}"""

        val stripped = kotlinx.serialization.json.Json.parseToJsonElement(stripRemoteRuleSets(json)).toString()

        assertEquals(
            """{"route":{"rules":[{"domain_suffix":[".ru"],"outbound":"direct"},""" +
                """{"rule_set":["custom-local"],"outbound":"direct"},""" +
                """{"domain":["a.example"],"outbound":"direct"}],""" +
                """"rule_set":[{"type":"local","tag":"custom-local","path":"p"}],"final":"proxy"}}""",
            stripped,
        )
        assertEquals("{}", stripRemoteRuleSets("{}"))
        assertEquals("not json", stripRemoteRuleSets("not json"))
    }

    private fun command(generation: Long, id: String = "p1") =
        ConnectionCommand(generation, DesiredConnection.Running(id))

    @Test
    fun everyNodeGetsItsOwnTrafficCounterWhenTheListIsAGroup() {
        val one = standardProfile()
        val two = standardProfile().copy(id = "p2", name = "WG 2")

        assertEquals("proxy", statsTags(listOf(one)))
        assertEquals("proxy\nnode-p1\nnode-p2", statsTags(listOf(one, two)))
    }

    @Test
    fun blockedStartAbortsPromptlyWhenGenerationBecomesStale() = runBlocking {
        val startEntered = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val closeCalls = AtomicInteger()
        val current = AtomicBoolean(true)
        val box = object : NekoBox {
            override fun setAsMain() = Unit
            override fun setV2rayStats(tags: String) = Unit
            override fun start() {
                startEntered.countDown()
                closed.await(5, TimeUnit.SECONDS)
            }
            override fun close() {
                closeCalls.incrementAndGet()
                closed.countDown()
            }
            override fun queryStats(tag: String, direction: String): Long = 0
            override fun selectOutbound(tag: String): Boolean = true
        }
        val events = mutableListOf<String>()
        val engine = NekoEngine(
            configProvider = { EngineConfig("p1", listOf(standardProfile()), "{}") },
            core = FakeCore(box, events),
            generationIsCurrent = { current.get() },
            tunnel = FakeTunnel(events),
        )

        val starting = async(Dispatchers.Default) { runCatching { engine.start(command(21)) } }
        assertTrue(startEntered.await(2, TimeUnit.SECONDS))
        val cancelledAt = System.nanoTime()
        current.set(false)
        val outcome = starting.await()
        val elapsedMs = (System.nanoTime() - cancelledAt) / 1_000_000L

        assertTrue(outcome.isFailure)
        assertTrue("abort took ${elapsedMs}ms", elapsedMs < 1_000L)
        assertEquals(1, closeCalls.get())
        assertTrue("tun.close:21" in events)
    }

    private fun standardProfile() = Profile(
        id = "p1",
        name = "WG",
        outbound = Outbound.WireGuard(
            server = "1.2.3.4",
            serverPort = 51820,
            privateKey = "private",
            peerPublicKey = "public",
            localAddresses = listOf("10.0.0.2/32"),
        ),
    )

    private companion object {
        const val RULE_SET_CONFIG = """{"route":{"rules":[{"domain_suffix":[".ru",".su"],"outbound":"direct"},""" +
            """{"rule_set":["geoip-ru","geosite-category-ru"],"outbound":"direct"}],""" +
            """"rule_set":[{"type":"remote","tag":"geoip-ru","format":"binary",""" +
            """"url":"https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-ru.srs","download_detour":"proxy"},""" +
            """{"type":"remote","tag":"geosite-category-ru","format":"binary",""" +
            """"url":"https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-category-ru.srs","download_detour":"proxy"}],""" +
            """"final":"proxy"}}"""
    }

    private class FakeCore(
        private val box: NekoBox,
        private val events: MutableList<String>,
    ) : NekoCore {
        override fun newInstance(config: String): NekoBox {
            events += "core.new"
            return box
        }
    }

    private class FakeBox(
        private val events: MutableList<String>,
        private val failAt: String? = null,
    ) : NekoBox {
        private fun event(value: String) {
            events += value
            if (failAt == value) error("failed at $value")
        }

        override fun setAsMain() = event("box.main")
        override fun setV2rayStats(tags: String) = event("box.stats:$tags")
        override fun start() = event("box.start")
        override fun close() = event("box.close")
        override fun queryStats(tag: String, direction: String): Long = 0
        override fun selectOutbound(tag: String): Boolean {
            event("box.select:$tag")
            return true
        }
    }

    private class FakeTunnel(private val events: MutableList<String>) : NekoTunnelSession {
        override fun begin(generation: Long, config: EngineConfig) {
            events += "tun.begin:$generation"
        }

        override fun close(generation: Long) {
            events += "tun.close:$generation"
        }
    }
}
