package com.th3web.lean.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsIndexTest {
    @Test
    fun exactTitleWins() {
        val top = SettingsIndex.search("kill").first()
        assertEquals("Kill-switch", top.title)
    }

    @Test
    fun hyphenAndSpaceAreTheSame() {
        assertTrue(SettingsIndex.search("kill switch").any { it.title == "Kill-switch" })
    }

    @Test
    fun yoIsIgnored() {
        val withYo = SettingsIndex.search("чёрного").map { it.title }
        val withoutYo = SettingsIndex.search("черного").map { it.title }
        assertEquals(withYo, withoutYo)
        assertTrue(withYo.contains("Глубина чёрного"))
    }

    @Test
    fun hintIsSearchable() {
        assertTrue(SettingsIndex.search("обои").isNotEmpty())
    }

    @Test
    fun blankQueryFindsNothing() {
        assertTrue(SettingsIndex.search("").isEmpty())
        assertTrue(SettingsIndex.search("   ").isEmpty())
    }

    @Test
    fun popularRowsAllResolve() {
        assertEquals(8, SettingsIndex.popular.size)
    }

    @Test
    fun everyEntryIsWellFormed() {
        val seen = HashSet<Pair<String, String>>()
        for (e in SettingsIndex.entries) {
            assertTrue("blank title", e.title.isNotBlank())
            assertTrue("blank route: ${e.title}", e.route.isNotBlank())
            assertTrue("breadcrumb: ${e.title}", e.where.isNotBlank())
            assertTrue("duplicate: ${e.title}", seen.add(e.title to e.route))
        }
        assertTrue("index too small: ${SettingsIndex.entries.size}", SettingsIndex.entries.size >= 100)
    }

    @Test
    fun routesExist() {
        val known = setOf(
            Routes.HUB_APPEARANCE, Routes.HUB_CONNECTION, Routes.HUB_PROVIDER, Routes.HUB_ABOUT,
            Routes.APPEARANCE_COLOR, Routes.APPEARANCE_FONTS, Routes.APPEARANCE_SHAPE,
            Routes.APPEARANCE_HOME, Routes.APPEARANCE_SERVERS, Routes.APPEARANCE_MOTION,
            Routes.APPEARANCE_NEW_YEAR, Routes.APPEARANCE_SYSTEM, Routes.APPEARANCE_LAB, Routes.APPEARANCE_ROLES,
            Routes.LANGUAGE, Routes.PER_APP, Routes.DNS, Routes.IP_TYPE, Routes.PING,
            Routes.BACKUP, Routes.RULE_SETS, Routes.TUN_STACK, Routes.LOGS, Routes.ABOUT,
            Routes.VPN_HIDE,
        )
        for (e in SettingsIndex.entries) {
            assertTrue("unknown route for «${e.title}»: ${e.route}", e.route in known)
        }
    }
}
