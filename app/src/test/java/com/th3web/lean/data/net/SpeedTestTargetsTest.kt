package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestTargetsTest {
    private val cloudflareHardCap = 100_000_000L

    @Test
    fun cloudflareDownloadsStayUnderTheSizeItsEndpointRefuses() {
        val cloudflare = SpeedTest.cloudflareFallback()
        assertTrue(
            "Cloudflare __down answers 403 from $cloudflareHardCap bytes up",
            cloudflare.downloadChunkBytes < cloudflareHardCap,
        )
        assertTrue(cloudflare.downloadUrl(cloudflare.downloadChunkBytes).contains("bytes="))
    }

    @Test
    fun everyBuiltinTargetKeepsItsDownloadRequestInsideTheCapItHas() {
        SpeedTest.BUILT_IN_TARGETS.forEach { server ->
            if (server.kind == SpeedTest.Server.Kind.Cloudflare) {
                assertTrue(server.host, server.downloadChunkBytes < cloudflareHardCap)
            }
            assertTrue(server.host, server.downloadChunkBytes >= 50_000_000L)
        }
    }

    @Test
    fun librespeedAsksInMegabytesNeverForZeroOfThem() {
        val selectel = SpeedTest.BUILT_IN_TARGETS.first { it.kind == SpeedTest.Server.Kind.LibreSpeed }
        assertTrue(selectel.downloadUrl(100 * 1_048_576L).contains("ckSize=100"))
        assertTrue(selectel.downloadUrl(1024L).contains("ckSize=1"))
        assertEquals("https://${selectel.host}/empty.php", selectel.latencyUrl)
        assertEquals("https://${selectel.host}/empty.php", selectel.uploadUrl)
    }

    @Test
    fun everyBuiltinTargetIsLabelledAndAddressableOverHttps() {
        assertTrue("the list is what Russia falls back to", SpeedTest.BUILT_IN_TARGETS.size >= 4)
        SpeedTest.BUILT_IN_TARGETS.forEach { server ->
            assertTrue("sponsor missing: $server", server.sponsor.isNotBlank())
            assertTrue("place missing: $server", server.place.isNotBlank())
            assertTrue("host missing: $server", server.host.isNotBlank())
            listOf(server.latencyUrl, server.uploadUrl, server.downloadUrl(1_000_000L)).forEach { url ->
                assertTrue("not https: $url", url.startsWith("https://"))
            }
        }
    }

    @Test
    fun targetsAreDistinctSoTheChooserCannotShowTheSameServerTwice() {
        val hosts = SpeedTest.BUILT_IN_TARGETS.map { it.host }
        assertEquals(hosts.distinct(), hosts)
        val ids = SpeedTest.BUILT_IN_TARGETS.map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun theDirectoryFallbackIsReachableFromAFilteredNetwork() {
        assertEquals(
            SpeedTest.Server.Kind.Cloudflare,
            SpeedTest.BUILT_IN_TARGETS.last().kind,
        )
    }

    @Test
    fun anUploadBodyIsSizedToFinishInsideTheTimeThatIsLeft() {
        val second = 1_000_000_000L
        val size = 1_048_576L
        listOf(1L, 2L, 4L, 8L).forEach { secondsLeft ->
            val next = nextUploadSize(size, second / 10, secondsLeft * second)
            val bytesPerSecond = size * 10
            val willTakeSeconds = next.toDouble() / bytesPerSecond
            assertTrue(
                "a $next-byte body would run $willTakeSeconds s with $secondsLeft s left",
                willTakeSeconds <= secondsLeft.toDouble() || next == 256 * 1024L,
            )
        }
    }

    @Test
    fun uploadBodiesStayInsideTheirRangeAndSurviveAMissingEstimate() {
        val second = 1_000_000_000L
        assertEquals(4_000L, nextUploadSize(4_000L, 0L, second))
        assertEquals(4_000L, nextUploadSize(4_000L, second, 0L))
        val huge = nextUploadSize(32 * 1_048_576L, second / 100, 8 * second)
        assertTrue(huge <= 32 * 1_048_576L)
        val tiny = nextUploadSize(1_048_576L, 30 * second, second / 10)
        assertTrue(tiny >= 256 * 1024L)
    }
}
