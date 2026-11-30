package com.th3web.lean.data.net

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PingBurstTest {
    @Test
    fun aQuickResultIsPublishedWithoutWaitingForASlowOne() = runBlocking {
        val publishes = mutableListOf<Map<String, Int>>()
        runPingBurst(
            ids = listOf("fast", "slow"),
            flushEveryMs = 30,
            measure = { id -> if (id == "slow") { delay(400); 2 } else 1 },
            publish = { publishes += it },
        )
        assertTrue(
            "the quick result must not wait for the slow one: $publishes",
            publishes.size >= 2,
        )
        assertEquals(mapOf("fast" to 1), publishes.first())
    }

    @Test
    fun everyResultIsPublishedExactlyOnce() = runBlocking {
        val seen = mutableMapOf<String, Int>()
        var writes = 0
        val ids = (1..25).map { "s$it" }
        runPingBurst(
            ids = ids,
            measure = { it.removePrefix("s").toInt() },
            publish = { batch -> writes++; batch.forEach { (k, v) -> seen[k] = v } },
        )
        assertEquals(ids.toSet(), seen.keys)
        assertEquals(25, seen["s25"])
        assertTrue("results should still be coalesced, not one write per server", writes < ids.size)
    }

    @Test
    fun anEmptyBurstPublishesNothing() = runBlocking {
        var writes = 0
        runPingBurst(ids = emptyList(), measure = { 1 }, publish = { writes++ })
        assertEquals(0, writes)
    }
}
