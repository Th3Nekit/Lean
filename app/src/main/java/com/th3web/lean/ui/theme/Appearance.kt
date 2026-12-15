package com.th3web.lean.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import com.th3web.lean.data.AppearanceNorm
import com.th3web.lean.data.AppearanceRanges
import com.th3web.lean.data.Settings
import com.th3web.lean.data.SettingsDefaults
import java.util.Calendar

@Immutable
data class AppearanceSpec(
    val mode: String = "dark",
    val amoledDepth: String = "absolute",
    val contrastLevel: Int = 0,
    val accent: LeanAccent = LeanAccents.Steel,
    val accentSeed: Long = SettingsDefaults.ACCENT_LEGACY_DEFAULT,
    val surfaceTint: Float = LeanNeutralTintAmount,
    val connectedAccent: Boolean = false,
    val connectedVetoed: Boolean = false,
    val errorColor: String = "coral",
    val wordmarkAccent: Boolean = true,
    val roleOverrides: Map<String, Long> = emptyMap(),
    val fontDisplay: String = "unbounded",
    val fontBody: String = "onest",
    val textScale: Int = 100,
    val fontWeightDelta: Int = 0,
    val tabularNums: Boolean = true,
    val sectionCaps: Boolean = true,
    val corner: String = "normal",
    val density: String = "normal",
    val outlineWeight: String = "thin",
    val showDividers: Boolean = true,
    val dividerIndent: String = "inset",
    val cardShadow: String = "soft",
    val heroStyle: String = "ring",
    val heroSize: Int = 100,
    val heroGlyph: String = "power",
    val heroBreath: Boolean = true,
    val heroFloating: Boolean = false,
    val trafficRow: String = "large",
    val quickPeek: Int = SettingsDefaults.QUICK_PEEK,
    val homeBlocks: Int = SettingsDefaults.HOME_BLOCKS,
    val currentServerLabel: String = "name",
    val latencyPalette: String = "accent",
    val latT1: Int = SettingsDefaults.LAT_T1,
    val latT2: Int = SettingsDefaults.LAT_T2,
    val latT3: Int = SettingsDefaults.LAT_T3,
    val latencyMeter: String = "bars_ms",
    val showTags: Boolean = true,
    val serverTagKinds: String = SettingsDefaults.SERVER_TAG_KINDS,
    val serverRow: String = "normal",
    val selectionCue: String = "both",
    val selectionWash: Float = SettingsDefaults.SELECTION_WASH / 100f,
    val motionLevel: String = "normal",
    val respectSystemAnimations: Boolean = true,
    val bannerSheen: Boolean = true,
    val colorCrossfade: Boolean = true,
    val haptics: String = "normal",
    val bgStyle: String = "flat",
    val bgImageDim: Int = SettingsDefaults.BG_IMAGE_DIM,
    val bgImageBlur: Int = SettingsDefaults.BG_IMAGE_BLUR,
    val bgImageSaturation: Int = SettingsDefaults.BG_IMAGE_SATURATION,
    val bgImageZoom: Int = SettingsDefaults.BG_IMAGE_ZOOM,
    val bgImageAlign: String = SettingsDefaults.BG_IMAGE_ALIGN,
    val glassPanels: Boolean = false,
    val glassTint: Int = SettingsDefaults.GLASS_TINT,
    val nySnow: Boolean = false,
    val nySnowDensity: Int = SettingsDefaults.NY_SNOW_DENSITY,
    val nySnowSize: Int = SettingsDefaults.NY_SNOW_SIZE,
    val nySnowSpeed: Int = SettingsDefaults.NY_SNOW_SPEED,
    val nySnowWind: Int = SettingsDefaults.NY_SNOW_WIND,
    val nyGarland: Boolean = false,
    val nyGarlandStyle: String = SettingsDefaults.NY_GARLAND_STYLE,
    val nyGarlandMode: String = SettingsDefaults.NY_GARLAND_MODE,
    val nyGarlandBrightness: Int = SettingsDefaults.NY_GARLAND_BRIGHTNESS,
    val nyFrost: Boolean = false,
    val sysbarInk: String = "auto",
    val splashTheme: Boolean = true,
) {
    val light: Boolean get() = mode == "light"
    val amoled: Boolean get() = mode == "amoled"

    val motionEnabled: Boolean get() = motionLevel != "off"

    val motionScale: Float
        get() = when (motionLevel) {
            "off" -> 0f
            "calm" -> 1.4f
            "lively" -> 0.7f
            else -> 1f
        }

    val heroScale: Float get() = heroSize / 100f

    companion object {
        val Default = AppearanceSpec()
    }
}

object HomeBlock {
    const val SUBSCRIPTION = 1
    const val QUICK_PICK = 2
    const val CONNECTION_TEST = 4
    const val BANNER = 8
}

fun Settings.appearanceSpec(
    systemDark: Boolean,
    nightNow: Boolean,
    wallpaperSeed: Long?,
): AppearanceSpec {
    val chosen = if (themeMode == "system") {
        if (systemDark) "dark" else "light"
    } else {
        themeMode
    }
    val mode = if (nightNow) themeSchedMode else chosen
    val onLight = mode == "light"

    val seed = if (accentSource == "wallpaper") wallpaperSeed ?: accentColor else accentColor
    val accent = LeanAccents.resolve(seed, accentChroma)

    val tint = AppearanceNorm.surfaceTint(surfaceTint)
    val tintPercent = when {
        mode == "amoled" && !amoledTint -> 0
        onLight -> tint.coerceAtMost(AppearanceRanges.SURFACE_TINT_MAX_LIGHT)
        else -> tint
    }

    val wantsAccent = connectedMode == "accent"
    val vetoed = wantsAccent && accentClashesWithError(accent.primary, errorColor)

    val washed = selectionCue == "wash" || selectionCue == "both"

    return AppearanceSpec(
        mode = mode,
        amoledDepth = amoledDepth,
        contrastLevel = AppearanceNorm.contrastLevel(contrastLevel),
        accent = accent,
        accentSeed = seed,
        surfaceTint = tintPercent / 100f,
        connectedAccent = wantsAccent && !vetoed,
        connectedVetoed = vetoed,
        errorColor = errorColor,
        wordmarkAccent = wordmarkAccent,
        roleOverrides = roleOverrides,
        fontDisplay = fontDisplay,
        fontBody = fontBody,
        textScale = AppearanceNorm.textScale(textScale),
        fontWeightDelta = AppearanceNorm.fontWeightDelta(fontWeightDelta),
        tabularNums = tabularNums,
        sectionCaps = sectionCaps,
        corner = cornerStyle,
        density = uiDensity,
        outlineWeight = outlineWeight,
        showDividers = showDividers,
        dividerIndent = dividerIndent,
        cardShadow = cardShadow,
        heroStyle = heroStyle,
        heroSize = AppearanceNorm.heroSize(heroSize),
        heroGlyph = heroGlyph,
        heroBreath = heroBreath,
        heroFloating = heroFloating,
        trafficRow = trafficRow,
        quickPeek = AppearanceNorm.quickPeek(quickPeek),
        homeBlocks = homeBlocks,
        currentServerLabel = currentServerLabel,
        latencyPalette = latencyPalette,
        latT1 = latT1,
        latT2 = latT2,
        latT3 = latT3,
        latencyMeter = latencyMeter,
        showTags = showTags,
        serverTagKinds = AppearanceNorm.serverTagKinds(serverTagKinds),
        serverRow = serverRow,
        selectionCue = selectionCue,
        selectionWash = if (washed) AppearanceNorm.selectionWash(selectionWash) / 100f else 0f,
        motionLevel = motionLevel,
        respectSystemAnimations = respectSystemAnimations,
        bannerSheen = bannerSheen,
        colorCrossfade = colorCrossfade == "on",
        haptics = haptics,
        bgStyle = bgStyle,
        bgImageDim = AppearanceNorm.bgImageDim(bgImageDim),
        bgImageBlur = AppearanceNorm.bgImageBlur(bgImageBlur),
        bgImageSaturation = AppearanceNorm.bgImageSaturation(bgImageSaturation),
        bgImageZoom = AppearanceNorm.bgImageZoom(bgImageZoom),
        bgImageAlign = AppearanceNorm.bgImageAlign(bgImageAlign),
        glassPanels = glassPanels,
        glassTint = AppearanceNorm.glassTint(glassTint),
        nySnow = nySnow,
        nySnowDensity = AppearanceNorm.nySnowDensity(nySnowDensity),
        nySnowSize = AppearanceNorm.nySnowSize(nySnowSize),
        nySnowSpeed = AppearanceNorm.nySnowSpeed(nySnowSpeed),
        nySnowWind = AppearanceNorm.nySnowWind(nySnowWind),
        nyGarland = nyGarland,
        nyGarlandStyle = AppearanceNorm.nyGarlandStyle(nyGarlandStyle),
        nyGarlandMode = AppearanceNorm.nyGarlandMode(nyGarlandMode),
        nyGarlandBrightness = AppearanceNorm.nyGarlandBrightness(nyGarlandBrightness),
        nyFrost = nyFrost,
        sysbarInk = sysbarInk,
        splashTheme = splashTheme,
    )
}

object LeanAppearance {
    private var applied: AppearanceSpec? = null

    var current by mutableStateOf(AppearanceSpec.Default)
        private set

    fun apply(spec: AppearanceSpec) {
        if (spec == applied) return
        applied = spec
        current = spec
        LeanColors.adopt(leanPalette(spec))
        LeanCorner.apply(spec.corner)
        applyTypography(spec)
        LeanMetrics.apply(spec)
        LeanOptions.apply(spec)
    }
}

object LeanMetrics {
    var badgeSize by mutableStateOf(38.dp)
    var rowPadV by mutableStateOf(12.dp)
    var groupGap by mutableStateOf(14.dp)
    var sectionPad by mutableStateOf(16.dp)

    var outlineWidth by mutableStateOf(1.dp)

    var dividerIndent by mutableStateOf(62.dp)

    var shadowElevation by mutableStateOf(2.dp)

    var selectionStripeWidth by mutableStateOf(4.dp)
    var selectionStripeHeight by mutableStateOf(32.dp)

    var selectionWash by mutableStateOf(SettingsDefaults.SELECTION_WASH / 100f)

    var accentBorderAlpha by mutableStateOf(0.40f)

    var heroScale by mutableStateOf(1f)

    var serverRowPadV by mutableStateOf(11.dp)
    var serverRowGap by mutableStateOf(8.dp)

    internal fun apply(spec: AppearanceSpec) {
        val badge = when (spec.density) {
            "compact" -> 34.dp
            "comfortable" -> 44.dp
            else -> 38.dp
        }
        badgeSize = badge
        rowPadV = when (spec.density) {
            "compact" -> 10.dp
            "comfortable" -> 16.dp
            else -> 12.dp
        }
        groupGap = when (spec.density) {
            "compact" -> 10.dp
            "comfortable" -> 18.dp
            else -> 14.dp
        }
        sectionPad = when (spec.density) {
            "compact" -> 12.dp
            "comfortable" -> 20.dp
            else -> 16.dp
        }
        outlineWidth = when (spec.outlineWeight) {
            "none" -> 0.dp
            "strong" -> 1.5.dp
            else -> 1.dp
        }
        dividerIndent = if (spec.dividerIndent == "full") 0.dp else badge + 24.dp
        shadowElevation = when (spec.cardShadow) {
            "none" -> 0.dp
            "deep" -> 6.dp
            else -> 2.dp
        }
        val striped = spec.selectionCue == "stripe" || spec.selectionCue == "both"
        selectionStripeWidth = if (striped) 4.dp else 0.dp
        selectionWash = spec.selectionWash
        heroScale = spec.heroScale
        serverRowPadV = when (spec.serverRow) {
            "compact" -> 8.dp
            "detailed" -> 16.dp
            else -> 11.dp
        }
        serverRowGap = when (spec.serverRow) {
            "compact" -> 6.dp
            "detailed" -> 10.dp
            else -> 8.dp
        }
    }
}

object LeanOptions {
    var showDividers by mutableStateOf(true)
    var sectionCaps by mutableStateOf(true)

    var textScale by mutableStateOf(100)

    var heroStyle by mutableStateOf("ring")
    var heroGlyph by mutableStateOf("power")
    var heroBreath by mutableStateOf(true)
    var heroFloating by mutableStateOf(false)
    var trafficRow by mutableStateOf("large")
    var quickPeek by mutableStateOf(SettingsDefaults.QUICK_PEEK)
    var homeBlocks by mutableStateOf(SettingsDefaults.HOME_BLOCKS)
    var currentServerLabel by mutableStateOf("name")

    val showSubscriptionBlock: Boolean get() = (homeBlocks and HomeBlock.SUBSCRIPTION) != 0
    val showQuickPickBlock: Boolean get() = (homeBlocks and HomeBlock.QUICK_PICK) != 0
    val showConnectionTestBlock: Boolean get() = (homeBlocks and HomeBlock.CONNECTION_TEST) != 0
    val showBannerBlock: Boolean get() = (homeBlocks and HomeBlock.BANNER) != 0

    var latencyPalette by mutableStateOf("accent")
    var latT1 by mutableStateOf(SettingsDefaults.LAT_T1)
    var latT2 by mutableStateOf(SettingsDefaults.LAT_T2)
    var latT3 by mutableStateOf(SettingsDefaults.LAT_T3)
    var latencyMeter by mutableStateOf("bars_ms")
    var showTags by mutableStateOf(true)
    var serverTagKinds by mutableStateOf(SettingsDefaults.SERVER_TAG_KINDS)
    var serverRow by mutableStateOf("normal")
    var selectionCue by mutableStateOf("both")

    var motionLevel by mutableStateOf("normal")

    var motionDurationScale by mutableStateOf(1f)

    var respectSystemAnimations by mutableStateOf(true)
    var bannerSheen by mutableStateOf(true)
    var colorCrossfade by mutableStateOf(true)
    var haptics by mutableStateOf("normal")

    var bgStyle by mutableStateOf("flat")
    var bgImageDim by mutableStateOf(SettingsDefaults.BG_IMAGE_DIM)
    var bgImageBlur by mutableStateOf(SettingsDefaults.BG_IMAGE_BLUR)
    var bgImageSaturation by mutableStateOf(SettingsDefaults.BG_IMAGE_SATURATION)
    var bgImageZoom by mutableStateOf(SettingsDefaults.BG_IMAGE_ZOOM)
    var bgImageAlign by mutableStateOf(SettingsDefaults.BG_IMAGE_ALIGN)
    var glassPanels by mutableStateOf(false)
    var glassTint by mutableStateOf(SettingsDefaults.GLASS_TINT)
    var nySnow by mutableStateOf(false)
    var nySnowDensity by mutableStateOf(SettingsDefaults.NY_SNOW_DENSITY)
    var nySnowSize by mutableStateOf(SettingsDefaults.NY_SNOW_SIZE)
    var nySnowSpeed by mutableStateOf(SettingsDefaults.NY_SNOW_SPEED)
    var nySnowWind by mutableStateOf(SettingsDefaults.NY_SNOW_WIND)
    var nyGarland by mutableStateOf(false)
    var nyGarlandStyle by mutableStateOf(SettingsDefaults.NY_GARLAND_STYLE)
    var nyGarlandMode by mutableStateOf(SettingsDefaults.NY_GARLAND_MODE)
    var nyGarlandBrightness by mutableStateOf(SettingsDefaults.NY_GARLAND_BRIGHTNESS)
    var nyFrost by mutableStateOf(false)

    var sysbarInk by mutableStateOf("auto")

    internal fun apply(spec: AppearanceSpec) {
        showDividers = spec.showDividers
        sectionCaps = spec.sectionCaps
        textScale = spec.textScale

        heroStyle = spec.heroStyle
        heroGlyph = spec.heroGlyph
        heroBreath = spec.heroBreath
        heroFloating = spec.heroFloating
        trafficRow = spec.trafficRow
        quickPeek = spec.quickPeek
        homeBlocks = spec.homeBlocks
        currentServerLabel = spec.currentServerLabel

        latencyPalette = spec.latencyPalette
        latT1 = spec.latT1
        latT2 = spec.latT2
        latT3 = spec.latT3
        latencyMeter = spec.latencyMeter
        showTags = spec.showTags
        serverTagKinds = spec.serverTagKinds
        serverRow = spec.serverRow
        selectionCue = spec.selectionCue

        motionLevel = spec.motionLevel
        motionDurationScale = spec.motionScale
        respectSystemAnimations = spec.respectSystemAnimations
        bannerSheen = spec.bannerSheen
        colorCrossfade = spec.colorCrossfade
        haptics = spec.haptics

        bgStyle = spec.bgStyle
        bgImageDim = spec.bgImageDim
        bgImageBlur = spec.bgImageBlur
        bgImageSaturation = spec.bgImageSaturation
        bgImageZoom = spec.bgImageZoom
        bgImageAlign = spec.bgImageAlign
        glassPanels = spec.glassPanels
        glassTint = spec.glassTint
        nySnow = spec.nySnow
        nySnowDensity = spec.nySnowDensity
        nySnowSize = spec.nySnowSize
        nySnowSpeed = spec.nySnowSpeed
        nySnowWind = spec.nySnowWind
        nyGarland = spec.nyGarland
        nyGarlandStyle = spec.nyGarlandStyle
        nyGarlandMode = spec.nyGarlandMode
        nyGarlandBrightness = spec.nyGarlandBrightness
        nyFrost = spec.nyFrost
        sysbarInk = spec.sysbarInk
    }
}

internal fun nightWindowIncludes(now: Int, from: Int, to: Int): Boolean = when {
    from == to -> false
    from < to -> now in from until to
    else -> now >= from || now < to
}

internal fun nightWindowNow(s: Settings): Boolean =
    s.themeSchedule && nightWindowIncludes(minuteOfDay(), s.themeSchedFrom, s.themeSchedTo)

@Composable
fun rememberNightWindow(s: Settings): Boolean {
    val enabled = s.themeSchedule
    val from = s.themeSchedFrom
    val to = s.themeSchedTo
    var inWindow by remember { mutableStateOf(nightWindowNow(s)) }
    LaunchedEffect(enabled, from, to) {
        inWindow = enabled && nightWindowIncludes(minuteOfDay(), from, to)
        while (enabled) {
            delay(millisToNextMinute())
            inWindow = nightWindowIncludes(minuteOfDay(), from, to)
        }
    }
    return inWindow
}

private fun minuteOfDay(): Int {
    val c = Calendar.getInstance()
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

private fun millisToNextMinute(): Long =
    (60_000L - System.currentTimeMillis() % 60_000L).coerceAtLeast(1_000L)

internal fun wallpaperSeedOrNull(context: Context, s: Settings): Long? {
    if (s.accentSource != "wallpaper") return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
    return wallpaperPrimary(context)
}

@RequiresApi(Build.VERSION_CODES.O_MR1)
private fun wallpaperPrimary(context: Context): Long? = runCatching {
    WallpaperManager.getInstance(context)
        ?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        ?.primaryColor
        ?.toArgb()
        ?.toLong()
        ?.and(0xFFFFFFFFL)
}.getOrNull()

@Composable
fun rememberWallpaperSeed(s: Settings): Long? {
    if (s.accentSource != "wallpaper") return null
    val context = LocalContext.current
    var seed by remember(context) { mutableStateOf(wallpaperSeedOrNull(context, s)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        seed = wallpaperSeedOrNull(context, s)
    }
    return seed
}
