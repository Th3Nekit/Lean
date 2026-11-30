package com.th3web.lean.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.LeanApp
import com.th3web.lean.ui.components.LeanSplash
import com.th3web.lean.ui.components.LeanSplashScrim
import com.th3web.lean.ui.theme.BackgroundImage
import com.th3web.lean.ui.theme.LeanOptions

@Composable
fun LaunchScreen() {
    var done by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val firstFrame = withFrameNanos { it }
        if (LeanOptions.bgStyle == "image" && BackgroundImage.exists(LeanApp.instance)) {
            withTimeoutOrNull(MAX_HOLD_MS) {
                while (BackgroundImage.bitmap == null) delay(POLL_MS)
            }
        }
        while (withFrameNanos { it } - firstFrame < MIN_HOLD_MS * 1_000_000L) Unit
        ready = true
    }

    val alpha by animateFloatAsState(
        targetValue = if (ready) 0f else 1f,
        animationSpec = tween(durationMillis = FADE_MS),
        label = "splash-alpha",
        finishedListener = { if (it == 0f) done = true },
    )

    if (done) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        LeanSplashScrim(alpha)
        LeanSplash(alpha = alpha)
    }
}

private const val MIN_HOLD_MS = 1_100L
private const val MAX_HOLD_MS = 2_500L
private const val FADE_MS = 260
private const val POLL_MS = 30L
