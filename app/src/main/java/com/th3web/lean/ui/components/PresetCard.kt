package com.th3web.lean.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.th3web.lean.data.AppearanceProfile
import com.th3web.lean.data.Settings
import com.th3web.lean.data.mergeInto
import com.th3web.lean.ui.screen.appearance.AppearancePreview
import com.th3web.lean.ui.screen.appearance.PreviewConnected
import com.th3web.lean.ui.screen.appearance.PreviewScene
import com.th3web.lean.ui.screen.appearance.PreviewThumbHeight
import com.th3web.lean.ui.theme.AppearanceSpec
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.appearanceSpec
import com.th3web.lean.ui.theme.leanPalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetCard(
    name: String,
    spec: AppearanceSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    width: Dp = PresetCardWidth,
    isNew: Boolean = false,
) {
    val palette = remember(spec) { leanPalette(spec) }
    Column(
        modifier = modifier
            .width(width)
            .clip(LeanCorner.Card)
            .background(LeanColors.Surface)
            .border(
                width = if (selected) SelectedRim else IdleRim,
                color = if (selected) LeanColors.Accent else LeanColors.Outline,
                shape = LeanCorner.Card,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(PresetCardPad),
    ) {
        Box(Modifier.fillMaxWidth()) {
            AppearancePreview(
                palette = palette,
                spec = spec,
                scene = PreviewScene.HOME,
                state = PreviewConnected,
                animate = false,
                compact = true,
                height = PreviewThumbHeight,
            )
            if (isNew) {
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
                    NewTag()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            color = if (selected) LeanColors.Accent else LeanColors.TextPrimary,
            style = LeanType.chip,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun rememberPresetSpec(profile: AppearanceProfile, systemDark: Boolean): AppearanceSpec =
    remember(profile, systemDark) {
        profile.mergeInto(PresetResolutionBase)
            .appearanceSpec(systemDark = systemDark, nightNow = false, wallpaperSeed = null)
    }

private val PresetResolutionBase = Settings()

val PresetCardWidth = 132.dp
private val PresetCardPad = 8.dp

private val IdleRim = 1.dp
private val SelectedRim = 1.5.dp
