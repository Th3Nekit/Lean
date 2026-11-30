package com.th3web.lean.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.th3web.lean.data.AppearanceRoles
import kotlin.math.abs

internal const val LeanNeutralTintAmount = 0.06f

private const val ContrastStep = 0.04f

internal fun tintNeutral(base: Color, accent: Color, amount: Float): Color {
    if (amount <= 0f) return base
    val mixed = lerp(base, accent, amount)
    val baseLum = base.luminance()
    val mixedLum = mixed.luminance()
    if (mixedLum <= 1e-4f || baseLum <= 1e-4f) return base
    val k = baseLum / mixedLum
    if (k > 1f) return mixed.copy(alpha = base.alpha)
    return Color(
        red = (mixed.red * k).coerceIn(0f, 1f),
        green = (mixed.green * k).coerceIn(0f, 1f),
        blue = (mixed.blue * k).coerceIn(0f, 1f),
        alpha = base.alpha,
        colorSpace = base.colorSpace,
    )
}

internal fun contrastAdjust(base: Color, step: Int, onLight: Boolean, ink: Boolean = false): Color {
    if (step == 0) return base
    val towardWhite = onLight != ink
    val positive = step > 0
    val target = if (towardWhite == positive) Color.White else Color.Black
    return lerp(base, target, abs(step) * ContrastStep).copy(alpha = base.alpha)
}

private class NeutralColumn(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val outline: Color,
    val hairline: Color,
)

private val DarkColumn = NeutralColumn(
    background = Color(0xFF101319),
    surface = Color(0xFF1C1F26),
    surfaceVariant = Color(0xFF262A31),
    surfaceElevated = Color(0xFF31343C),
    outline = Color(0xFF3F4550),
    hairline = Color(0xFF2E323A),
)

private val AmoledColumn = NeutralColumn(
    background = Color(0xFF000000),
    surface = Color(0xFF12151B),
    surfaceVariant = Color(0xFF1A1D24),
    surfaceElevated = Color(0xFF24272F),
    outline = Color(0xFF353B45),
    hairline = Color(0xFF23262D),
)

private val AmoledSoftColumn = NeutralColumn(
    background = Color(0xFF000000),
    surface = Color(0xFF181B22),
    surfaceVariant = Color(0xFF20242C),
    surfaceElevated = Color(0xFF2C3038),
    outline = Color(0xFF3D4450),
    hairline = Color(0xFF2A2E36),
)

private val LightColumn = NeutralColumn(
    background = Color(0xFFFAF9FD),
    surface = Color(0xFFEFEDF4),
    surfaceVariant = Color(0xFFE8E7EF),
    surfaceElevated = Color(0xFFE2E1E9),
    outline = Color(0xFFC4C6D0),
    hairline = Color(0xFFD8DAE2),
)

private class InkColumn(
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val sage: Color,
    val ember: Color,
    val emberRed: Color,
    val blue: Color,
    val violet: Color,
    val tagInk: Color,
    val tagGhost: Color,
    val latency2: Color,
    val latency3: Color,
    val latency4: Color,
)

private val DarkInk = InkColumn(
    textPrimary = Color(0xFFE0E2E9),
    textSecondary = Color(0xFFC2C6D1),
    textTertiary = Color(0xFF8B919D),
    sage = Color(0xFF98D1A6),
    ember = Color(0xFFD5BD8E),
    emberRed = Color(0xFFCC8E89),
    blue = Color(0xFF9DB9DE),
    violet = Color(0xFFC5C1DD),
    tagInk = Color(0xCCE9EDF5),
    tagGhost = Color(0x1AFFFFFF),
    latency2 = Color(0xFF9FB3D1),
    latency3 = Color(0xFF8B919D),
    latency4 = Color(0xFF646A76),
)

private val LightInk = InkColumn(
    textPrimary = Color(0xFF1A1C22),
    textSecondary = Color(0xFF44464E),
    textTertiary = Color(0xFF74777F),
    sage = Color(0xFF2F6B40),
    ember = Color(0xFF6F5D2F),
    emberRed = Color(0xFF7A534D),
    blue = Color(0xFF44608C),
    violet = Color(0xFF605880),
    tagInk = Color(0xCC32363F),
    tagGhost = Color(0x141A1C22),
    latency2 = Color(0xFF5B7297),
    latency3 = Color(0xFF74777F),
    latency4 = Color(0xFF848892),
)

private class ErrorInk(
    val error: Color,
    val onError: Color,
    val container: Color,
    val onContainer: Color,
)

private val CoralError = ErrorInk(Color(0xFFFFB4AB), Color(0xFF690005), Color(0xFF93000A), Color(0xFFFFDAD6))
private val CoralErrorLight = ErrorInk(Color(0xFFBA1A1A), Color(0xFFFFFFFF), Color(0xFFFFDAD6), Color(0xFF410002))

private val CrimsonError = ErrorInk(Color(0xFFFF8A80), Color(0xFF5C0007), Color(0xFF7E0009), Color(0xFFFFDAD4))
private val CrimsonErrorLight = ErrorInk(Color(0xFF8E0012), Color(0xFFFFFFFF), Color(0xFFFFDAD4), Color(0xFF33000A))

private val AmberError = ErrorInk(Color(0xFFF2C078), Color(0xFF432C00), Color(0xFF614100), Color(0xFFFFDEA8))
private val AmberErrorLight = ErrorInk(Color(0xFF7A5900), Color(0xFFFFFFFF), Color(0xFFFFDEA8), Color(0xFF261A00))

private fun errorInk(key: String, onLight: Boolean): ErrorInk = when (key) {
    "crimson" -> if (onLight) CrimsonErrorLight else CrimsonError
    "amber" -> if (onLight) AmberErrorLight else AmberError
    else -> if (onLight) CoralErrorLight else CoralError
}

private const val ErrorHueGuardDegrees = 22f

internal fun accentClashesWithError(accent: Color, errorKey: String): Boolean {
    val a = hsvOf(accent)
    if (a[1] < 0.12f) return false
    return hueDistance(a[0], hsvOf(errorInk(errorKey, onLight = false).error)[0]) < ErrorHueGuardDegrees
}

private val LatencyNoneInk = Color(0xFF474D58)

private val BarUnlitInk = Color(0x2E8B919D)

private val DepthShadowPeak = Color(0x40000000)

private val WordmarkFixedDark = Color(0xFFE0E2E9) to Color(0xFFAEBDD6)
private val WordmarkFixedLight = Color(0xFF22262E) to Color(0xFF46608A)

private val InertGlassTop = Color(0x0DFFFFFF)
private val InertGlassBottom = Color(0x08FFFFFF)

@Immutable
data class LeanPalette(
    val scheme: ColorScheme,
    val light: Boolean,
    val amoled: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val outline: Color,
    val hairline: Color,
    val accent: Color,
    val accentDim: Color,
    val onAccent: Color,
    val connected: Color,
    val connecting: Color,
    val error: Color,
    val ember: Color,
    val emberRed: Color,
    val blue: Color,
    val violet: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val tagInk: Color,
    val tagGhost: Color,
    val latencyTier1: Color,
    val latencyTier2: Color,
    val latencyTier3: Color,
    val latencyTier4: Color,
    val latencyNone: Color,
    val barUnlit: Color,
    val depthShadowInk: Color,
    val gradientInkStart: Color,
    val gradientInkEnd: Color,
)

internal fun leanPalette(spec: AppearanceSpec): LeanPalette {
    val onLight = spec.light
    val step = spec.contrastLevel
    val accent = spec.accent
    val column = when {
        spec.amoled -> if (spec.amoledDepth == "soft") AmoledSoftColumn else AmoledColumn
        onLight -> LightColumn
        else -> DarkColumn
    }
    val inks = if (onLight) LightInk else DarkInk
    val tintSource = accent.primary

    val pureBlack = spec.amoled

    fun neutral(c: Color): Color = when {
        pureBlack && c.luminance() <= 1e-4f -> c
        else -> contrastAdjust(tintNeutral(c, tintSource, spec.surfaceTint), step, onLight)
    }

    fun ink(c: Color): Color = contrastAdjust(c, step, onLight, ink = true)

    val outlineAlpha = if (spec.outlineWeight == "none") 0f else 1f
    fun rim(c: Color): Color {
        val base = neutral(c)
        val boosted = if (spec.outlineWeight == "strong") contrastAdjust(base, 2, onLight, ink = true) else base
        return if (outlineAlpha >= 1f) boosted else boosted.copy(alpha = boosted.alpha * outlineAlpha)
    }

    val background = neutral(column.background)
    val surface = neutral(column.surface)
    val surfaceVariant = neutral(column.surfaceVariant)
    val surfaceElevated = neutral(column.surfaceElevated)
    val outline = rim(column.outline)
    val hairline = rim(column.hairline)

    val textPrimary = ink(inks.textPrimary)
    val textSecondary = ink(inks.textSecondary)
    val textTertiary = ink(inks.textTertiary)

    val accentInk = if (onLight) accent.lightPrimary else accent.primary
    val accentDim = if (onLight) accent.lightDim else accent.dim
    val onAccent = if (onLight) accent.lightOnPrimary else accent.onPrimary
    val connecting = if (onLight) accent.lightConnecting else accent.connecting

    val sage = ink(inks.sage)
    val ember = ink(inks.ember)
    val emberRed = ink(inks.emberRed)
    val blue = ink(inks.blue)
    val violet = ink(inks.violet)
    val errors = errorInk(spec.errorColor, onLight)
    val error = ink(errors.error)
    val connected = if (spec.connectedAccent) accentInk else sage

    val latencyNone = ink(LatencyNoneInk)
    val (tier1, tier2, tier3, tier4) = latencyRamp(
        mode = spec.latencyPalette,
        accent = accentInk,
        accentDim = accentDim,
        sage = sage,
        ember = ember,
        emberRed = emberRed,
        error = error,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        latencyNone = latencyNone,
        steel2 = ink(inks.latency2),
        steel3 = ink(inks.latency3),
        steel4 = ink(inks.latency4),
    )

    val fixed = if (onLight) WordmarkFixedLight else WordmarkFixedDark
    val gradientStart = if (spec.wordmarkAccent) textPrimary else ink(fixed.first)
    val gradientEnd = when {
        !spec.wordmarkAccent -> ink(fixed.second)
        onLight -> accentInk
        else -> lerp(textPrimary, accentDim, 0.5f)
    }

    val overrides = spec.roleOverrides
    fun slot(role: String): Color? = overrides[role]?.let { Color(it.toInt()) }

    val ovBackground = slot(AppearanceRoles.BACKGROUND)
    val ovSurface = slot(AppearanceRoles.SURFACE)
    val ovPanel = slot(AppearanceRoles.PANEL)
    val ovOutline = slot(AppearanceRoles.OUTLINE)
    val ovAccent = slot(AppearanceRoles.ACCENT)
    val ovTextPrimary = slot(AppearanceRoles.TEXT_PRIMARY)
    val ovTextSecondary = slot(AppearanceRoles.TEXT_SECONDARY)
    val ovConnected = slot(AppearanceRoles.CONNECTED)
    val ovError = slot(AppearanceRoles.ERROR)
    val ovTag = slot(AppearanceRoles.TAG)

    val finalAccent = ovAccent ?: accentInk
    val finalAccentDim = ovAccent?.let { dimOf(it, onLight) } ?: accentDim
    val finalOnAccent = ovAccent?.let { inkOn(it) } ?: onAccent
    val finalBackground = ovBackground ?: background
    val finalSurface = ovSurface ?: surface
    val finalPanel = ovPanel ?: surfaceVariant
    val finalElevated = ovPanel?.let { lerp(it, inkOn(it), 0.08f) } ?: surfaceElevated
    val finalOutline = ovOutline ?: outline
    val finalHairline = ovOutline?.copy(alpha = ovOutline.alpha * 0.7f) ?: hairline
    val finalTextPrimary = ovTextPrimary ?: textPrimary
    val finalTextSecondary = ovTextSecondary ?: textSecondary
    val finalTextTertiary = ovTextSecondary?.copy(alpha = ovTextSecondary.alpha * 0.75f) ?: textTertiary
    val finalConnected = ovConnected ?: connected
    val finalError = ovError ?: error
    val finalTagInk = ovTag ?: ink(inks.tagInk)
    val finalTagGhost = ovTag?.copy(alpha = 0.12f) ?: ink(inks.tagGhost)

    val baseScheme = when {
        spec.amoled -> if (spec.amoledDepth == "soft") LeanAmoledSchemeSoft else LeanAmoledScheme
        onLight -> LeanLightScheme
        else -> LeanDarkScheme
    }
    val scheme = baseScheme
        .let { if (onLight) accent.applyToLight(it, spec.surfaceTint) else accent.applyTo(it, spec.surfaceTint) }
        .copy(
            error = errors.error,
            onError = errors.onError,
            errorContainer = errors.container,
            onErrorContainer = errors.onContainer,
        )
        .contrastPass(step, onLight, pureBlack)
        .overridePass(
            onLight = onLight,
            background = ovBackground,
            surface = ovSurface,
            panel = ovPanel,
            outline = ovOutline,
            accent = ovAccent,
            textPrimary = ovTextPrimary,
            textSecondary = ovTextSecondary,
            error = ovError,
        )

    return LeanPalette(
        scheme = scheme,
        light = onLight,
        amoled = spec.amoled,
        background = finalBackground,
        surface = finalSurface,
        surfaceVariant = finalPanel,
        surfaceElevated = finalElevated,
        outline = finalOutline,
        hairline = finalHairline,
        accent = finalAccent,
        accentDim = finalAccentDim,
        onAccent = finalOnAccent,
        connected = finalConnected,
        connecting = connecting,
        error = finalError,
        ember = ember,
        emberRed = emberRed,
        blue = blue,
        violet = violet,
        textPrimary = finalTextPrimary,
        textSecondary = finalTextSecondary,
        textTertiary = finalTextTertiary,
        tagInk = finalTagInk,
        tagGhost = finalTagGhost,
        latencyTier1 = tier1,
        latencyTier2 = tier2,
        latencyTier3 = tier3,
        latencyTier4 = tier4,
        latencyNone = latencyNone,
        barUnlit = ink(BarUnlitInk),
        depthShadowInk = DepthShadowPeak,
        gradientInkStart = gradientStart,
        gradientInkEnd = gradientEnd,
    )
}

private data class LatencyRamp(
    val tier1: Color,
    val tier2: Color,
    val tier3: Color,
    val tier4: Color,
)

private fun latencyRamp(
    mode: String,
    accent: Color,
    accentDim: Color,
    sage: Color,
    ember: Color,
    emberRed: Color,
    error: Color,
    textPrimary: Color,
    textSecondary: Color,
    textTertiary: Color,
    latencyNone: Color,
    steel2: Color,
    steel3: Color,
    steel4: Color,
): LatencyRamp = when (mode) {
    "traffic" -> LatencyRamp(sage, ember, emberRed, error)
    "mono" -> LatencyRamp(textPrimary, textSecondary, textTertiary, latencyNone)
    "gradient" -> LatencyRamp(
        accent,
        lerp(accent, accentDim, 1f / 3f),
        lerp(accent, accentDim, 2f / 3f),
        accentDim,
    )
    else -> LatencyRamp(accent, steel2, steel3, steel4)
}

private fun ColorScheme.contrastPass(step: Int, onLight: Boolean, pureBlack: Boolean): ColorScheme {
    if (step == 0) return this
    fun s(c: Color) = if (pureBlack && c.luminance() <= 1e-4f) c else contrastAdjust(c, step, onLight)
    fun i(c: Color) = contrastAdjust(c, step, onLight, ink = true)
    return copy(
        error = i(error),
        background = s(background),
        surface = s(surface),
        surfaceDim = s(surfaceDim),
        surfaceBright = s(surfaceBright),
        surfaceContainerLowest = s(surfaceContainerLowest),
        surfaceContainerLow = s(surfaceContainerLow),
        surfaceContainer = s(surfaceContainer),
        surfaceContainerHigh = s(surfaceContainerHigh),
        surfaceContainerHighest = s(surfaceContainerHighest),
        surfaceVariant = s(surfaceVariant),
        outlineVariant = s(outlineVariant),
        onBackground = i(onBackground),
        onSurface = i(onSurface),
        onSurfaceVariant = i(onSurfaceVariant),
        outline = i(outline),
    )
}

private fun ColorScheme.overridePass(
    onLight: Boolean,
    background: Color?,
    surface: Color?,
    panel: Color?,
    outline: Color?,
    accent: Color?,
    textPrimary: Color?,
    textSecondary: Color?,
    error: Color?,
): ColorScheme {
    var s = this
    if (background != null) {
        s = s.copy(background = background, surface = background, surfaceDim = background)
    }
    if (surface != null) {
        s = s.copy(surfaceContainer = surface, surfaceContainerLow = surface)
    }
    if (panel != null) {
        s = s.copy(
            surfaceVariant = panel,
            surfaceContainerHigh = panel,
            surfaceContainerHighest = lerp(panel, inkOn(panel), 0.08f),
        )
    }
    if (outline != null) {
        s = s.copy(outlineVariant = outline)
    }
    if (accent != null) {
        s = s.copy(
            primary = accent,
            onPrimary = inkOn(accent),
            inversePrimary = dimOf(accent, onLight),
        )
    }
    if (textPrimary != null) {
        s = s.copy(onSurface = textPrimary, onBackground = textPrimary)
    }
    if (textSecondary != null) {
        s = s.copy(onSurfaceVariant = textSecondary, outline = textSecondary)
    }
    if (error != null) {
        s = s.copy(error = error)
    }
    return s
}

private fun inkOn(fill: Color): Color =
    if (fill.luminance() > 0.42f) Color(0xFF10131A) else Color(0xFFF5F7FB)

private fun dimOf(accent: Color, onLight: Boolean): Color =
    if (onLight) lerp(accent, Color.White, 0.22f) else lerp(accent, Color.Black, 0.26f)

object LeanColors {
    var Background by mutableStateOf(DarkColumn.background)
    var amoled by mutableStateOf(false)
    var light by mutableStateOf(false)
    var Surface by mutableStateOf(DarkColumn.surface)
    var SurfaceVariant by mutableStateOf(DarkColumn.surfaceVariant)
    var SurfaceElevated by mutableStateOf(DarkColumn.surfaceElevated)
    var Outline by mutableStateOf(DarkColumn.outline)

    var Accent by mutableStateOf(LeanAccents.Steel.primary)
    var AccentDim by mutableStateOf(LeanAccents.Steel.dim)
    var OnAccent by mutableStateOf(LeanAccents.Steel.onPrimary)

    var Connected by mutableStateOf(DarkInk.sage)
    var Connecting by mutableStateOf(LeanAccents.Steel.connecting)
    var Error by mutableStateOf(CoralError.error)

    var Ember by mutableStateOf(DarkInk.ember)
    var EmberRed by mutableStateOf(DarkInk.emberRed)
    var Bad by mutableStateOf(DarkInk.emberRed)
    var Blue by mutableStateOf(DarkInk.blue)
    var Violet by mutableStateOf(DarkInk.violet)

    var GlassTop by mutableStateOf(InertGlassTop)
    var GlassBottom by mutableStateOf(InertGlassBottom)
    var GlassBorder by mutableStateOf(DarkColumn.outline)
    var Hairline by mutableStateOf(DarkColumn.hairline)

    var TextPrimary by mutableStateOf(DarkInk.textPrimary)
    var TextSecondary by mutableStateOf(DarkInk.textSecondary)
    var TextTertiary by mutableStateOf(DarkInk.textTertiary)

    var TagInk by mutableStateOf(DarkInk.tagInk)

    var TagGhost by mutableStateOf(DarkInk.tagGhost)

    var LatencyTier1 by mutableStateOf(LeanAccents.Steel.primary)
    var LatencyTier2 by mutableStateOf(DarkInk.latency2)
    var LatencyTier3 by mutableStateOf(DarkInk.latency3)
    var LatencyTier4 by mutableStateOf(DarkInk.latency4)

    var LatencyNone by mutableStateOf(LatencyNoneInk)

    var BarUnlit by mutableStateOf(BarUnlitInk)

    var DepthShadowInk by mutableStateOf(DepthShadowPeak)

    var GradientInkStart by mutableStateOf(WordmarkFixedDark.first)
    var GradientInkEnd by mutableStateOf(WordmarkFixedDark.second)

    fun adopt(p: LeanPalette) {
        amoled = p.amoled
        light = p.light

        Background = p.background
        Surface = p.surface
        SurfaceVariant = p.surfaceVariant
        SurfaceElevated = p.surfaceElevated
        Outline = p.outline
        Hairline = p.hairline
        GlassBorder = p.outline
        GlassTop = InertGlassTop
        GlassBottom = InertGlassBottom

        Accent = p.accent
        AccentDim = p.accentDim
        OnAccent = p.onAccent

        Connected = p.connected
        Connecting = p.connecting
        Error = p.error

        Ember = p.ember
        EmberRed = p.emberRed
        Bad = p.emberRed
        Blue = p.blue
        Violet = p.violet

        TextPrimary = p.textPrimary
        TextSecondary = p.textSecondary
        TextTertiary = p.textTertiary

        TagInk = p.tagInk
        TagGhost = p.tagGhost

        LatencyTier1 = p.latencyTier1
        LatencyTier2 = p.latencyTier2
        LatencyTier3 = p.latencyTier3
        LatencyTier4 = p.latencyTier4
        LatencyNone = p.latencyNone
        BarUnlit = p.barUnlit
        DepthShadowInk = p.depthShadowInk

        GradientInkStart = p.gradientInkStart
        GradientInkEnd = p.gradientInkEnd
    }
}
