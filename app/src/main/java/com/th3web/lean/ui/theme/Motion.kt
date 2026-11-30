package com.th3web.lean.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring as coreSpring
import androidx.compose.animation.core.tween as coreTween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

object LeanMotion {
    val scale: Float get() = LeanOptions.motionDurationScale

    val enabled: Boolean get() = scale > 0f

    fun durationMs(ms: Int): Int = (ms * scale).toInt().coerceAtLeast(1)

    fun <T> tween(ms: Int, easing: Easing = FastOutSlowInEasing): FiniteAnimationSpec<T> =
        if (enabled) coreTween<T>(durationMs(ms), easing = easing) else snap<T>()

    fun <T> loop(
        ms: Int,
        easing: Easing = LinearEasing,
        repeatMode: RepeatMode = RepeatMode.Restart,
    ): InfiniteRepeatableSpec<T> =
        infiniteRepeatable(coreTween<T>(durationMs(ms), easing = easing), repeatMode)

    fun <T> spring(stiffness: Float = Spring.StiffnessMedium): FiniteAnimationSpec<T> =
        if (enabled) coreSpring<T>(stiffness = stiffness) else snap<T>()
}

@Composable
fun motionAllowed(): Boolean {
    if (!LeanMotion.enabled) return false
    if (!LeanOptions.respectSystemAnimations) return true
    return systemAnimatorsEnabled(LocalContext.current)
}

internal fun systemAnimatorsEnabled(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ValueAnimator.areAnimatorsEnabled()
    } else {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }

@Composable
fun rememberTapHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember<() -> Unit>(haptics) {
        {
            when (LeanOptions.haptics) {
                "none" -> Unit
                "light" -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                else -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
}
