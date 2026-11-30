package com.th3web.lean.data

import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoPickTest {
    private fun server(
        id: String,
        latency: Int? = null,
        excluded: Boolean = false,
    ) = Profile(
        id = id,
        name = id,
        outbound = Outbound.Vless(server = "$id.example.com", serverPort = 443, uuid = UUID),
        latencyMs = latency,
        excludedFromTest = excluded,
    )

    @Test
    fun measuredServersComeFirstFastestFirst() {
        val order = AutoPick.candidates(
            listOf(server("slow", 240), server("untested"), server("fast", 31), server("mid", 120)),
        ).map { it.id }
        assertEquals(listOf("fast", "mid", "slow", "untested"), order)
    }

    @Test
    fun unreachableServersSortWithTheUntested() {
        val order = AutoPick.candidates(
            listOf(server("dead", -1), server("alive", 90), server("untested")),
        ).map { it.id }
        assertEquals("alive", order.first())
        assertEquals(setOf("dead", "untested"), order.drop(1).toSet())
    }

    @Test
    fun excludedServersNeverRace() {
        val order = AutoPick.candidates(
            listOf(server("excluded-fast", 10, excluded = true), server("slow", 300)),
        ).map { it.id }
        assertEquals(listOf("slow"), order)
    }

    @Test
    fun everythingExcludedFallsBackToEveryServer() {
        val order = AutoPick.candidates(
            listOf(server("b", 200, excluded = true), server("a", 20, excluded = true)),
        ).map { it.id }
        assertEquals(listOf("a", "b"), order)
    }

    @Test
    fun predictionIsTheFirstCandidate() {
        val servers = listOf(server("slow", 240), server("fast", 31), server("x", 31))
        assertEquals(AutoPick.candidates(servers).first().id, AutoPick.predicted(servers)!!.id)
        assertEquals("fast", AutoPick.predicted(servers)!!.id)
        assertNull(AutoPick.predicted(emptyList()))
    }

    private companion object {
        const val UUID = "b831381d-6324-4d53-ad4f-8cda48b30811"
    }
}
