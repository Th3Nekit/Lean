package com.th3web.lean.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.net.Pinger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LatencyWriteRobolectricTest {

    @Test
    fun aProbeThatCouldNotGetPastTheTunnelLeavesTheLastReadingAlone() = runBlocking {
        val repo = ProfileRepository(RuntimeEnvironment.getApplication())
        val profile = Profile(name = "DE", outbound = Outbound.Vless(server = "de.example.com", serverPort = 443, uuid = "u"))
        repo.addProfile(profile)

        repo.updateLatency(profile.id, 120)
        repo.updateLatencies(mapOf(profile.id to Pinger.NOT_MEASURED))

        assertEquals(120, repo.findProfile(profile.id)?.latencyMs)
    }

    @Test
    fun aRealMissIsStillWritten() = runBlocking {
        val repo = ProfileRepository(RuntimeEnvironment.getApplication())
        val profile = Profile(name = "FI", outbound = Outbound.Vless(server = "fi.example.com", serverPort = 443, uuid = "u"))
        repo.addProfile(profile)

        repo.updateLatency(profile.id, 80)
        repo.updateLatencies(mapOf(profile.id to -1))

        assertEquals(-1, repo.findProfile(profile.id)?.latencyMs)
    }
}
