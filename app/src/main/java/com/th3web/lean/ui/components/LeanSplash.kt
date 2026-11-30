package com.th3web.lean.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.theme.LeanColors

@Composable
fun LeanSplash(modifier: Modifier = Modifier, alpha: Float = 1f) {
    val transition = rememberInfiniteTransition(label = "splash")
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val entrance by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "splash-entrance",
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(132.dp)) {
            val unit = size.minDimension / 28f
            val centre = Offset(size.width / 2f, size.height / 2f)

            val grow = 0.72f + 0.28f * entrance
            val bigRadius = unit * 11f * (0.92f + 0.08f * breathe) * grow
            rotate(degrees = spin * 0.35f - 40f * (1f - entrance), pivot = centre) {
                drawPath(
                    path = sparkle(centre, bigRadius),
                    color = Color.White.copy(alpha = alpha * entrance),
                )
            }

            val follow = ((entrance - 0.25f) / 0.75f).coerceIn(0f, 1f)
            val smallCentre = Offset(centre.x + unit * 7.2f, centre.y - unit * 8.1f)
            val smallRadius = bigRadius * 0.376f * (1.1f - 0.2f * breathe) * follow
            rotate(degrees = -spin * 0.8f + 60f * (1f - follow), pivot = smallCentre) {
                drawPath(
                    path = sparkle(smallCentre, smallRadius),
                    color = CompanionInk.copy(
                        alpha = alpha * follow * (0.55f + 0.45f * breathe),
                    ),
                )
            }
        }
    }
}

private val CompanionInk = Color(0xFFAEC2EC)

private fun sparkle(centre: Offset, radius: Float): Path = Path().apply {
    moveTo(centre.x, centre.y - radius)
    repeat(4) { quadrant ->
        var i = 0
        while (i < QUADRANT.size) {
            val c1 = rotate(QUADRANT[i], quadrant)
            val c2 = rotate(QUADRANT[i + 1], quadrant)
            val end = rotate(QUADRANT[i + 2], quadrant)
            cubicTo(
                centre.x + c1.first * radius, centre.y + c1.second * radius,
                centre.x + c2.first * radius, centre.y + c2.second * radius,
                centre.x + end.first * radius, centre.y + end.second * radius,
            )
            i += 3
        }
    }
    close()
}

private fun rotate(p: Pair<Float, Float>, times: Int): Pair<Float, Float> {
    var (x, y) = p
    repeat(times) {
        val nx = -y
        y = x
        x = nx
    }
    return x to y
}

private val QUADRANT = listOf(
    0.0366f to -0.6667f, 0.1301f to -0.4390f, 0.2846f to -0.2846f,
    0.4390f to -0.1301f, 0.6667f to -0.0366f, 1.0000f to 0.0000f,
)

@Composable
fun LeanSplashScrim(alpha: Float) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(LeanColors.Background.copy(alpha = alpha))
    }
}
