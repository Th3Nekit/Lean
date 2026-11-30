package com.th3web.lean.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.data.AppearanceNorm
import com.th3web.lean.ui.screen.APP_ICON_OPTIONS

class AppIconWiringTest {
    private val manifest: String by lazy {
        val file = File("src/main/AndroidManifest.xml")
        assertTrue("cannot find the manifest from ${File(".").absolutePath}", file.isFile)
        file.readText()
    }

    private val manifestAliases: Set<String> by lazy {
        Regex("""<activity-alias\s+android:name="\.(\w+)"""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
    }

    @Test
    fun everyIconThePickerOffersHasAnAliasInTheManifest() {
        val missing = APP_ICON_OPTIONS.map { it.first }.filter { key ->
            val alias = AppIcon.aliasFor(key)?.substringAfterLast('.')
            alias == null || alias !in manifestAliases
        }
        assertEquals("picker options with no manifest alias", emptyList<String>(), missing)
    }

    @Test
    fun theManifestDeclaresNoLauncherAliasNothingCanSelect() {
        val offered = APP_ICON_OPTIONS.map { it.first }
            .mapNotNull { AppIcon.aliasFor(it)?.substringAfterLast('.') }
            .toSet()
        assertEquals("aliases nothing offers", emptySet<String>(), manifestAliases - offered)
    }

    /**
     * The default has to be first: [AppIcon.apply] falls back to the first entry for an
     * unknown variant, which is how a restored backup naming a variant this build dropped
     * still lands somewhere sensible.
     */
    @Test
    fun theDefaultVariantLeadsBothLists() {
        assertEquals(AppIcon.DEFAULT, APP_ICON_OPTIONS.first().first)
        assertEquals(AppIcon.DEFAULT, AppIcon.variants().first())
    }

    /**
     * The read path has to accept what the write path stores.
     *
     * This is the failure that hid the longest: choosing an icon wrote its key and the
     * launcher changed, so it looked like it worked — but [AppearanceNorm.appIcon] kept a
     * hand-maintained whitelist of three keys and turned everything else back into
     * "default" on the way out. The picker therefore drew its ring on the first tile
     * whatever you picked, and a restored backup silently lost the choice.
     */
    @Test
    fun everyVariantSurvivesBeingReadBack() {
        val lost = AppIcon.variants().filter { AppearanceNorm.appIcon(it) != it }
        assertEquals("variants the normaliser resets to default", emptyList<String>(), lost)
    }

    @Test
    fun theNormaliserKnowsExactlyTheVariantsThatExist() {
        assertEquals(AppIcon.variants().toSet(), AppearanceNorm.APP_ICON_KEYS)
    }

    @Test
    fun anythingElseStillFallsBackToTheDefault() {
        assertEquals(AppIcon.DEFAULT, AppearanceNorm.appIcon(null))
        assertEquals(AppIcon.DEFAULT, AppearanceNorm.appIcon(""))
        assertEquals(AppIcon.DEFAULT, AppearanceNorm.appIcon("from-a-newer-build"))
    }

    @Test
    fun noVariantIsListedTwice() {
        val keys = APP_ICON_OPTIONS.map { it.first }
        assertEquals(keys.size, keys.toSet().size)
        val labels = APP_ICON_OPTIONS.map { it.second }
        assertEquals("two variants share a name", labels.size, labels.toSet().size)
    }
}
