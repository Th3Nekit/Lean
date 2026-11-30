package com.th3web.lean.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.leanGlass

@Composable
fun LeanBadge(icon: LeanIcon, tint: Color, size: Dp = LeanMetrics.badgeSize) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(LeanCorner.Badge)
            .background(LeanColors.SurfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        LeanIconImage(icon, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun NewTag() {
    Box(
        Modifier
            .clip(LeanCorner.Tag)
            .background(LeanColors.Accent.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text("New", color = LeanColors.Accent, style = LeanType.tagBadge, maxLines = 1)
    }
}

@Composable
private fun RowTitle(title: String, isNew: Boolean) {
    if (!isNew) {
        Text(title, color = LeanColors.TextPrimary, style = LeanType.rowTitle)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = LeanColors.TextPrimary,
            style = LeanType.rowTitle,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        NewTag()
    }
}

@Composable
fun LeanGroup(content: @Composable ColumnScope.() -> Unit) {
    val outline = LeanMetrics.outlineWidth
    val shape = MaterialTheme.shapes.large
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .leanGlass(shape, MaterialTheme.colorScheme.surfaceContainer),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = if (outline > 0.dp) {
            BorderStroke(outline, MaterialTheme.colorScheme.outlineVariant)
        } else {
            null
        },
        content = content,
    )
}

internal fun leanSectionText(text: String): String =
    if (LeanOptions.sectionCaps) text.uppercase() else text

internal fun leanSectionStyle(): TextStyle = if (LeanOptions.sectionCaps) {
    LeanType.sectionLabel
} else {
    LeanType.sectionLabel.copy(letterSpacing = TextUnit.Unspecified)
}

@Composable
fun LeanSectionLabel(text: String) {
    Text(
        leanSectionText(text),
        color = LeanColors.Accent,
        style = leanSectionStyle(),
        modifier = Modifier.padding(start = LeanMetrics.sectionPad, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun ValuePill(value: String) {
    Box(
        Modifier
            .clip(LeanCorner.ValuePill)
            .background(LeanColors.SurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(value, color = LeanColors.TextSecondary, style = LeanType.valuePill)
    }
}

private val StockRowPadV = 12.dp

private fun rowExtraPadding(): Dp = (LeanMetrics.rowPadV - StockRowPadV).coerceAtLeast(0.dp)

@Composable
fun LeanNavItem(
    icon: LeanIcon,
    tint: Color,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    isNew: Boolean = false,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = rowExtraPadding()),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LeanBadge(icon, tint) },
        headlineContent = { RowTitle(title, isNew) },
        supportingContent = subtitle?.let {
            { Text(it, color = LeanColors.TextSecondary, style = LeanType.meta) }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value != null) {
                    ValuePill(value)
                    Spacer(Modifier.width(8.dp))
                }
                LeanIconImage(LeanIcon.Chev, tint = LeanColors.TextTertiary, modifier = Modifier.size(16.dp))
            }
        },
    )
}

@Composable
fun LeanToggleItem(
    icon: LeanIcon,
    tint: Color,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    isNew: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val strength = LeanOptions.haptics
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptics.leanHaptic(strength)
                    onCheckedChange(it)
                },
            )
            .padding(vertical = rowExtraPadding()),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LeanBadge(icon, tint) },
        headlineContent = { RowTitle(title, isNew) },
        supportingContent = subtitle?.let {
            { Text(it, color = LeanColors.TextSecondary, style = LeanType.meta) }
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
fun LeanChoiceItem(
    icon: LeanIcon,
    tint: Color,
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    isNew: Boolean = false,
    onSelect: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val strength = LeanOptions.haptics
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    if (!selected) {
                        haptics.leanHaptic(strength)
                        onSelect()
                    }
                },
            )
            .padding(vertical = rowExtraPadding()),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LeanBadge(icon, tint) },
        headlineContent = { RowTitle(title, isNew) },
        supportingContent = subtitle?.let {
            { Text(it, color = LeanColors.TextSecondary, style = LeanType.meta) }
        },
        trailingContent = { RadioButton(selected = selected, onClick = null) },
    )
}

internal fun HapticFeedback.leanHaptic(strength: String) {
    when (strength) {
        "none" -> Unit
        "light" -> performHapticFeedback(HapticFeedbackType.TextHandleMove)
        else -> performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun LeanDivider() {
    if (!LeanOptions.showDividers) {
        Spacer(Modifier.height(1.dp))
        return
    }
    HorizontalDivider(
        color = LeanColors.Hairline,
        thickness = 1.dp,
        modifier = Modifier.padding(start = LeanMetrics.dividerIndent),
    )
}
