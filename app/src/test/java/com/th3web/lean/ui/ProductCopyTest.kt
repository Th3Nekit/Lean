package com.th3web.lean.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductCopyTest {
    private val userFacingCopy = listOf(
        PRODUCT_DESCRIPTION,
        SETTINGS_RUNTIME_VERSION,
        AWG_EDITOR_DESCRIPTION,
        CREDIT_ENGINE,
        CREDIT_PROTOCOLS,
        CREDIT_AWG,
        CREDIT_HELPERS,
        CREDIT_HELPERS_NO_NAIVE,
        CREDIT_DESIGN,
        CREDIT_LICENSE,
    )

    @Test
    fun everyPieceOfProductCopyHasAnEnglishPair() {
        val untranslated = userFacingCopy.filter { EN[it].isNullOrBlank() }
        assertEquals("untranslated product copy: $untranslated", emptyList<String>(), untranslated)
    }

    @Test
    fun theRuntimeLineNamesTheCoreThatIsActuallyLinkedIn() {
        assertTrue(SETTINGS_RUNTIME_VERSION.contains("libcore"))
        assertTrue(SETTINGS_RUNTIME_VERSION.contains("NekoBox"))
        assertTrue(SETTINGS_RUNTIME_VERSION.contains("AmneziaWG-Go"))
        assertTrue(SETTINGS_RUNTIME_VERSION.contains("%s"))
        assertTrue(EN.getValue(SETTINGS_RUNTIME_VERSION).contains("%s"))
    }

    @Test
    fun theCreditsNameEveryComponentTheBuildActuallyShips() {
        assertTrue(CREDIT_ENGINE.contains("NekoBox"))
        assertTrue(CREDIT_ENGINE.contains("sing-box"))
        assertTrue(CREDIT_ENGINE.contains("GPL-3.0"))
        assertTrue(CREDIT_AWG.contains("AmneziaWG-Go"))
        assertTrue(CREDIT_AWG.contains("MIT"))
        assertTrue(CREDIT_AWG.contains("Apache-2.0"))
        assertTrue(CREDIT_AWG.contains("WireGuard"))
        assertFalse(CREDIT_PROTOCOLS.contains("WireGuard"))
        listOf("NaiveProxy", "BSD-3-Clause", "Mieru", "GPL-3.0", "olcRTC", "WTFPL", "Xray-core", "MPL-2.0")
            .forEach { assertTrue("credits omit \"$it\"", CREDIT_HELPERS.contains(it)) }
        listOf("Mieru", "GPL-3.0", "olcRTC", "WTFPL", "Xray-core", "MPL-2.0")
            .forEach { assertTrue("foss credits omit \"$it\"", CREDIT_HELPERS_NO_NAIVE.contains(it)) }
        assertTrue(CREDIT_HELPERS_NO_NAIVE.contains("NaiveProxy"))
    }

    @Test
    fun supportLinksPointAtTheOwnersRealDestinations() {
        assertEquals("https://boosty.to/th3nekit", BOOSTY_URL)
        assertEquals("https://t.me/VPN_Lean_bot", LEAN_BOT_URL)
    }
}
