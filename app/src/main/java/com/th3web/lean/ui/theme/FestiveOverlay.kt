package com.th3web.lean.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class FestiveConfig(
    val snow: Boolean,
    val snowDensity: Int,
    val snowSize: Int,
    val snowSpeed: Int,
    val snowWind: Int,
    val garland: Boolean,
    val garlandStyle: String,
    val garlandMode: String,
    val garlandBrightness: Int,
    val frost: Boolean,
) {
    val anyEnabled: Boolean get() = snow || garland || frost
    val animated: Boolean get() = snow || (garland && garlandMode != "steady")
}

fun currentFestiveConfig(): FestiveConfig = FestiveConfig(
    snow = LeanOptions.nySnow,
    snowDensity = LeanOptions.nySnowDensity,
    snowSize = LeanOptions.nySnowSize,
    snowSpeed = LeanOptions.nySnowSpeed,
    snowWind = LeanOptions.nySnowWind,
    garland = LeanOptions.nyGarland,
    garlandStyle = LeanOptions.nyGarlandStyle,
    garlandMode = LeanOptions.nyGarlandMode,
    garlandBrightness = LeanOptions.nyGarlandBrightness,
    frost = LeanOptions.nyFrost,
)

fun AppearanceSpec.festiveConfig(): FestiveConfig = FestiveConfig(
    snow = nySnow,
    snowDensity = nySnowDensity,
    snowSize = nySnowSize,
    snowSpeed = nySnowSpeed,
    snowWind = nySnowWind,
    garland = nyGarland,
    garlandStyle = nyGarlandStyle,
    garlandMode = nyGarlandMode,
    garlandBrightness = nyGarlandBrightness,
    frost = nyFrost,
)

@Composable
fun rememberFestiveClock(active: Boolean): Float {
    var elapsedSec by remember { mutableFloatStateOf(FESTIVE_STATIC_SEC) }
    LaunchedEffect(active) {
        if (!active) {
            elapsedSec = FESTIVE_STATIC_SEC
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                }
                lastNanos = frameNanos
            }
        }
    }
    return elapsedSec
}

@Composable
fun FestiveOverlay(modifier: Modifier = Modifier) {
    val config = currentFestiveConfig()
    if (!config.anyEnabled) return
    val allowMotion = motionAllowed() && !LeanPower.frugal && config.animated
    val timeSec = rememberFestiveClock(allowMotion)
    val accent = LeanColors.Accent
    val light = LeanColors.light

    Box(modifier = modifier.fillMaxSize()) {
        if (config.frost || config.snow) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (config.frost) {
                    drawFestiveFrost(accent = accent, light = light)
                }
                if (config.snow) {
                    drawRealisticSnow(
                        config = config,
                        accent = accent,
                        light = light,
                        timeSec = timeSec,
                        compact = false,
                    )
                }
            }
        }
        if (config.garland) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(GarlandBandHeight),
            ) {
                drawFestiveGarland(
                    config = config,
                    light = light,
                    timeSec = timeSec,
                    compact = false,
                )
            }
        }
    }
}

internal fun DrawScope.drawFestiveFrost(
    accent: Color,
    light: Boolean,
    compact: Boolean = false,
) {
    val tint = if (light) lerp(accent, FrostIceLight, 0.45f) else lerp(FrostIceDark, accent, 0.35f)
    val topAlpha = when {
        compact && light -> 0.14f
        compact -> 0.16f
        light -> 0.13f
        else -> 0.15f
    }
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                tint.copy(alpha = topAlpha),
                tint.copy(alpha = topAlpha * 0.36f),
                Color.Transparent,
            ),
            startY = 0f,
            endY = size.height * if (compact) 0.45f else 0.28f,
        ),
    )
    val cornerRadius = size.width * if (compact) 0.65f else 0.52f
    val cornerAlpha = topAlpha * 0.55f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tint.copy(alpha = cornerAlpha), Color.Transparent),
            center = Offset(0f, 0f),
            radius = cornerRadius,
        ),
        radius = cornerRadius,
        center = Offset(0f, 0f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tint.copy(alpha = cornerAlpha * 0.85f), Color.Transparent),
            center = Offset(size.width, 0f),
            radius = cornerRadius,
        ),
        radius = cornerRadius,
        center = Offset(size.width, 0f),
    )
}

internal fun DrawScope.drawRealisticSnow(
    config: FestiveConfig,
    accent: Color,
    light: Boolean,
    timeSec: Float,
    compact: Boolean = false,
) {
    val width = size.width.coerceAtLeast(1f)
    val height = size.height.coerceAtLeast(1f)
    val densityFrac = (config.snowDensity.coerceIn(15, 100) / 100f)
    val maxFlakes = if (compact) 46 else SnowParticlePool.size
    val count = (maxFlakes * (0.22f + densityFrac * 0.78f)).toInt().coerceIn(12, maxFlakes)
    val sizeMul = (config.snowSize.coerceIn(60, 160) / 100f) * if (compact) 0.72f else 1f
    val speedMul = config.snowSpeed.coerceIn(40, 180) / 100f
    val windNorm = config.snowWind.coerceIn(0, 100) / 100f

    val gust = 0.68f * sin(timeSec * 0.37f) + 0.32f * sin(timeSec * 0.89f + 1.35f)
    val windPxPerSec = windNorm * (56f + 22f * gust).dp.toPx() * if (compact) 0.65f else 1f

    val coreColor = if (light) lerp(accent, SnowLightCore, 0.38f) else SnowDarkCore
    val haloColor = if (light) lerp(accent, SnowLightHalo, 0.55f) else lerp(SnowDarkHalo, accent, 0.25f)

    for (i in 0 until count) {
        val p = SnowParticlePool[i]
        val fallSpeedPx = p.baseSpeedDp.dp.toPx() * speedMul * if (compact) 0.72f else 1f
        val ySpan = height + 36.dp.toPx()
        val yOffset = (p.y0 * ySpan + timeSec * fallSpeedPx) % ySpan
        val y = yOffset - 18.dp.toPx()

        val sway = (
            sin(timeSec * p.swayFreq + p.phase) * 0.68f +
                cos(timeSec * p.swayFreq * 0.47f + p.phase * 1.7f) * 0.32f
            ) * p.swayAmpDp.dp.toPx() * (0.65f + windNorm * 0.65f) * if (compact) 0.65f else 1f
        val drift = timeSec * windPxPerSec * p.windResponse
        val xRaw = p.x0 * width + drift + sway
        val x = ((xRaw % width) + width) % width

        val edgeFadeTop = (yOffset / (ySpan * 0.08f)).coerceIn(0f, 1f)
        val edgeFadeBottom = ((ySpan - yOffset) / (ySpan * 0.10f)).coerceIn(0f, 1f)
        val shimmer = 0.86f + 0.14f * sin(timeSec * p.twinkleFreq + p.phase * 2.1f)
        val alpha = (p.alpha * edgeFadeTop * edgeFadeBottom * shimmer * if (light) 1.05f else 1f)
            .coerceIn(0f, 0.92f)
        if (alpha <= 0.01f) continue

        val r = p.radiusDp.dp.toPx() * sizeMul
        val center = Offset(x, y)

        when (p.kind) {
            FlakeKind.Mist -> {
                drawCircle(
                    color = haloColor.copy(alpha = alpha * 0.42f),
                    radius = r * 1.85f,
                    center = center,
                )
                drawCircle(
                    color = coreColor.copy(alpha = alpha * 0.82f),
                    radius = r,
                    center = center,
                )
            }
            FlakeKind.Soft -> {
                drawCircle(
                    color = haloColor.copy(alpha = alpha * 0.22f),
                    radius = r * 2.15f,
                    center = center,
                )
                drawCircle(
                    color = coreColor.copy(alpha = alpha * 0.56f),
                    radius = r * 1.25f,
                    center = center,
                )
                drawCircle(
                    color = coreColor.copy(alpha = alpha * 0.94f),
                    radius = r * 0.62f,
                    center = center,
                )
            }
            FlakeKind.Crystal -> {
                drawCircle(
                    color = haloColor.copy(alpha = alpha * 0.24f),
                    radius = r * 1.75f,
                    center = center,
                )
                val rotation = p.phase * 57.3f + timeSec * p.spinDegPerSec
                val mainStroke = (r * 0.20f).coerceAtLeast(0.85f)
                val branchStroke = (mainStroke * 0.72f).coerceAtLeast(0.65f)
                val cColor = coreColor.copy(alpha = alpha * 0.90f)
                rotate(degrees = rotation, pivot = center) {
                    for (arm in 0 until 6) {
                        val rad = arm * (PI / 3.0)
                        val cosA = cos(rad).toFloat()
                        val sinA = sin(rad).toFloat()
                        val tip = Offset(x + cosA * r, y + sinA * r)
                        drawLine(
                            color = cColor,
                            start = center,
                            end = tip,
                            strokeWidth = mainStroke,
                            cap = StrokeCap.Round,
                        )
                        if (!compact && r >= 4.5f) {
                            val midX = x + cosA * (r * 0.58f)
                            val midY = y + sinA * (r * 0.58f)
                            val bLen = r * 0.34f
                            val leftRad = rad + 0.62
                            val rightRad = rad - 0.62
                            drawLine(
                                color = cColor,
                                start = Offset(midX, midY),
                                end = Offset(midX + cos(leftRad).toFloat() * bLen, midY + sin(leftRad).toFloat() * bLen),
                                strokeWidth = branchStroke,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = cColor,
                                start = Offset(midX, midY),
                                end = Offset(midX + cos(rightRad).toFloat() * bLen, midY + sin(rightRad).toFloat() * bLen),
                                strokeWidth = branchStroke,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    drawCircle(color = coreColor.copy(alpha = alpha), radius = r * 0.22f, center = center)
                }
            }
            FlakeKind.Bokeh -> {
                val outerR = r * 1.55f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = alpha * 0.42f),
                            haloColor.copy(alpha = alpha * 0.20f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = outerR,
                    ),
                    radius = outerR,
                    center = center,
                )
            }
        }
    }
}

internal fun DrawScope.drawFestiveGarland(
    config: FestiveConfig,
    light: Boolean,
    timeSec: Float,
    compact: Boolean = false,
) {
    val width = size.width.coerceAtLeast(1f)
    val palette = garlandPalette(config.garlandStyle)
    val brightness = (config.garlandBrightness.coerceIn(30, 100) / 100f) * if (light) 0.92f else 1f
    val wireColor = if (light) GarlandWireLight else GarlandWireDark
    val socketColor = if (light) GarlandSocketLight else GarlandSocketDark

    val swagCount = if (compact) 2 else 3
    val swagWidth = width / swagCount
    val anchorY = if (compact) 1.5.dp.toPx() else 2.dp.toPx()
    val sag = if (compact) 10.dp.toPx() else 16.dp.toPx()
    val bulbsPerSwag = if (compact) 4 else 5
    val totalBulbs = swagCount * bulbsPerSwag

    val wirePath = Path()
    wirePath.moveTo(-4f, anchorY)
    for (s in 0 until swagCount) {
        val x0 = s * swagWidth
        val xMid = x0 + swagWidth * 0.5f
        val x1 = x0 + swagWidth
        wirePath.quadraticTo(xMid, anchorY + sag * 2f, x1, anchorY)
    }
    drawPath(
        path = wirePath,
        color = wireColor,
        style = Stroke(width = if (compact) 1.1.dp.toPx() else 1.4.dp.toPx(), cap = StrokeCap.Round),
    )

    val bulbRx = (if (compact) 2.2f else 3.1f).dp.toPx()
    val bulbRy = (if (compact) 3.1f else 4.5f).dp.toPx()
    val socketH = (if (compact) 1.7f else 2.4f).dp.toPx()
    val socketW = (if (compact) 2.0f else 2.8f).dp.toPx()
    val haloRadius = (if (compact) 11f else 17f).dp.toPx()

    var bulbIdx = 0
    for (s in 0 until swagCount) {
        val x0 = s * swagWidth
        for (k in 0 until bulbsPerSwag) {
            val t = (k + 0.5f) / bulbsPerSwag
            val bx = x0 + swagWidth * t
            val oneMinusT = 1f - t
            val by = anchorY + 2f * oneMinusT * t * sag * 2f
            val slopeDy = (2f * (1f - 2f * t) * sag * 2f) / swagWidth
            val tiltDeg = (atan2(slopeDy.toDouble(), 1.0) * (180.0 / PI)).toFloat() * 0.35f

            val intensity = bulbIntensity(
                mode = config.garlandMode,
                index = bulbIdx,
                total = totalBulbs,
                timeSec = timeSec,
            ) * brightness

            val bulbColor = palette[bulbIdx % palette.size]
            val bulbCenter = Offset(bx, by + socketH + bulbRy * 0.78f)
            val glowAlpha = (0.44f * intensity).coerceIn(0.05f, 0.55f)
            val coreAlpha = (0.38f + 0.62f * intensity).coerceIn(0.28f, 1f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        bulbColor.copy(alpha = glowAlpha),
                        bulbColor.copy(alpha = glowAlpha * 0.32f),
                        Color.Transparent,
                    ),
                    center = bulbCenter,
                    radius = haloRadius * (0.78f + 0.32f * intensity),
                ),
                radius = haloRadius * (0.78f + 0.32f * intensity),
                center = bulbCenter,
            )

            rotate(degrees = tiltDeg, pivot = Offset(bx, by)) {
                drawRect(
                    color = socketColor,
                    topLeft = Offset(bx - socketW / 2f, by - 0.5f),
                    size = Size(socketW, socketH + 0.8f),
                )
                drawOval(
                    color = bulbColor.copy(alpha = coreAlpha),
                    topLeft = Offset(bx - bulbRx, by + socketH - 0.4f),
                    size = Size(bulbRx * 2f, bulbRy * 2f),
                )
                drawOval(
                    color = Color.White.copy(alpha = (0.28f + 0.58f * intensity).coerceIn(0.2f, 0.9f)),
                    topLeft = Offset(bx - bulbRx * 0.45f, by + socketH + bulbRy * 0.25f),
                    size = Size(bulbRx * 0.9f, bulbRy * 0.95f),
                )
            }
            bulbIdx++
        }
    }
}

internal fun bulbIntensity(
    mode: String,
    index: Int,
    total: Int,
    timeSec: Float,
): Float = when (mode) {
    "steady" -> 0.88f
    "wave" -> {
        val phase = (index.toFloat() / total.coerceAtLeast(1)) * (2.0 * PI)
        val wave = 0.5f + 0.5f * sin(timeSec * 2.2 - phase).toFloat()
        0.34f + 0.66f * wave * wave
    }
    else -> {
        val freq = 1.15f + (index % 5) * 0.29f
        val offset = index * 1.618f
        val pulse = 0.5f + 0.5f * sin(timeSec * freq + offset)
        val slow = 0.5f + 0.5f * sin(timeSec * 0.43f + index * 0.9f)
        0.32f + 0.68f * (pulse * 0.72f + slow * 0.28f)
    }
}

private fun garlandPalette(style: String): List<Color> = when (style) {
    "frost" -> GarlandFrostColors
    "classic" -> GarlandClassicColors
    else -> GarlandWarmColors
}

private enum class FlakeKind { Mist, Soft, Crystal, Bokeh }

private data class SnowParticle(
    val x0: Float,
    val y0: Float,
    val radiusDp: Float,
    val baseSpeedDp: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val windResponse: Float,
    val alpha: Float,
    val twinkleFreq: Float,
    val spinDegPerSec: Float,
    val kind: FlakeKind,
)

private val SnowParticlePool: List<SnowParticle> = buildList {
    val rng = Random(0x20261225)
    repeat(110) { idx ->
        val layer = when {
            idx < 36 -> 0
            idx < 74 -> 1
            idx < 100 -> 2
            else -> 3
        }
        val kind = when (layer) {
            0 -> FlakeKind.Mist
            1 -> FlakeKind.Soft
            2 -> if (idx % 3 == 0) FlakeKind.Crystal else FlakeKind.Soft
            else -> FlakeKind.Bokeh
        }
        val radius = when (layer) {
            0 -> 0.85f + rng.nextFloat() * 0.65f
            1 -> 1.55f + rng.nextFloat() * 1.10f
            2 -> if (kind == FlakeKind.Crystal) 3.4f + rng.nextFloat() * 1.9f else 2.4f + rng.nextFloat() * 1.25f
            else -> 4.8f + rng.nextFloat() * 2.6f
        }
        val speed = when (layer) {
            0 -> 14f + rng.nextFloat() * 10f
            1 -> 26f + rng.nextFloat() * 16f
            2 -> 42f + rng.nextFloat() * 22f
            else -> 58f + rng.nextFloat() * 24f
        }
        val alpha = when (layer) {
            0 -> 0.16f + rng.nextFloat() * 0.14f
            1 -> 0.30f + rng.nextFloat() * 0.20f
            2 -> 0.44f + rng.nextFloat() * 0.24f
            else -> 0.28f + rng.nextFloat() * 0.16f
        }
        val windResp = when (layer) {
            0 -> 0.42f + rng.nextFloat() * 0.20f
            1 -> 0.72f + rng.nextFloat() * 0.25f
            2 -> 1.00f + rng.nextFloat() * 0.30f
            else -> 1.30f + rng.nextFloat() * 0.25f
        }
        add(
            SnowParticle(
                x0 = rng.nextFloat(),
                y0 = rng.nextFloat(),
                radiusDp = radius,
                baseSpeedDp = speed,
                swayAmpDp = 5f + layer * 4.5f + rng.nextFloat() * 6f,
                swayFreq = 0.55f + rng.nextFloat() * 0.85f,
                phase = rng.nextFloat() * (2.0 * PI).toFloat(),
                windResponse = windResp,
                alpha = alpha,
                twinkleFreq = 0.9f + rng.nextFloat() * 1.6f,
                spinDegPerSec = (if (rng.nextBoolean()) 1f else -1f) * (10f + rng.nextFloat() * 22f),
                kind = kind,
            ),
        )
    }
}

private val GarlandBandHeight = 46.dp
private const val FESTIVE_STATIC_SEC = 4.2f

private val SnowDarkCore = Color(0xFFF6FAFF)
private val SnowDarkHalo = Color(0xFFCDE5FF)
private val SnowLightCore = Color(0xFF9EC3E6)
private val SnowLightHalo = Color(0xFFBBD7F2)
private val FrostIceDark = Color(0xFF9FD4F5)
private val FrostIceLight = Color(0xFF8ABEE6)

private val GarlandWireDark = Color(0xFF2B3532).copy(alpha = 0.82f)
private val GarlandWireLight = Color(0xFF42524C).copy(alpha = 0.68f)
private val GarlandSocketDark = Color(0xFF202A27)
private val GarlandSocketLight = Color(0xFF3A4943)

private val GarlandWarmColors = listOf(
    Color(0xFFFFD584),
    Color(0xFFFFBA5A),
    Color(0xFFFFE7B0),
    Color(0xFFF5A94C),
)

private val GarlandFrostColors = listOf(
    Color(0xFFA8DCFF),
    Color(0xFFEAF6FF),
    Color(0xFF7EC4F8),
    Color(0xFFCBE8FF),
)

private val GarlandClassicColors = listOf(
    Color(0xFFE86A6A),
    Color(0xFFFFCE6B),
    Color(0xFF66C892),
    Color(0xFF7FC4F7),
    Color(0xFFFFA95B),
)
