package com.th3web.lean.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubscriptionBase64RobolectricTest {
    private fun body(): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(FIXTURE)) {
            "missing test fixture $FIXTURE"
        }.bufferedReader().use { it.readText() }.trim()

    @Test
    fun theLiveBase64BodyYieldsEveryServerIntact() {
        val raw = body()
        assertTrue("fixture must exercise the standard alphabet", raw.contains('/'))
        assertTrue(raw.none { it == '-' || it == '_' })

        val profiles = Subscriptions.parseBody(raw)

        assertEquals("every server must survive the decode", 32, profiles.size)
        assertEquals(
            mapOf("Hysteria2" to 8, "VLESS" to 8, "Trojan" to 8, "Shadowsocks" to 8),
            profiles.groupingBy { it.outbound.protocol }.eachCount(),
        )
        profiles.forEach { p ->
            assertTrue("empty host in ${p.name}", p.outbound.server.isNotBlank())
            assertTrue("bad port in ${p.name}: ${p.outbound.serverPort}", p.outbound.serverPort in 1..65535)
            assertTrue("host looks corrupted: ${p.outbound.server}", ':' !in p.outbound.server)
            assertTrue("name looks corrupted: ${p.name}", p.name.isNotBlank())
            assertTrue("undecoded name: ${p.name}", "%20" !in p.name)
        }
    }

    @Test
    fun decodingTheBodyReturnsEveryByteTheInputImplies() {
        val raw = body()
        val decoded = decodeBase64TolerantBytes(raw)
        assertNotNull(decoded)
        val pad = raw.takeLast(2).count { it == '=' }
        assertEquals(raw.length / 4 * 3 - pad, decoded!!.size)
        assertEquals(32, decoded.toString(Charsets.UTF_8).lines().count { it.isNotBlank() })
    }

    @Test
    fun aUrlsafeBodyStillDecodes() {
        val text = "vless://x@h:1#a/b+c"
        val urlSafe = android.util.Base64.encodeToString(
            text.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE,
        )
        assertEquals(text, decodeBase64Tolerant(urlSafe))
    }

    private companion object {
        const val FIXTURE = "subscription-base64-32.txt"
    }
}
