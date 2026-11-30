package com.th3web.lean.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanAccent
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.tr

@Composable
fun LeanSwatch(
    fill: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    checkInk: Color = inkOn(fill),
    label: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) fill else LeanColors.Outline,
                shape = CircleShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(size * RingInsetRatio)
            .then(label?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(fill),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                LeanIconImage(LeanIcon.Check, tint = checkInk, modifier = Modifier.size(size * CheckRatio))
            }
        }
    }
}

@Composable
fun LeanAccentSwatch(
    accent: LeanAccent,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    label: String? = null,
) {
    val light = LeanColors.light
    LeanSwatch(
        fill = if (light) accent.lightPrimary else accent.primary,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        size = size,
        checkInk = if (light) accent.lightOnPrimary else accent.onPrimary,
        label = label ?: tr(accent.nameRu),
    )
}

@Composable
fun LeanAddSwatch(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    label: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .border(1.dp, LeanColors.Outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(label?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier),
        contentAlignment = Alignment.Center,
    ) {
        LeanIconImage(LeanIcon.Plus, tint = LeanColors.TextSecondary, modifier = Modifier.size(size * PlusRatio))
    }
}

private fun inkOn(fill: Color): Color =
    if (fill.luminance() > 0.42f) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.88f)

private const val RingInsetRatio = 5f / 36f
private const val CheckRatio = 14f / 36f
private const val PlusRatio = 16f / 36f
