package com.th3web.lean.data

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.abs

@Serializable
data class AppearanceProfile(
    val themeMode: String = "dark",
    val themeSchedule: Boolean = false,
    val themeSchedFrom: Int = SettingsDefaults.THEME_SCHED_FROM,
    val themeSchedTo: Int = SettingsDefaults.THEME_SCHED_TO,
    val themeSchedMode: String = "amoled",
    val contrastLevel: Int = 0,
    val amoledDepth: String = "absolute",
    val amoledTint: Boolean = false,
    val accentSource: String = "preset",
    val accentColor: Long = SettingsDefaults.ACCENT_LEGACY_DEFAULT,
    val accentChroma: Int = SettingsDefaults.ACCENT_CHROMA,
    val surfaceTint: Int = SettingsDefaults.SURFACE_TINT,
    val connectedMode: String = "sage",
    val errorColor: String = "coral",
    val wordmarkAccent: Boolean = true,
    val roleOverrides: Map<String, Long> = emptyMap(),
    val fontDisplay: String = "unbounded",
    val fontBody: String = "onest",
    val textScale: Int = 100,
    val fontWeightDelta: Int = 0,
    val tabularNums: Boolean = true,
    val sectionCaps: Boolean = true,
    val cornerStyle: String = "normal",
    val uiDensity: String = "normal",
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
    val selectionWash: Int = SettingsDefaults.SELECTION_WASH,
    val motionLevel: String = "normal",
    val respectSystemAnimations: Boolean = true,
    val bannerSheen: Boolean = true,
    val colorCrossfade: String = "on",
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
    companion object {
        val Default = AppearanceProfile()
    }
}

@Serializable
data class NamedAppearance(
    val name: String,
    val profile: AppearanceProfile = AppearanceProfile(),
)

fun Settings.toAppearanceProfile(): AppearanceProfile = AppearanceProfile(
    themeMode = themeMode,
    themeSchedule = themeSchedule,
    themeSchedFrom = themeSchedFrom,
    themeSchedTo = themeSchedTo,
    themeSchedMode = themeSchedMode,
    contrastLevel = contrastLevel,
    amoledDepth = amoledDepth,
    amoledTint = amoledTint,
    accentSource = accentSource,
    accentColor = accentColor,
    accentChroma = accentChroma,
    surfaceTint = surfaceTint,
    connectedMode = connectedMode,
    errorColor = errorColor,
    wordmarkAccent = wordmarkAccent,
    roleOverrides = roleOverrides,
    fontDisplay = fontDisplay,
    fontBody = fontBody,
    textScale = textScale,
    fontWeightDelta = fontWeightDelta,
    tabularNums = tabularNums,
    sectionCaps = sectionCaps,
    cornerStyle = cornerStyle,
    uiDensity = uiDensity,
    outlineWeight = outlineWeight,
    showDividers = showDividers,
    dividerIndent = dividerIndent,
    cardShadow = cardShadow,
    heroStyle = heroStyle,
    heroSize = heroSize,
    heroGlyph = heroGlyph,
    heroBreath = heroBreath,
    heroFloating = heroFloating,
    trafficRow = trafficRow,
    quickPeek = quickPeek,
    homeBlocks = homeBlocks,
    currentServerLabel = currentServerLabel,
    latencyPalette = latencyPalette,
    latT1 = latT1,
    latT2 = latT2,
    latT3 = latT3,
    latencyMeter = latencyMeter,
    showTags = showTags,
    serverTagKinds = serverTagKinds,
    serverRow = serverRow,
    selectionCue = selectionCue,
    selectionWash = selectionWash,
    motionLevel = motionLevel,
    respectSystemAnimations = respectSystemAnimations,
    bannerSheen = bannerSheen,
    colorCrossfade = colorCrossfade,
    haptics = haptics,
    bgStyle = bgStyle,
    bgImageDim = bgImageDim,
    bgImageBlur = bgImageBlur,
    bgImageSaturation = bgImageSaturation,
    bgImageZoom = bgImageZoom,
    bgImageAlign = bgImageAlign,
    glassPanels = glassPanels,
    glassTint = glassTint,
    nySnow = nySnow,
    nySnowDensity = nySnowDensity,
    nySnowSize = nySnowSize,
    nySnowSpeed = nySnowSpeed,
    nySnowWind = nySnowWind,
    nyGarland = nyGarland,
    nyGarlandStyle = nyGarlandStyle,
    nyGarlandMode = nyGarlandMode,
    nyGarlandBrightness = nyGarlandBrightness,
    nyFrost = nyFrost,
    sysbarInk = sysbarInk,
    splashTheme = splashTheme,
)

fun AppearanceProfile.mergeInto(s: Settings): Settings = s.copy(
    themeMode = themeMode,
    themeSchedule = themeSchedule,
    themeSchedFrom = themeSchedFrom,
    themeSchedTo = themeSchedTo,
    themeSchedMode = themeSchedMode,
    contrastLevel = contrastLevel,
    amoledDepth = amoledDepth,
    amoledTint = amoledTint,
    accentSource = accentSource,
    accentColor = accentColor,
    accentChroma = accentChroma,
    surfaceTint = surfaceTint,
    connectedMode = connectedMode,
    errorColor = errorColor,
    wordmarkAccent = wordmarkAccent,
    roleOverrides = roleOverrides,
    fontDisplay = fontDisplay,
    fontBody = fontBody,
    textScale = textScale,
    fontWeightDelta = fontWeightDelta,
    tabularNums = tabularNums,
    sectionCaps = sectionCaps,
    cornerStyle = cornerStyle,
    uiDensity = uiDensity,
    outlineWeight = outlineWeight,
    showDividers = showDividers,
    dividerIndent = dividerIndent,
    cardShadow = cardShadow,
    heroStyle = heroStyle,
    heroSize = heroSize,
    heroGlyph = heroGlyph,
    heroBreath = heroBreath,
    trafficRow = trafficRow,
    quickPeek = quickPeek,
    homeBlocks = homeBlocks,
    currentServerLabel = currentServerLabel,
    latencyPalette = latencyPalette,
    latT1 = latT1,
    latT2 = latT2,
    latT3 = latT3,
    latencyMeter = latencyMeter,
    showTags = showTags,
    serverTagKinds = serverTagKinds,
    serverRow = serverRow,
    selectionCue = selectionCue,
    selectionWash = selectionWash,
    motionLevel = motionLevel,
    respectSystemAnimations = respectSystemAnimations,
    bannerSheen = bannerSheen,
    colorCrossfade = colorCrossfade,
    haptics = haptics,
    bgStyle = bgStyle,
    bgImageDim = bgImageDim,
    bgImageBlur = bgImageBlur,
    bgImageSaturation = bgImageSaturation,
    bgImageZoom = bgImageZoom,
    bgImageAlign = bgImageAlign,
    nySnow = nySnow,
    nySnowDensity = nySnowDensity,
    nySnowSize = nySnowSize,
    nySnowSpeed = nySnowSpeed,
    nySnowWind = nySnowWind,
    nyGarland = nyGarland,
    nyGarlandStyle = nyGarlandStyle,
    nyGarlandMode = nyGarlandMode,
    nyGarlandBrightness = nyGarlandBrightness,
    nyFrost = nyFrost,
    sysbarInk = sysbarInk,
    splashTheme = splashTheme,
)

fun AppearanceProfile.sanitized(): AppearanceProfile {
    val t1 = AppearanceNorm.latT1(latT1)
    val t2 = AppearanceNorm.latT2(latT2, t1)
    return copy(
        themeMode = AppearanceNorm.themeMode(themeMode),
        themeSchedFrom = AppearanceNorm.minuteOfDay(themeSchedFrom, SettingsDefaults.THEME_SCHED_FROM),
        themeSchedTo = AppearanceNorm.minuteOfDay(themeSchedTo, SettingsDefaults.THEME_SCHED_TO),
        themeSchedMode = AppearanceNorm.themeSchedMode(themeSchedMode),
        contrastLevel = AppearanceNorm.contrastLevel(contrastLevel),
        amoledDepth = AppearanceNorm.amoledDepth(amoledDepth),
        accentSource = AppearanceNorm.accentSource(accentSource),
        accentColor = AppearanceNorm.opaque(accentColor),
        accentChroma = AppearanceNorm.accentChroma(accentChroma),
        surfaceTint = AppearanceNorm.surfaceTint(surfaceTint),
        connectedMode = AppearanceNorm.connectedMode(connectedMode),
        errorColor = AppearanceNorm.errorColor(errorColor),
        roleOverrides = AppearanceNorm.roleOverrides(roleOverrides),
        fontDisplay = AppearanceNorm.fontFamily(fontDisplay, "unbounded"),
        fontBody = AppearanceNorm.fontFamily(fontBody, "onest"),
        textScale = AppearanceNorm.textScale(textScale),
        fontWeightDelta = AppearanceNorm.fontWeightDelta(fontWeightDelta),
        cornerStyle = AppearanceNorm.cornerStyle(cornerStyle),
        uiDensity = AppearanceNorm.uiDensity(uiDensity),
        outlineWeight = AppearanceNorm.outlineWeight(outlineWeight),
        dividerIndent = AppearanceNorm.dividerIndent(dividerIndent),
        cardShadow = AppearanceNorm.cardShadow(cardShadow),
        heroStyle = AppearanceNorm.heroStyle(heroStyle),
        heroSize = AppearanceNorm.heroSize(heroSize),
        heroGlyph = AppearanceNorm.heroGlyph(heroGlyph),
        trafficRow = AppearanceNorm.trafficRow(trafficRow),
        quickPeek = AppearanceNorm.quickPeek(quickPeek),
        homeBlocks = AppearanceNorm.homeBlocks(homeBlocks),
        currentServerLabel = AppearanceNorm.currentServerLabel(currentServerLabel),
        latencyPalette = AppearanceNorm.latencyPalette(latencyPalette),
        latT1 = t1,
        latT2 = t2,
        latT3 = AppearanceNorm.latT3(latT3, t2),
        latencyMeter = AppearanceNorm.latencyMeter(latencyMeter),
        serverRow = AppearanceNorm.serverRow(serverRow),
        selectionCue = AppearanceNorm.selectionCue(selectionCue),
        selectionWash = AppearanceNorm.selectionWash(selectionWash),
        motionLevel = AppearanceNorm.motionLevel(motionLevel),
        colorCrossfade = AppearanceNorm.colorCrossfade(colorCrossfade),
        haptics = AppearanceNorm.haptics(haptics),
        bgStyle = AppearanceNorm.bgStyle(bgStyle),
        bgImageDim = AppearanceNorm.bgImageDim(bgImageDim),
        nySnowDensity = AppearanceNorm.nySnowDensity(nySnowDensity),
        nySnowSize = AppearanceNorm.nySnowSize(nySnowSize),
        nySnowSpeed = AppearanceNorm.nySnowSpeed(nySnowSpeed),
        nySnowWind = AppearanceNorm.nySnowWind(nySnowWind),
        nyGarlandStyle = AppearanceNorm.nyGarlandStyle(nyGarlandStyle),
        nyGarlandMode = AppearanceNorm.nyGarlandMode(nyGarlandMode),
        nyGarlandBrightness = AppearanceNorm.nyGarlandBrightness(nyGarlandBrightness),
        sysbarInk = AppearanceNorm.sysbarInk(sysbarInk),
    )
}

object AppearancePresets {
    val Steel = NamedAppearance("Сталь·Ночь", AppearanceProfile.Default)

    val NewYear = NamedAppearance(
        "Новогодняя",
        AppearanceProfile(
            themeMode = "dark",
            accentColor = 0xFFA4D4EBL,
            surfaceTint = 14,
            connectedMode = "sage",
            errorColor = "crimson",
            cornerStyle = "soft",
            bgStyle = "snow",
            heroBreath = true,
            nySnow = true,
            nyGarland = true,
            nyFrost = true,
        ),
    )

    val Midnight = NamedAppearance(
        "Полночь",
        AppearanceProfile(
            themeMode = "amoled",
            accentColor = 0xFFC6CAD3L,
            contrastLevel = 1,
            cornerStyle = "crisp",
        ),
    )

    val Paper = NamedAppearance(
        "Бумага",
        AppearanceProfile(
            themeMode = "light",
            accentColor = 0xFFB1C4E6L,
            cornerStyle = "soft",
            textScale = 110,
        ),
    )

    val Terminal = NamedAppearance(
        "Терминал",
        AppearanceProfile(
            themeMode = "amoled",
            accentColor = 0xFF98D1A6L,
            surfaceTint = 0,
            cornerStyle = "sharp",
            fontDisplay = "mono",
            fontBody = "mono",
            latencyPalette = "traffic",
            motionLevel = "off",
        ),
    )

    val Soft = NamedAppearance(
        "Мягкий",
        AppearanceProfile(
            accentColor = 0xFFC9BFE8L,
            cornerStyle = "round",
            uiDensity = "comfortable",
        ),
    )

    val Contrast = NamedAppearance(
        "Контраст",
        AppearanceProfile(
            contrastLevel = 2,
            outlineWeight = "strong",
            textScale = 120,
            motionLevel = "off",
        ),
    )

    val Warm = NamedAppearance(
        "Тепло",
        AppearanceProfile(
            accentColor = 0xFFDCC18CL,
            surfaceTint = 16,
            cornerStyle = "soft",
        ),
    )

    val all: List<NamedAppearance> = listOf(Steel, NewYear, Midnight, Paper, Terminal, Soft, Contrast, Warm)
}

const val APPEARANCE_CODE_PREFIX = "LEAN1:"

fun AppearanceProfile.encode(): String {
    val json = appearanceJson.encodeToString(this).toByteArray(Charsets.UTF_8)
    val packed = deflate(json)
    return APPEARANCE_CODE_PREFIX + Base64.encodeToString(
        packed,
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
    )
}

fun decodeAppearance(code: String): AppearanceProfile? {
    val trimmed = code.trim()
    if (!trimmed.startsWith(APPEARANCE_CODE_PREFIX)) return null
    val body = trimmed.removePrefix(APPEARANCE_CODE_PREFIX).filterNot { it.isWhitespace() }
    if (body.isEmpty() || body.length > MAX_CODE_BODY) return null
    val packed = runCatching {
        Base64.decode(body, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
    val json = inflate(packed) ?: return null
    return runCatching {
        appearanceJson.decodeFromString<AppearanceProfile>(json.toString(Charsets.UTF_8))
    }.getOrNull()?.sanitized()
}

internal fun encodeCustomPresets(presets: List<NamedAppearance>): String =
    appearanceJson.encodeToString(presets.take(AppearanceRanges.CUSTOM_PRESET_MAX))

internal fun decodeCustomPresets(raw: String?): List<NamedAppearance> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { appearanceJson.decodeFromString<List<NamedAppearance>>(raw) }
        .getOrDefault(emptyList())
        .take(AppearanceRanges.CUSTOM_PRESET_MAX)
        .map { it.copy(name = it.name.take(MAX_PRESET_NAME), profile = it.profile.sanitized()) }
}

internal fun encodeRoleOverrides(overrides: Map<String, Long>): String =
    appearanceJson.encodeToString(AppearanceNorm.roleOverrides(overrides))

internal fun decodeRoleOverrides(raw: String?): Map<String, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    return AppearanceNorm.roleOverrides(
        runCatching { appearanceJson.decodeFromString<Map<String, Long>>(raw) }
            .getOrDefault(emptyMap()),
    )
}

internal fun parseRecentAccents(raw: String?): List<Long> =
    raw.orEmpty()
        .split(',')
        .mapNotNull { it.trim().removePrefix("#").takeIf(String::isNotEmpty)?.toLongOrNull(16) }
        .map(AppearanceNorm::opaque)
        .distinct()
        .take(AppearanceRanges.RECENT_ACCENT_MAX)

internal fun formatRecentAccents(colors: List<Long>): String =
    colors.map(AppearanceNorm::opaque)
        .distinct()
        .take(AppearanceRanges.RECENT_ACCENT_MAX)
        .joinToString(",") { it.toString(16).padStart(8, '0') }

object AppearanceRanges {
    const val CONTRAST_MIN = -2
    const val CONTRAST_MAX = 2
    const val BG_IMAGE_DIM_MIN = 20
    const val BG_IMAGE_DIM_MAX = 92
    const val BG_IMAGE_BLUR_MIN = 0
    const val BG_IMAGE_BLUR_MAX = 100
    const val BG_IMAGE_SATURATION_MIN = 0
    const val BG_IMAGE_SATURATION_MAX = 100
    const val BG_IMAGE_ZOOM_MIN = 100
    const val BG_IMAGE_ZOOM_MAX = 250
    const val GLASS_TINT_MIN = 0
    const val GLASS_TINT_MAX = 95
    const val NY_SNOW_DENSITY_MIN = 15
    const val NY_SNOW_DENSITY_MAX = 100
    const val NY_SNOW_SIZE_MIN = 60
    const val NY_SNOW_SIZE_MAX = 160
    const val NY_SNOW_SPEED_MIN = 40
    const val NY_SNOW_SPEED_MAX = 180
    const val NY_SNOW_WIND_MIN = 0
    const val NY_SNOW_WIND_MAX = 100
    const val NY_GARLAND_BRIGHTNESS_MIN = 30
    const val NY_GARLAND_BRIGHTNESS_MAX = 100
    const val ACCENT_CHROMA_MIN = 0
    const val ACCENT_CHROMA_MAX = 100
    const val SURFACE_TINT_MIN = 0
    const val SURFACE_TINT_MAX = 20
    const val SURFACE_TINT_MAX_LIGHT = 12
    const val QUICK_PEEK_MIN = 0
    const val QUICK_PEEK_MAX = 6
    const val SELECTION_WASH_MIN = 0
    const val SELECTION_WASH_MAX = 25
    const val HOME_BLOCKS_MIN = 0
    const val HOME_BLOCKS_MAX = 15
    const val MINUTE_MIN = 0
    const val MINUTE_MAX = 1_439
    const val LAT_T1_MIN = 10
    const val LAT_T1_MAX = 1_500
    const val LAT_T2_MAX = 3_000
    const val LAT_T3_MAX = 5_000
    const val CUSTOM_PRESET_MAX = 10
    const val RECENT_ACCENT_MAX = 6

    val TEXT_SCALE_STEPS = intArrayOf(90, 95, 100, 110, 120)
    val FONT_WEIGHT_STEPS = intArrayOf(-100, 0, 100)
    val HERO_SIZE_STEPS = intArrayOf(55, 70, 85, 100, 115)
}

object AppearanceRoles {
    const val BACKGROUND = "background"
    const val SURFACE = "surface"
    const val PANEL = "panel"
    const val OUTLINE = "outline"
    const val ACCENT = "accent"
    const val TEXT_PRIMARY = "text_primary"
    const val TEXT_SECONDARY = "text_secondary"
    const val CONNECTED = "connected"
    const val ERROR = "error"
    const val TAG = "tag"

    val all: List<String> = listOf(
        BACKGROUND, SURFACE, PANEL, OUTLINE, ACCENT,
        TEXT_PRIMARY, TEXT_SECONDARY, CONNECTED, ERROR, TAG,
    )
}

internal object AppearanceNorm {
    fun themeMode(v: String?): String = when (v) {
        "amoled" -> "amoled"
        "light" -> "light"
        "system" -> "system"
        else -> "dark"
    }

    fun themeSchedMode(v: String?): String = when (v) {
        "dark" -> "dark"
        else -> "amoled"
    }

    fun amoledDepth(v: String?): String = when (v) {
        "soft" -> "soft"
        else -> "absolute"
    }

    fun minuteOfDay(v: Int?, fallback: Int): Int =
        (v ?: fallback).coerceIn(AppearanceRanges.MINUTE_MIN, AppearanceRanges.MINUTE_MAX)

    fun contrastLevel(v: Int?): Int =
        (v ?: 0).coerceIn(AppearanceRanges.CONTRAST_MIN, AppearanceRanges.CONTRAST_MAX)

    fun accentSource(v: String?): String = when (v) {
        "custom" -> "custom"
        "wallpaper" -> "wallpaper"
        else -> "preset"
    }

    fun accentChroma(v: Int?): Int = (v ?: SettingsDefaults.ACCENT_CHROMA)
        .coerceIn(AppearanceRanges.ACCENT_CHROMA_MIN, AppearanceRanges.ACCENT_CHROMA_MAX)

    fun surfaceTint(v: Int?): Int = (v ?: SettingsDefaults.SURFACE_TINT)
        .coerceIn(AppearanceRanges.SURFACE_TINT_MIN, AppearanceRanges.SURFACE_TINT_MAX)

    fun connectedMode(v: String?): String = when (v) {
        "accent" -> "accent"
        else -> "sage"
    }

    fun errorColor(v: String?): String = when (v) {
        "crimson" -> "crimson"
        "amber" -> "amber"
        else -> "coral"
    }

    fun opaque(argb: Long): Long = (argb and 0x00FFFFFFL) or 0xFF000000L

    fun roleOverrides(map: Map<String, Long>): Map<String, Long> =
        map.filterKeys { it in AppearanceRoles.all }.mapValues { (_, v) -> opaque(v) }

    fun fontFamily(v: String?, fallback: String): String = when (v) {
        "unbounded" -> "unbounded"
        "onest" -> "onest"
        "system" -> "system"
        "mono" -> "mono"
        else -> fallback
    }

    fun textScale(v: Int?): Int = snap(v ?: 100, AppearanceRanges.TEXT_SCALE_STEPS)

    fun fontWeightDelta(v: Int?): Int = snap(v ?: 0, AppearanceRanges.FONT_WEIGHT_STEPS)

    fun cornerStyle(v: String?): String = when (v) {
        "sharp" -> "sharp"
        "crisp" -> "crisp"
        "soft" -> "soft"
        "round" -> "round"
        else -> "normal"
    }

    fun uiDensity(v: String?): String = when (v) {
        "compact" -> "compact"
        "comfortable" -> "comfortable"
        else -> "normal"
    }

    fun outlineWeight(v: String?): String = when (v) {
        "none" -> "none"
        "strong" -> "strong"
        else -> "thin"
    }

    fun dividerIndent(v: String?): String = when (v) {
        "full" -> "full"
        else -> "inset"
    }

    fun cardShadow(v: String?): String = when (v) {
        "none" -> "none"
        "deep" -> "deep"
        else -> "soft"
    }

    fun heroStyle(v: String?): String = when (v) {
        "disc" -> "disc"
        "pulse" -> "pulse"
        "minimal" -> "minimal"
        else -> "ring"
    }

    fun heroSize(v: Int?): Int = snap(v ?: 100, AppearanceRanges.HERO_SIZE_STEPS)

    fun heroGlyph(v: String?): String = when (v) {
        "shield" -> "shield"
        "globe" -> "globe"
        "pulse" -> "pulse"
        else -> "power"
    }

    fun trafficRow(v: String?): String = when (v) {
        "hidden" -> "hidden"
        "compact" -> "compact"
        else -> "large"
    }

    fun quickPeek(v: Int?): Int = (v ?: SettingsDefaults.QUICK_PEEK)
        .coerceIn(AppearanceRanges.QUICK_PEEK_MIN, AppearanceRanges.QUICK_PEEK_MAX)

    fun homeBlocks(v: Int?): Int = (v ?: SettingsDefaults.HOME_BLOCKS)
        .coerceIn(AppearanceRanges.HOME_BLOCKS_MIN, AppearanceRanges.HOME_BLOCKS_MAX)

    fun currentServerLabel(v: String?): String = when (v) {
        "name_proto" -> "name_proto"
        "hidden" -> "hidden"
        else -> "name"
    }

    fun latencyPalette(v: String?): String = when (v) {
        "traffic" -> "traffic"
        "mono" -> "mono"
        "gradient" -> "gradient"
        else -> "accent"
    }

    fun latT1(v: Int?): Int = (v ?: SettingsDefaults.LAT_T1)
        .coerceIn(AppearanceRanges.LAT_T1_MIN, AppearanceRanges.LAT_T1_MAX)

    fun latT2(v: Int?, t1: Int): Int = (v ?: SettingsDefaults.LAT_T2)
        .coerceIn(t1 + 1, AppearanceRanges.LAT_T2_MAX)

    fun latT3(v: Int?, t2: Int): Int = (v ?: SettingsDefaults.LAT_T3)
        .coerceIn(t2 + 1, AppearanceRanges.LAT_T3_MAX)

    fun serverTagKinds(v: String?): String {
        val kept = (v ?: "").lowercase().filter { it in "pst" }.toSet()
        val ordered = "pst".filter { it in kept }
        return ordered.ifEmpty { SettingsDefaults.SERVER_TAG_KINDS }
    }

    fun latencyMeter(v: String?): String = when (v) {
        "ms" -> "ms"
        "bars" -> "bars"
        else -> "bars_ms"
    }

    fun serverRow(v: String?): String = when (v) {
        "compact" -> "compact"
        "detailed" -> "detailed"
        else -> "normal"
    }

    fun selectionCue(v: String?): String = when (v) {
        "stripe" -> "stripe"
        "wash" -> "wash"
        "none" -> "none"
        else -> "both"
    }

    fun selectionWash(v: Int?): Int = (v ?: SettingsDefaults.SELECTION_WASH)
        .coerceIn(AppearanceRanges.SELECTION_WASH_MIN, AppearanceRanges.SELECTION_WASH_MAX)

    fun motionLevel(v: String?): String = when (v) {
        "off" -> "off"
        "calm" -> "calm"
        "lively" -> "lively"
        else -> "normal"
    }

    fun colorCrossfade(v: String?): String = when (v) {
        "off" -> "off"
        else -> "on"
    }

    fun haptics(v: String?): String = when (v) {
        "none" -> "none"
        "light" -> "light"
        else -> "normal"
    }

    fun bgImageDim(v: Int?): Int =
        (v ?: SettingsDefaults.BG_IMAGE_DIM).coerceIn(
            AppearanceRanges.BG_IMAGE_DIM_MIN,
            AppearanceRanges.BG_IMAGE_DIM_MAX,
        )

    fun bgImageBlur(v: Int?): Int = (v ?: SettingsDefaults.BG_IMAGE_BLUR)
        .coerceIn(AppearanceRanges.BG_IMAGE_BLUR_MIN, AppearanceRanges.BG_IMAGE_BLUR_MAX)

    fun bgImageSaturation(v: Int?): Int = (v ?: SettingsDefaults.BG_IMAGE_SATURATION)
        .coerceIn(AppearanceRanges.BG_IMAGE_SATURATION_MIN, AppearanceRanges.BG_IMAGE_SATURATION_MAX)

    fun bgImageZoom(v: Int?): Int = (v ?: SettingsDefaults.BG_IMAGE_ZOOM)
        .coerceIn(AppearanceRanges.BG_IMAGE_ZOOM_MIN, AppearanceRanges.BG_IMAGE_ZOOM_MAX)

    fun glassTint(v: Int?): Int = (v ?: SettingsDefaults.GLASS_TINT)
        .coerceIn(AppearanceRanges.GLASS_TINT_MIN, AppearanceRanges.GLASS_TINT_MAX)

    fun nySnowDensity(v: Int?): Int = (v ?: SettingsDefaults.NY_SNOW_DENSITY)
        .coerceIn(AppearanceRanges.NY_SNOW_DENSITY_MIN, AppearanceRanges.NY_SNOW_DENSITY_MAX)

    fun nySnowSize(v: Int?): Int = (v ?: SettingsDefaults.NY_SNOW_SIZE)
        .coerceIn(AppearanceRanges.NY_SNOW_SIZE_MIN, AppearanceRanges.NY_SNOW_SIZE_MAX)

    fun nySnowSpeed(v: Int?): Int = (v ?: SettingsDefaults.NY_SNOW_SPEED)
        .coerceIn(AppearanceRanges.NY_SNOW_SPEED_MIN, AppearanceRanges.NY_SNOW_SPEED_MAX)

    fun nySnowWind(v: Int?): Int = (v ?: SettingsDefaults.NY_SNOW_WIND)
        .coerceIn(AppearanceRanges.NY_SNOW_WIND_MIN, AppearanceRanges.NY_SNOW_WIND_MAX)

    fun nyGarlandStyle(v: String?): String = when (v) {
        "frost" -> "frost"
        "classic" -> "classic"
        else -> "warm"
    }

    fun nyGarlandMode(v: String?): String = when (v) {
        "wave" -> "wave"
        "steady" -> "steady"
        else -> "twinkle"
    }

    fun nyGarlandBrightness(v: Int?): Int = (v ?: SettingsDefaults.NY_GARLAND_BRIGHTNESS)
        .coerceIn(AppearanceRanges.NY_GARLAND_BRIGHTNESS_MIN, AppearanceRanges.NY_GARLAND_BRIGHTNESS_MAX)

    fun bgImageAlign(v: String?): String = when (v) {
        "top" -> "top"
        "bottom" -> "bottom"
        else -> "center"
    }

    fun bgStyle(v: String?): String = when (v) {
        "vignette" -> "vignette"
        "gradient" -> "gradient"
        "grain" -> "grain"
        "snow" -> "snow"
        "image" -> "image"
        else -> "flat"
    }

    fun sysbarInk(v: String?): String = when (v) {
        "light" -> "light"
        "dark" -> "dark"
        else -> "auto"
    }

    val APP_ICON_KEYS: Set<String> = setOf(
        "default",
        "accent",
        "pack03",
        "pack04",
        "outline",
        "pack06",
        "sunset",
        "pack08",
        "pack09",
        "obsidian",
        "frost",
        "neon",
        "pack13",
        "pack14",
        "pack15",
        "pack16",
        "pack17",
        "pack18",
        "pack19",
        "pack20",
        "pack21",
        "pack23",
        "black",
    )

    fun appIcon(v: String?): String = if (v in APP_ICON_KEYS) checkNotNull(v) else "default"

    fun logLevel(v: String?): String = when (v) {
        "trace" -> "trace"
        "debug" -> "debug"
        "info" -> "info"
        "warn" -> "warn"
        "error" -> "error"
        "fatal" -> "fatal"
        "panic" -> "panic"
        else -> SettingsDefaults.LOG_LEVEL
    }

    private fun snap(value: Int, steps: IntArray): Int {
        var best = steps[0]
        for (step in steps) {
            if (abs(step - value) < abs(best - value)) best = step
        }
        return best
    }
}

private val appearanceJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    isLenient = true
}

private const val MAX_CODE_BODY = 8_192
private const val MAX_INFLATED = 64 * 1024
private const val MAX_PRESET_NAME = 40

private fun deflate(raw: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    try {
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream(raw.size / 2 + 32)
        val buffer = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            if (n <= 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

private fun inflate(packed: ByteArray): ByteArray? {
    val inflater = Inflater()
    try {
        inflater.setInput(packed)
        val out = ByteArrayOutputStream(packed.size * 4)
        val buffer = ByteArray(1024)
        while (!inflater.finished()) {
            val n = inflater.inflate(buffer)
            if (n == 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) return null
            } else {
                out.write(buffer, 0, n)
                if (out.size() > MAX_INFLATED) return null
            }
        }
        return out.toByteArray()
    } catch (e: DataFormatException) {
        return null
    } finally {
        inflater.end()
    }
}
