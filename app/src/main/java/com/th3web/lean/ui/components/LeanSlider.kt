package com.th3web.lean.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanType
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeanSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (Int) -> Unit,
    modifier: Modifier = Modifier,
    range: IntRange = 0..100,
    step: Int = 1,
    enabled: Boolean = true,
    label: String? = null,
    valueLabel: String? = null,
) {
    val span = (range.last - range.first).coerceAtLeast(1)
    val stride = step.coerceIn(1, span)
    val steps = (span / stride - 1).coerceAtLeast(0)

    var draft by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(value) { draft = null }
    val shown = (draft ?: value).coerceIn(range.first, range.last)

    Column(modifier.fillMaxWidth()) {
        if (label != null || valueLabel != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (label != null) {
                    Text(
                        label,
                        color = LeanColors.TextPrimary,
                        style = LeanType.rowTitle,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (valueLabel != null) {
                    Text(valueLabel, color = LeanColors.Accent, style = LeanType.valuePill)
                }
            }
        }
        Slider(
            value = shown.toFloat(),
            onValueChange = { raw ->
                val next = raw.roundToInt().coerceIn(range.first, range.last)
                if (next != shown) {
                    draft = next
                    onValueChange(next)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            onValueChangeFinished = { onValueChangeFinished(draft ?: value) },
            steps = steps,
            thumb = { LeanSliderThumb(enabled) },
            track = { state -> LeanSliderTrack(state, enabled) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeanSliderTrack(state: SliderState, enabled: Boolean) {
    val span = state.valueRange.endInclusive - state.valueRange.start
    val fraction = if (span <= 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(TrackHeight)
            .clip(LeanCorner.BarFill)
            .background(LeanColors.BarUnlit),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(TrackHeight)
                .clip(LeanCorner.BarFill)
                .background(if (enabled) LeanColors.Accent else LeanColors.TextTertiary),
        )
    }
}

@Composable
private fun LeanSliderThumb(enabled: Boolean) {
    val fill = if (enabled) LeanColors.Accent else LeanColors.TextTertiary
    Box(
        Modifier
            .size(ThumbSize)
            .clip(CircleShape)
            .background(fill)
            .border(ThumbRim, LeanColors.OnAccent, CircleShape),
    )
}

private val TrackHeight = 6.dp
private val ThumbSize = 20.dp
private val ThumbRim = 2.dp
