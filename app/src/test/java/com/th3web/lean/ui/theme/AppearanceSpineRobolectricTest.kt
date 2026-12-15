package com.th3web.lean.ui.theme

import android.app.Application
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.data.AppearancePresets
import com.th3web.lean.data.AppearanceRanges
import com.th3web.lean.data.Settings
import com.th3web.lean.data.decodeAppearance
import com.th3web.lean.data.encode
import com.th3web.lean.data.mergeInto

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppearanceSpineRobolectricTest {
    private fun spec(s: Settings, systemDark: Boolean = true) =
        s.appearanceSpec(systemDark = systemDark, nightNow = false, wallpaperSeed = null)

    @Test
    fun everyBuiltinLookResolvesAndAppliesWithoutThrowing() {
        AppearancePresets.all.forEach { preset ->
            val settings = preset.profile.mergeInto(Settings())
            val resolved = spec(settings)
            val palette = leanPalette(resolved)

            assertEquals(preset.name, resolved.light, palette.light)
            assertEquals(preset.name, resolved.amoled, palette.amoled)
            if (resolved.amoled && resolved.amoledDepth == "absolute") {
                assertEquals("${preset.name}: absolute AMOLED must be pure black", Color.Black, palette.background)
            }

            LeanAppearance.apply(resolved)
            leanShapes(resolved.corner)
            leanTypography(resolved)
        }
    }

    @Test
    fun everyThemeModeAndContrastStepResolves() {
        val modes = listOf("dark", "amoled", "light", "system")
        val depths = listOf("absolute", "soft")
        modes.forEach { mode ->
            depths.forEach { depth ->
                (AppearanceRanges.CONTRAST_MIN..AppearanceRanges.CONTRAST_MAX).forEach { contrast ->
                    listOf(true, false).forEach { systemDark ->
                        val resolved = spec(
                            Settings(themeMode = mode, amoledDepth = depth, contrastLevel = contrast),
                            systemDark = systemDark,
                        )
                        assertTrue(
                            "$mode/$depth/$contrast: \"system\" must already be resolved to a real canvas",
                            resolved.mode in setOf("dark", "amoled", "light"),
                        )
                        LeanAppearance.apply(resolved)
                    }
                }
            }
        }
    }

    @Test
    fun arbitraryAccentSeedsSynthesizeAUsablePalette() {
        val seeds = listOf(
            0xFF000000L, 0xFFFFFFFFL, 0xFFFF0000L, 0xFF00FF00L, 0xFF0000FFL,
            0xFF808080L, 0xFF1A1A1AL, 0xFFF3F4F7L, 0xFF7B2D8EL,
        )
        val chromas = listOf(
            AppearanceRanges.ACCENT_CHROMA_MIN,
            50,
            AppearanceRanges.ACCENT_CHROMA_MAX,
        )
        seeds.forEach { seed ->
            chromas.forEach { chroma ->
                listOf("dark", "amoled", "light").forEach { mode ->
                    val resolved = spec(
                        Settings(
                            themeMode = mode,
                            accentSource = "custom",
                            accentColor = seed,
                            accentChroma = chroma,
                        ),
                    )
                    val palette = leanPalette(resolved)
                    assertTrue(
                        "seed=${seed.toString(16)} chroma=$chroma mode=$mode: accent and its ink collapsed",
                        palette.scheme.primary != palette.scheme.onPrimary,
                    )
                    LeanAppearance.apply(resolved)
                }
            }
        }
    }

    @Test
    fun everyTypographyCombinationBuilds() {
        val families = listOf("unbounded", "onest", "system", "mono")
        val scales = listOf(90, 95, 100, 110, 120)
        val weights = listOf(-100, 0, 100)
        families.forEach { display ->
            families.forEach { body ->
                scales.forEach { scale ->
                    weights.forEach { weight ->
                        listOf(true, false).forEach { tabular ->
                            val resolved = spec(
                                Settings(
                                    fontDisplay = display,
                                    fontBody = body,
                                    textScale = scale,
                                    fontWeightDelta = weight,
                                    tabularNums = tabular,
                                ),
                            )
                            applyTypography(resolved)
                            val typography = leanTypography(resolved)
                            assertTrue(
                                "$display/$body/$scale/$weight: body size collapsed",
                                typography.bodyMedium.fontSize.value > 0f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theFiveCornerLaddersApplyAndIncreaseInRoundness() {
        val radii = listOf("sharp", "crisp", "normal", "soft", "round").map { style ->
            LeanCorner.apply(style)
            leanShapes(style)
            style to LeanCorner.CardRadius.value
        }
        radii.zipWithNext { (leftName, left), (rightName, right) ->
            assertTrue("$leftName must be sharper than $rightName ($left vs $right)", left < right)
        }
        LeanCorner.apply("normal")
    }

    @Test
    fun extremeNumericKnobsStayInsideTheirRangesAfterResolution() {
        val wild = Settings(
            contrastLevel = 99,
            accentChroma = -50,
            surfaceTint = 999,
            selectionWash = -7,
            quickPeek = 42,
            textScale = 3,
            heroSize = 1_000,
        )
        val resolved = spec(wild)
        assertTrue(resolved.contrastLevel in AppearanceRanges.CONTRAST_MIN..AppearanceRanges.CONTRAST_MAX)
        assertTrue(resolved.quickPeek in AppearanceRanges.QUICK_PEEK_MIN..AppearanceRanges.QUICK_PEEK_MAX)
        assertTrue("text scale snaps to a real step", resolved.textScale in AppearanceRanges.TEXT_SCALE_STEPS)
        assertTrue("hero size snaps to a real step", resolved.heroSize in AppearanceRanges.HERO_SIZE_STEPS)
        assertTrue("surface tint is a fraction after resolution", resolved.surfaceTint in 0f..0.20f)
        assertTrue("selection wash is a fraction after resolution", resolved.selectionWash in 0f..0.25f)
        LeanAppearance.apply(resolved)
        leanTypography(resolved)
    }

    @Test
    fun newYearThemeUsesSnowBackdropAndRoundTripsAppearanceCode() {
        val preset = AppearancePresets.NewYear
        assertEquals("snow", preset.profile.bgStyle)
        assertTrue(preset.profile.nySnow)
        assertTrue(preset.profile.nyGarland)
        assertTrue(preset.profile.nyFrost)
        val settings = preset.profile.mergeInto(Settings())
        val resolved = spec(settings)
        assertEquals("snow", resolved.bgStyle)
        assertTrue(resolved.nySnow)
        assertTrue(resolved.nyGarland)
        assertTrue(resolved.nyFrost)
        val palette = leanPalette(resolved)
        assertTrue(palette.scheme.primary != palette.scheme.onPrimary)
        val decoded = decodeAppearance(preset.profile.encode())
        assertEquals(preset.profile, decoded)
    }

    @Test
    fun festiveControlsToggleIndependentlyAndClampOutOfRangeValues() {
        val custom = Settings(
            bgStyle = "image",
            nySnow = true,
            nySnowDensity = 999,
            nySnowSize = 5,
            nySnowSpeed = 500,
            nySnowWind = -20,
            nyGarland = false,
            nyGarlandStyle = "unknown",
            nyGarlandMode = "strobe",
            nyGarlandBrightness = 1,
            nyFrost = true,
        )
        val resolved = spec(custom)
        assertEquals("image", resolved.bgStyle)
        assertTrue(resolved.nySnow)
        assertTrue(!resolved.nyGarland)
        assertTrue(resolved.nyFrost)
        assertEquals(AppearanceRanges.NY_SNOW_DENSITY_MAX, resolved.nySnowDensity)
        assertEquals(AppearanceRanges.NY_SNOW_SIZE_MIN, resolved.nySnowSize)
        assertEquals(AppearanceRanges.NY_SNOW_SPEED_MAX, resolved.nySnowSpeed)
        assertEquals(AppearanceRanges.NY_SNOW_WIND_MIN, resolved.nySnowWind)
        assertEquals("warm", resolved.nyGarlandStyle)
        assertEquals("twinkle", resolved.nyGarlandMode)
        assertEquals(AppearanceRanges.NY_GARLAND_BRIGHTNESS_MIN, resolved.nyGarlandBrightness)
        assertTrue(bulbIntensity("steady", 0, 12, 0f) in 0f..1f)
        assertTrue(bulbIntensity("wave", 3, 12, 1.5f) in 0f..1f)
        assertTrue(bulbIntensity("twinkle", 7, 12, 2.3f) in 0f..1f)
    }
}
