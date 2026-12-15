package com.th3web.lean.ui.screen.appearance

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.core.AppIcon
import com.th3web.lean.ui.Routes
import com.th3web.lean.ui.components.LeanDivider
import com.th3web.lean.ui.components.LeanGroup
import com.th3web.lean.ui.components.LeanNavItem
import com.th3web.lean.ui.components.LeanSectionLabel
import com.th3web.lean.ui.components.LeanToggleItem
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.screen.APP_ICON_OPTIONS
import com.th3web.lean.ui.screen.AppearanceHeader
import com.th3web.lean.ui.screen.HubScaffold
import com.th3web.lean.ui.screen.KnobHint
import com.th3web.lean.ui.screen.KnobSegments
import com.th3web.lean.ui.screen.appIconPreview
import com.th3web.lean.ui.screen.languageLabel
import com.th3web.lean.ui.screen.rememberAppearanceEditor
import com.th3web.lean.ui.screen.rememberLook
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanType
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.th3web.lean.data.AppearanceRanges
import com.th3web.lean.data.Settings
import com.th3web.lean.ui.components.LeanSlider
import com.th3web.lean.ui.screen.AppearanceEditor
import com.th3web.lean.ui.theme.BackgroundImage
import com.th3web.lean.ui.tr

@Composable
fun AppearanceSystemScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val repo = LeanApp.instance.settings
    val settings by repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val editor = rememberAppearanceEditor(settings)
    val look = rememberLook(settings)

    HubScaffold(
        tr("Фон и система"),
        onBack,
        header = { AppearanceHeader(look, settings.appearancePreview) },
    ) {
        LeanSectionLabel(tr("Фон приложения"))
        val bgOptions = listOf(
            "flat" to tr("Ровный"),
            "vignette" to tr("Виньетка"),
            "gradient" to tr("Градиент"),
            "grain" to tr("Зерно"),
            "snow" to tr("Снег"),
            "image" to tr("Картинка"),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            bgOptions.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { (key, label) ->
                        val selected = settings.bgStyle == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(LeanCorner.Card)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.secondaryContainer else LeanColors.Surface,
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) LeanColors.Accent else LeanColors.Outline,
                                    shape = LeanCorner.Card,
                                )
                                .selectable(selected = selected, role = Role.RadioButton) {
                                    editor.edit {
                                        setBgStyle(key)
                                        if (key == "snow" && !settings.nySnow) setNySnow(true)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else LeanColors.TextPrimary,
                                style = LeanType.chip,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        KnobHint(tr("«Снег» — зимний фон; сам снегопад, гирлянду и иней можно включать и настраивать отдельно поверх любого фона. «Зерно» убирает полосы на AMOLED."))

        Spacer(Modifier.height(10.dp))
        LeanGroup {
            LeanNavItem(
                LeanIcon.Cloud,
                LeanColors.Accent,
                tr("Новогоднее оформление"),
                subtitle = tr("Настроить плотность и ветер снега, гирлянду и иней"),
            ) { onNavigate(Routes.APPEARANCE_NEW_YEAR) }
        }

        if (settings.bgStyle == "image") {
            BackgroundImagePicker(settings, editor)
        }

        KnobSegments(
            tr("Системные панели"),
            listOf(tr("Авто"), tr("Светлые значки"), tr("Тёмные значки")),
            SYSBAR_INKS.indexOf(settings.sysbarInk).coerceAtLeast(0),
        ) { i -> editor.edit { setSysbarInk(SYSBAR_INKS[i]) } }
        KnobHint(tr("Цвет значков статус-бара и панели навигации. «Авто» выводит его из темы."))

        Spacer(Modifier.height(14.dp))
        LeanGroup {
            LeanToggleItem(
                LeanIcon.Power, LeanColors.Accent, tr("Экран запуска под тему"),
                tr("Окно запуска красится в цвет вашей темы, а не в один фиксированный"),
                settings.splashTheme,
            ) { on -> editor.edit { setSplashTheme(on) } }
            LeanDivider()
            LeanToggleItem(
                LeanIcon.Speed, LeanColors.Blue, tr("Скорость в шторке"),
                tr("Показывать ↓/↑ в постоянном уведомлении"), settings.showSpeedInNotification,
            ) { on -> scope.launch { repo.setShowSpeedInNotification(on) } }
        }

        LeanSectionLabel(tr("Иконка приложения"))
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
            val gap = 12.dp
            val columns = ((maxWidth + gap) / (MinTileSize + gap))
                .toInt()
                .coerceIn(3, APP_ICON_OPTIONS.size)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                APP_ICON_OPTIONS.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { (key, nameRu) ->
                            Box(Modifier.weight(1f)) {
                                AppIconTile(key, tr(nameRu), settings.appIcon == key) {
                                    scope.launch(Dispatchers.IO) {
                                        repo.setAppIcon(key)
                                        AppIcon.apply(context, key)
                                    }
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        KnobHint(tr("Лаунчер применит иконку не сразу: ярлык может мигнуть, а его место на рабочем столе — сброситься."))

        Spacer(Modifier.height(14.dp))
        LeanGroup {
            LeanNavItem(
                LeanIcon.Lang, LeanColors.Accent, tr("Язык"),
                value = languageLabel(settings.language),
            ) { onNavigate(Routes.LANGUAGE) }
        }
    }
}

@Composable
private fun AppIconTile(key: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val art = appIconPreview(key)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(art),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) LeanColors.Accent else LeanColors.Outline,
                    shape = CircleShape,
                ),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = if (selected) LeanColors.Accent else LeanColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val MinTileSize = 52.dp

private val SYSBAR_INKS = listOf("auto", "light", "dark")

@Composable
private fun BackgroundImagePicker(settings: Settings, editor: AppearanceEditor) {
    val context = LocalContext.current
    var dimDraft by remember { mutableStateOf<Int?>(null) }
    var blurDraft by remember { mutableStateOf<Int?>(null) }
    var satDraft by remember { mutableStateOf<Int?>(null) }
    var zoomDraft by remember { mutableStateOf<Int?>(null) }
    var glassDraft by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(settings.bgImageDim) { dimDraft = null }
    LaunchedEffect(settings.bgImageBlur) { blurDraft = null }
    LaunchedEffect(settings.bgImageSaturation) { satDraft = null }
    LaunchedEffect(settings.bgImageZoom) { zoomDraft = null }
    LaunchedEffect(settings.glassTint) { glassDraft = null }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { BackgroundImage.ensureLoaded(context) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) failed = !BackgroundImage.import(context, uri)
    }

    Spacer(Modifier.height(14.dp))
    LeanGroup {
        LeanNavItem(
            LeanIcon.Palette, LeanColors.Accent, tr("Выбрать картинку"),
            subtitle = if (BackgroundImage.exists(context)) {
                tr("Картинка выбрана")
            } else {
                tr("Изображение из галереи")
            },
        ) { picker.launch("image/*") }
        if (BackgroundImage.exists(context)) {
            LeanDivider()
            LeanNavItem(
                LeanIcon.Refresh, LeanColors.TextSecondary, tr("Убрать картинку"),
            ) { BackgroundImage.clear(context) }
        }
    }
    if (failed) {
        KnobHint(tr("Не удалось прочитать изображение — попробуйте другое."))
    }

    LeanSectionLabel(tr("Затемнение"))
    LeanSlider(
        value = dimDraft ?: settings.bgImageDim,
        onValueChange = { v -> dimDraft = v },
        onValueChangeFinished = { v ->
            dimDraft = v
            editor.edit { setBgImageDim(v) }
        },
        range = AppearanceRanges.BG_IMAGE_DIM_MIN..AppearanceRanges.BG_IMAGE_DIM_MAX,
        valueLabel = "${dimDraft ?: settings.bgImageDim}%",
    )
    KnobHint(tr("Насколько картинка приглушена, чтобы текст и границы оставались читаемыми."))

    LeanSectionLabel(tr("Размытие"))
    LeanSlider(
        value = blurDraft ?: settings.bgImageBlur,
        onValueChange = { v -> blurDraft = v },
        onValueChangeFinished = { v ->
            blurDraft = v
            editor.edit { setBgImageBlur(v) }
        },
        range = AppearanceRanges.BG_IMAGE_BLUR_MIN..AppearanceRanges.BG_IMAGE_BLUR_MAX,
        valueLabel = "${blurDraft ?: settings.bgImageBlur}%",
    )
    KnobHint(tr("Размытая картинка меньше спорит с интерфейсом за внимание."))

    LeanSectionLabel(tr("Насыщенность"))
    LeanSlider(
        value = satDraft ?: settings.bgImageSaturation,
        onValueChange = { v -> satDraft = v },
        onValueChangeFinished = { v ->
            satDraft = v
            editor.edit { setBgImageSaturation(v) }
        },
        range = AppearanceRanges.BG_IMAGE_SATURATION_MIN..AppearanceRanges.BG_IMAGE_SATURATION_MAX,
        valueLabel = "${satDraft ?: settings.bgImageSaturation}%",
    )
    KnobHint(tr("0% — чёрно-белая картинка: цвет остаётся только у акцента."))

    LeanSectionLabel(tr("Масштаб"))
    LeanSlider(
        value = zoomDraft ?: settings.bgImageZoom,
        onValueChange = { v -> zoomDraft = v },
        onValueChangeFinished = { v ->
            zoomDraft = v
            editor.edit { setBgImageZoom(v) }
        },
        range = AppearanceRanges.BG_IMAGE_ZOOM_MIN..AppearanceRanges.BG_IMAGE_ZOOM_MAX,
        step = 5,
        valueLabel = "${zoomDraft ?: settings.bgImageZoom}%",
    )
    KnobHint(tr("Приближение картинки. 100% — она ровно закрывает экран."))

    KnobSegments(
        tr("Положение"),
        listOf(tr("Верх"), tr("Центр"), tr("Низ")),
        BG_IMAGE_ALIGNS.indexOf(settings.bgImageAlign).coerceAtLeast(0),
    ) { i -> editor.edit { setBgImageAlign(BG_IMAGE_ALIGNS[i]) } }
    KnobHint(tr("Какая часть картинки останется видна, если она выше экрана."))

    Spacer(Modifier.height(14.dp))
    LeanGroup {
        LeanToggleItem(
            LeanIcon.Layers, LeanColors.Violet, tr("Стекло"),
            tr("Панели показывают размытый фон сквозь себя"), settings.glassPanels,
        ) { on -> editor.edit { setGlassPanels(on) } }
    }
    if (settings.glassPanels) {
        LeanSectionLabel(tr("Плотность стекла"))
        LeanSlider(
            value = glassDraft ?: settings.glassTint,
            onValueChange = { v -> glassDraft = v },
            onValueChangeFinished = { v ->
                glassDraft = v
                editor.edit { setGlassTint(v) }
            },
            range = AppearanceRanges.GLASS_TINT_MIN..AppearanceRanges.GLASS_TINT_MAX,
            valueLabel = "${glassDraft ?: settings.glassTint}%",
        )
        KnobHint(tr("Чем меньше, тем прозрачнее панели, вплоть до полного слияния с фоном на 0 %. Работает на любом фоне; на картинке читаемость дополнительно держит «Затемнение»."))
    }
}

private val BG_IMAGE_ALIGNS = listOf("top", "center", "bottom")
