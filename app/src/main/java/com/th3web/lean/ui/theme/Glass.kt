package com.th3web.lean.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.leanOutline(
    shape: Shape,
    color: Color,
    width: Dp = LeanMetrics.outlineWidth,
): Modifier = if (width <= 0.dp) this else border(width, color, shape)

fun Modifier.glass(
    shape: Shape,
    border: Color = LeanColors.GlassBorder,
): Modifier = this
    .clip(shape)
    .background(LeanColors.Surface)
    .leanOutline(shape, border)

fun Modifier.glassAccent(
    shape: Shape,
    accent: Color = LeanColors.Accent,
): Modifier = this
    .clip(shape)
    .background(LeanColors.SurfaceVariant)
    .background(accent.copy(alpha = LeanMetrics.selectionWash))
    .leanOutline(shape, accent.copy(alpha = LeanMetrics.accentBorderAlpha))

fun Modifier.depthShadow(shape: Shape): Modifier {
    val elevation = LeanMetrics.shadowElevation
    if (elevation <= 0.dp) return this
    if (glassPanelIsInvisible()) return this
    return shadow(elevation = elevation, shape = shape, clip = false)
}
