package com.th3web.lean.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.th3web.lean.R

val DisplayFont = FontFamily(
    Font(R.font.unbounded_semibold, FontWeight.SemiBold),
    Font(R.font.unbounded_bold, FontWeight.Bold),
    Font(R.font.unbounded_extrabold, FontWeight.ExtraBold),
)

val BrandFont = DisplayFont

val BodyFont = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold),
    Font(R.font.onest_bold, FontWeight.Bold),
)

object LeanFonts {
    var display by mutableStateOf<FontFamily>(DisplayFont)
    var body by mutableStateOf<FontFamily>(BodyFont)

    fun familyFor(key: String): FontFamily = when (key) {
        "onest" -> BodyFont
        "system" -> FontFamily.SansSerif
        "mono" -> FontFamily.Monospace
        else -> DisplayFont
    }
}

const val TabularNums = "tnum"

private object BaseRoles {
    val appTitle = TextStyle(
        fontFamily = BrandFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    )

    val screenTitle = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    )

    val connectStatus = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    )

    val heroNumber = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        fontFeatureSettings = TabularNums,
    )

    val cardName = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val hubTitle = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    )

    val msReadout = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = TabularNums,
    )

    val statValue = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = TabularNums,
    )

    val rowTitle = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
    )

    val meta = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    )

    val chip = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    )

    val valuePill = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = TabularNums,
    )

    val tagBadge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = TabularNums,
    )

    val sectionLabel = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.13.em,
    )
}

object LeanType {
    var appTitle by mutableStateOf(BaseRoles.appTitle.copy(brush = wordmarkBrush()))

    var screenTitle by mutableStateOf(BaseRoles.screenTitle)

    var connectStatus by mutableStateOf(BaseRoles.connectStatus)

    var heroNumber by mutableStateOf(BaseRoles.heroNumber)

    var cardName by mutableStateOf(BaseRoles.cardName)

    var hubTitle by mutableStateOf(BaseRoles.hubTitle)

    var msReadout by mutableStateOf(BaseRoles.msReadout)

    var statValue by mutableStateOf(BaseRoles.statValue)

    var rowTitle by mutableStateOf(BaseRoles.rowTitle)

    var meta by mutableStateOf(BaseRoles.meta)

    var chip by mutableStateOf(BaseRoles.chip)

    var valuePill by mutableStateOf(BaseRoles.valuePill)

    var tagBadge by mutableStateOf(BaseRoles.tagBadge)

    var sectionLabel by mutableStateOf(BaseRoles.sectionLabel)
}

val LeanTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
    ),
    displayMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

internal fun applyTypography(spec: AppearanceSpec) {
    val display = LeanFonts.familyFor(spec.fontDisplay)
    val body = LeanFonts.familyFor(spec.fontBody)
    LeanFonts.display = display
    LeanFonts.body = body

    val scale = spec.textScale / 100f
    val weightDelta = spec.fontWeightDelta
    val tabular = spec.tabularNums
    fun tuned(base: TextStyle) = base.retuned(display, body, scale, weightDelta, tabular)

    LeanType.appTitle = tuned(BaseRoles.appTitle).copy(brush = wordmarkBrush())
    LeanType.screenTitle = tuned(BaseRoles.screenTitle)
    LeanType.connectStatus = tuned(BaseRoles.connectStatus)
    LeanType.heroNumber = tuned(BaseRoles.heroNumber)
    LeanType.cardName = tuned(BaseRoles.cardName)
    LeanType.hubTitle = tuned(BaseRoles.hubTitle)
    LeanType.msReadout = tuned(BaseRoles.msReadout)
    LeanType.statValue = tuned(BaseRoles.statValue)
    LeanType.rowTitle = tuned(BaseRoles.rowTitle)
    LeanType.meta = tuned(BaseRoles.meta)
    LeanType.chip = tuned(BaseRoles.chip)
    LeanType.valuePill = tuned(BaseRoles.valuePill)
    LeanType.tagBadge = tuned(BaseRoles.tagBadge)
    LeanType.sectionLabel = tuned(BaseRoles.sectionLabel)
}

internal fun leanTypography(spec: AppearanceSpec): Typography {
    val display = LeanFonts.familyFor(spec.fontDisplay)
    val body = LeanFonts.familyFor(spec.fontBody)
    val scale = spec.textScale / 100f
    val weightDelta = spec.fontWeightDelta
    fun tuned(base: TextStyle) = base.retuned(display, body, scale, weightDelta, tabular = true)
    return Typography(
        displayLarge = tuned(LeanTypography.displayLarge),
        displayMedium = tuned(LeanTypography.displayMedium),
        displaySmall = tuned(LeanTypography.displaySmall),
        headlineLarge = tuned(LeanTypography.headlineLarge),
        headlineMedium = tuned(LeanTypography.headlineMedium),
        headlineSmall = tuned(LeanTypography.headlineSmall),
        titleLarge = tuned(LeanTypography.titleLarge),
        titleMedium = tuned(LeanTypography.titleMedium),
        titleSmall = tuned(LeanTypography.titleSmall),
        bodyLarge = tuned(LeanTypography.bodyLarge),
        bodyMedium = tuned(LeanTypography.bodyMedium),
        bodySmall = tuned(LeanTypography.bodySmall),
        labelLarge = tuned(LeanTypography.labelLarge),
        labelMedium = tuned(LeanTypography.labelMedium),
        labelSmall = tuned(LeanTypography.labelSmall),
    )
}

private fun wordmarkBrush(): Brush =
    Brush.verticalGradient(listOf(LeanColors.GradientInkStart, LeanColors.GradientInkEnd))

private fun TextStyle.retuned(
    display: FontFamily,
    body: FontFamily,
    scale: Float,
    weightDelta: Int,
    tabular: Boolean,
): TextStyle {
    val family = if (fontFamily == DisplayFont) display else body
    return scaled(scale).copy(
        fontFamily = family,
        fontWeight = fontWeight?.shifted(weightDelta),
        fontFeatureSettings = if (tabular) fontFeatureSettings else null,
    )
}

internal fun TextStyle.scaled(f: Float): TextStyle {
    if (f == 1f) return this
    return copy(
        fontSize = fontSize.scaledBy(f),
        lineHeight = lineHeight.scaledBy(f),
        letterSpacing = letterSpacing.scaledBy(f),
    )
}

private fun TextUnit.scaledBy(f: Float): TextUnit = if (isSp) this * f else this

private fun FontWeight.shifted(delta: Int): FontWeight =
    if (delta == 0) this else FontWeight((weight + delta).coerceIn(100, 900))
