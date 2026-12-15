package com.th3web.lean.data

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
class ClientSpoofTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val defaultUa = "Lean/9.9.9"

    @Test
    fun emptyTokenIsTheLeanDefaultWithAHexHwid() {
        val r = ClientSpoof.resolve("", defaultUa, ctx)
        assertEquals(defaultUa, r.userAgent)
        assertEquals(HwId.get(ctx), r.hwid)
        assertTrue(r.extraHeaders.isEmpty())
    }

    @Test
    fun happTokenResolvesToHappUAHappshapedHwidAndBundleHeaders() {
        val r = ClientSpoof.resolve("happ:Android", defaultUa, ctx)
        assertTrue("ua=${r.userAgent}", r.userAgent.startsWith("Happ/4.1.0/Android/"))
        val uaId = r.userAgent.substringAfterLast('/')
        assertTrue("uaId=$uaId", uaId.length == 20 && uaId.all { it.isDigit() })
        assertEquals(15, r.hwid.length)
        assertTrue("hwid=${r.hwid}", r.hwid.all { it in '0'..'9' || it in 'a'..'z' })
        assertFalse(r.hwid == HwId.get(ctx))
        assertEquals("su.happ.proxyutility", r.extraHeaders["X-Bundle-ID"])
        assertEquals("1.0", r.extraHeaders["X-API-Version"])
    }

    @Test
    fun eachHappPlatformCarriesItsOwnVersionAndIdLength() {
        val ios = ClientSpoof.resolveUa("happ:ios", defaultUa, ctx)
        assertTrue("ua=$ios", ios.startsWith("Happ/5.2.0/ios/"))
        assertEquals(13, ios.substringAfterLast('/').length)

        val windows = ClientSpoof.resolveUa("happ:Windows", defaultUa, ctx)
        assertTrue("ua=$windows", windows.startsWith("Happ/3.3.6/Windows/"))
        assertEquals(13, windows.substringAfterLast('/').length)

        val unknown = ClientSpoof.resolveUa("happ:beos", defaultUa, ctx)
        assertTrue("ua=$unknown", unknown.startsWith("Happ/4.1.0/Android/"))
        assertEquals(20, unknown.substringAfterLast('/').length)
    }

    @Test
    fun legacyChromePlatformsMapOntoRealOnes() {
        assertTrue(ClientSpoof.resolveUa("happ:chrome-android", defaultUa, ctx).startsWith("Happ/4.1.0/Android/"))
        assertTrue(ClientSpoof.resolveUa("happ:chrome-win", defaultUa, ctx).startsWith("Happ/3.3.6/Windows/"))
        assertTrue(ClientSpoof.resolveUa("happ:chrome-linux", defaultUa, ctx).startsWith("Happ/3.3.6/Windows/"))
        listOf("chrome-android", "chrome-win", "chrome-linux").forEach { legacy ->
            assertFalse(ClientSpoof.resolveUa("happ:$legacy", defaultUa, ctx).contains(legacy))
        }
    }

    @Test
    fun v2raytunUsesItsUAAndAnUpperhexHwid() {
        val r = ClientSpoof.resolve("v2raytun", defaultUa, ctx)
        assertEquals("v2raytun/android", r.userAgent)
        assertEquals(HwId.get(ctx), r.hwid)
        assertTrue(r.extraHeaders.isEmpty())
    }

    @Test
    fun aPlainLiteralUAPassesThroughWithTheDefaultHwid() {
        val r = ClientSpoof.resolve("v2rayNG/1.9.5", defaultUa, ctx)
        assertEquals("v2rayNG/1.9.5", r.userAgent)
        assertEquals(HwId.get(ctx), r.hwid)
    }

    @Test
    fun incyTokenSetsIncyClientAndDeviceIdHeaders() {
        val r = ClientSpoof.resolve("INCY/3.4.8/android", defaultUa, ctx)
        assertEquals("INCY/3.4.8/android", r.userAgent)
        assertEquals("INCY", r.extraHeaders["x-client"])
        assertEquals(HwId.get(ctx), r.extraHeaders["X-Device-ID"])
    }

    @Test
    fun happHwidAndUaIdAreStableAcrossCalls() {
        assertEquals(HwId.happHwid(ctx), HwId.happHwid(ctx))
        assertEquals(HwId.happUaId(ctx, 20), HwId.happUaId(ctx, 20))
    }
}
