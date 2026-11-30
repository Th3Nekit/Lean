package com.th3web.lean.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.th3web.lean.LeanApp
import com.th3web.lean.ui.I18n
import java.util.Locale

@Composable
fun LeanTheme(content: @Composable () -> Unit) {
    val settings by LeanApp.instance.settings.flow
        .collectAsStateWithLifecycle(initialValue = LeanApp.instance.settings.initial)
    val systemDark = isSystemInDarkTheme()
    val nightNow = rememberNightWindow(settings)
    val wallpaperSeed = rememberWallpaperSeed(settings)
    val lang = when (settings.language) {
        "en" -> "en"
        "ru" -> "ru"
        else -> if (Locale.getDefault().language == "en") "en" else "ru"
    }
    val spec = remember(settings, systemDark, nightNow, wallpaperSeed) {
        settings.appearanceSpec(systemDark, nightNow, wallpaperSeed)
    }
    SideEffect { LeanAppearance.apply(spec) }
    LaunchedEffect(lang) {
        I18n.lang = lang
    }
    LaunchedEffect(spec.bgStyle) {
        if (spec.bgStyle == "image") BackgroundImage.ensureLoaded(LeanApp.instance)
    }
    val palette = remember(spec) { leanPalette(spec) }
    val typography = remember(spec) { leanTypography(spec) }
    val shapes = remember(spec) { leanShapes(spec.corner) }
    MaterialTheme(
        colorScheme = palette.scheme,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
