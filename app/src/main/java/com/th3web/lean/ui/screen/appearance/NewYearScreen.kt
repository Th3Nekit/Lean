package com.th3web.lean.ui.screen.appearance

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.th3web.lean.LeanApp
import com.th3web.lean.data.AppearanceRanges
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.ui.NewFeature
import com.th3web.lean.ui.components.LeanDivider
import com.th3web.lean.ui.components.LeanGroup
import com.th3web.lean.ui.components.LeanNavItem
import com.th3web.lean.ui.components.LeanSectionLabel
import com.th3web.lean.ui.components.LeanSlider
import com.th3web.lean.ui.components.LeanToggleItem
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.rememberNew
import com.th3web.lean.ui.screen.AppearanceHeader
import com.th3web.lean.ui.screen.HubScaffold
import com.th3web.lean.ui.screen.KnobHint
import com.th3web.lean.ui.screen.KnobSegments
import com.th3web.lean.ui.screen.rememberAppearanceEditor
import com.th3web.lean.ui.screen.rememberLook
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.tr

@Composable
fun AppearanceNewYearScreen(onBack: () -> Unit) {
    val repo = LeanApp.instance.settings
    val settings by repo.state.collectAsStateWithLifecycle()
    val editor = rememberAppearanceEditor(settings)
    val look = rememberLook(settings)
    rememberNew(NewFeature.NEW_YEAR_THEME)

    var densityDraft by remember { mutableStateOf<Int?>(null) }
    var sizeDraft by remember { mutableStateOf<Int?>(null) }
    var speedDraft by remember { mutableStateOf<Int?>(null) }
    var windDraft by remember { mutableStateOf<Int?>(null) }
    var brightnessDraft by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(settings.nySnowDensity) { densityDraft = null }
    LaunchedEffect(settings.nySnowSize) { sizeDraft = null }
    LaunchedEffect(settings.nySnowSpeed) { speedDraft = null }
    LaunchedEffect(settings.nySnowWind) { windDraft = null }
    LaunchedEffect(settings.nyGarlandBrightness) { brightnessDraft = null }

    val anyActive = settings.nySnow || settings.nyGarland || settings.nyFrost

    HubScaffold(
        tr("Новогоднее оформление"),
        onBack,
        header = { AppearanceHeader(look, settings.appearancePreview, sceneSwitcher = true) },
    ) {
        KnobHint(tr("Каждый элемент включается отдельно и работает поверх любой темы, AMOLED и вашей картинки на фоне."))

        LeanSectionLabel(tr("Снегопад"))
        LeanGroup {
            LeanToggleItem(
                LeanIcon.Cloud,
                LeanColors.Accent,
                tr("Снег на экране"),
                tr("Многослойный снег с мягкими хлопьями, кристаллами и живыми порывами ветра"),
                settings.nySnow,
            ) { on -> editor.edit { setNySnow(on) } }
        }
        if (settings.nySnow) {
            LeanSectionLabel(tr("Плотность снега"))
            LeanSlider(
                value = densityDraft ?: settings.nySnowDensity,
                onValueChange = { v -> densityDraft = v },
                onValueChangeFinished = { v ->
                    densityDraft = v
                    editor.edit { setNySnowDensity(v) }
                },
                range = AppearanceRanges.NY_SNOW_DENSITY_MIN..AppearanceRanges.NY_SNOW_DENSITY_MAX,
                step = 5,
                valueLabel = "${densityDraft ?: settings.nySnowDensity}%",
            )

            LeanSectionLabel(tr("Размер снежинок"))
            LeanSlider(
                value = sizeDraft ?: settings.nySnowSize,
                onValueChange = { v -> sizeDraft = v },
                onValueChangeFinished = { v ->
                    sizeDraft = v
                    editor.edit { setNySnowSize(v) }
                },
                range = AppearanceRanges.NY_SNOW_SIZE_MIN..AppearanceRanges.NY_SNOW_SIZE_MAX,
                step = 5,
                valueLabel = "${sizeDraft ?: settings.nySnowSize}%",
            )

            LeanSectionLabel(tr("Скорость падения"))
            LeanSlider(
                value = speedDraft ?: settings.nySnowSpeed,
                onValueChange = { v -> speedDraft = v },
                onValueChangeFinished = { v ->
                    speedDraft = v
                    editor.edit { setNySnowSpeed(v) }
                },
                range = AppearanceRanges.NY_SNOW_SPEED_MIN..AppearanceRanges.NY_SNOW_SPEED_MAX,
                step = 5,
                valueLabel = "${speedDraft ?: settings.nySnowSpeed}%",
            )

            LeanSectionLabel(tr("Ветер и порывы"))
            LeanSlider(
                value = windDraft ?: settings.nySnowWind,
                onValueChange = { v -> windDraft = v },
                onValueChangeFinished = { v ->
                    windDraft = v
                    editor.edit { setNySnowWind(v) }
                },
                range = AppearanceRanges.NY_SNOW_WIND_MIN..AppearanceRanges.NY_SNOW_WIND_MAX,
                step = 5,
                valueLabel = "${windDraft ?: settings.nySnowWind}%",
            )
            KnobHint(tr("0% — тихий отвесный снег, 100% — боковой ветер с порывами."))
        }

        LeanSectionLabel(tr("Гирлянда"))
        LeanGroup {
            LeanToggleItem(
                LeanIcon.Pulse,
                LeanColors.Ember,
                tr("Гирлянда сверху"),
                tr("Провод с мягкими светящимися огоньками под строкой состояния"),
                settings.nyGarland,
            ) { on -> editor.edit { setNyGarland(on) } }
        }
        if (settings.nyGarland) {
            KnobSegments(
                tr("Палитра огней"),
                listOf(tr("Тёплый"), tr("Лёд"), tr("Классика")),
                GARLAND_STYLES.indexOf(settings.nyGarlandStyle).coerceAtLeast(0),
            ) { i -> editor.edit { setNyGarlandStyle(GARLAND_STYLES[i]) } }

            KnobSegments(
                tr("Режим свечения"),
                listOf(tr("Мерцание"), tr("Волна"), tr("Ровный")),
                GARLAND_MODES.indexOf(settings.nyGarlandMode).coerceAtLeast(0),
            ) { i -> editor.edit { setNyGarlandMode(GARLAND_MODES[i]) } }

            LeanSectionLabel(tr("Яркость гирлянды"))
            LeanSlider(
                value = brightnessDraft ?: settings.nyGarlandBrightness,
                onValueChange = { v -> brightnessDraft = v },
                onValueChangeFinished = { v ->
                    brightnessDraft = v
                    editor.edit { setNyGarlandBrightness(v) }
                },
                range = AppearanceRanges.NY_GARLAND_BRIGHTNESS_MIN..AppearanceRanges.NY_GARLAND_BRIGHTNESS_MAX,
                step = 5,
                valueLabel = "${brightnessDraft ?: settings.nyGarlandBrightness}%",
            )
        }

        LeanSectionLabel(tr("Атмосфера"))
        LeanGroup {
            LeanToggleItem(
                LeanIcon.Palette,
                LeanColors.Blue,
                tr("Морозное сияние"),
                tr("Мягкая ледяная дымка и иней по верхнему краю экрана"),
                settings.nyFrost,
            ) { on -> editor.edit { setNyFrost(on) } }
        }

        Spacer(Modifier.height(14.dp))
        LeanGroup {
            LeanNavItem(
                LeanIcon.Palette,
                LeanColors.Accent,
                if (anyActive) tr("Выключить все новогодние эффекты") else tr("Включить всё сразу"),
                subtitle = if (anyActive) {
                    tr("Убрать снег, гирлянду и иней, не меняя вашу тему")
                } else {
                    tr("Включить снег, гирлянду и морозное сияние поверх текущей темы")
                },
            ) {
                if (anyActive) {
                    editor.edit {
                        setNySnow(false)
                        setNyGarland(false)
                        setNyFrost(false)
                    }
                } else {
                    editor.edit {
                        setNySnow(true)
                        setNyGarland(true)
                        setNyFrost(true)
                    }
                }
            }
            if (settings.nySnow || settings.nyGarland) {
                LeanDivider()
                LeanNavItem(
                    LeanIcon.Refresh,
                    LeanColors.TextSecondary,
                    tr("Сбросить параметры снега и гирлянды"),
                    subtitle = tr("Вернуть стандартную плотность, размер, скорость и яркость"),
                ) {
                    editor.edit {
                        setNySnowDensity(SettingsDefaults.NY_SNOW_DENSITY)
                        setNySnowSize(SettingsDefaults.NY_SNOW_SIZE)
                        setNySnowSpeed(SettingsDefaults.NY_SNOW_SPEED)
                        setNySnowWind(SettingsDefaults.NY_SNOW_WIND)
                        setNyGarlandStyle(SettingsDefaults.NY_GARLAND_STYLE)
                        setNyGarlandMode(SettingsDefaults.NY_GARLAND_MODE)
                        setNyGarlandBrightness(SettingsDefaults.NY_GARLAND_BRIGHTNESS)
                    }
                }
            }
        }
    }
}

private val GARLAND_STYLES = listOf("warm", "frost", "classic")
private val GARLAND_MODES = listOf("twinkle", "wave", "steady")
