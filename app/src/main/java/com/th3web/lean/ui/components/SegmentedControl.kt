package com.th3web.lean.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val crowded = options.size > 3
    val style = if (crowded || LeanOptions.textScale >= 110) tightChipStyle() else LeanType.chip
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selectedIndex,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                icon = { if (!crowded) SegmentedButtonDefaults.Icon(i == selectedIndex) },
            ) {
                Text(label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun tightChipStyle(): TextStyle = LeanType.chip.copy(
    fontSize = LeanType.chip.fontSize * TightChipScale,
    lineHeight = LeanType.chip.lineHeight * TightChipScale,
)

private const val TightChipScale = 0.88f
