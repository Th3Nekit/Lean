package com.th3web.lean.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

fun Modifier.leanBackground(): Modifier = composed {
    this.drawWithCache {
        val base = LeanColors.Background
        val accent = LeanColors.Accent
        val light = LeanColors.light
        when (LeanOptions.bgStyle) {
            "vignette" -> {
                val radius = max(size.width, size.height) * VignetteReach
                val centre = Offset(size.width / 2f, size.height / 2f)
                val brush = if (LeanColors.amoled) {
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = VignetteAlpha), Color.Transparent),
                        center = centre,
                        radius = radius,
                    )
                } else {
                    Brush.radialGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = VignetteAlpha)),
                        center = centre,
                        radius = radius,
                    )
                }
                onDrawBehind {
                    drawRect(base)
                    drawRect(brush)
                }
            }
            "gradient" -> {
                val brush = Brush.verticalGradient(
                    listOf(base, lerp(base, LeanColors.Surface, GradientReach)),
                )
                onDrawBehind { drawRect(brush) }
            }
            "grain" -> {
                val brush = ShaderBrush(ImageShader(GrainTile, TileMode.Repeated, TileMode.Repeated))
                val tint = ColorFilter.tint(if (light) Color.Black else Color.White)
                onDrawBehind {
                    drawRect(base)
                    drawRect(brush = brush, alpha = GrainAlpha, colorFilter = tint)
                }
            }
            "snow" -> {
                val washAlpha = if (light) 0.12f else 0.11f
                val sky = Brush.verticalGradient(
                    colors = listOf(
                        lerp(base, accent, washAlpha),
                        base,
                        lerp(base, LeanColors.Surface, 0.32f),
                    ),
                )
                onDrawBehind { drawRect(sky) }
            }
            "image" -> {
                val image = BackgroundImage.forBlur(if (LeanPower.frugal) 0 else LeanOptions.bgImageBlur)
                if (image == null) {
                    onDrawBehind { drawRect(base) }
                } else {
                    val plan = backgroundImagePlan(image, size, base)
                    onDrawBehind { drawBackgroundImage(plan) }
                }
            }
            else -> onDrawBehind { drawRect(base) }
        }
    }
}

fun DrawScope.drawWinterSkyBackdrop(
    base: Color,
    accent: Color,
    light: Boolean,
) {
    val washAlpha = if (light) 0.12f else 0.11f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(lerp(base, accent, washAlpha), base),
            startY = 0f,
            endY = size.height * 0.58f,
        ),
    )
}

private const val VignetteReach = 0.78f

private const val VignetteAlpha = 0.06f

private const val GradientReach = 0.6f

private const val GrainAlpha = 0.03f

private const val GrainTileSide = 64

private val GrainTile: ImageBitmap by lazy {
    val pixels = IntArray(GrainTileSide * GrainTileSide)
    val random = Random(0x1EA4)
    for (i in pixels.indices) {
        pixels[i] = (random.nextInt(256) shl 24) or 0x00FFFFFF
    }
    Bitmap.createBitmap(pixels, GrainTileSide, GrainTileSide, Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

data class BackgroundImagePlan(
    val image: ImageBitmap,
    val dstOffset: IntOffset,
    val dstSize: IntSize,
    val filter: ColorFilter?,
    val base: Color,
    val scrim: Color,
)

fun backgroundImagePlan(image: ImageBitmap, size: Size, base: Color): BackgroundImagePlan {
    val zoom = LeanOptions.bgImageZoom / 100f
    val scale = max(size.width / image.width, size.height / image.height) * zoom
    val w = image.width * scale
    val h = image.height * scale
    val left = (size.width - w) / 2f
    val top = when (LeanOptions.bgImageAlign) {
        "top" -> 0f
        "bottom" -> size.height - h
        else -> (size.height - h) / 2f
    }
    val saturation = LeanOptions.bgImageSaturation / 100f
    return BackgroundImagePlan(
        image = image,
        dstOffset = IntOffset(left.toInt(), top.toInt()),
        dstSize = IntSize(w.toInt(), h.toInt()),
        filter = if (saturation >= 1f) null else {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
        },
        base = base,
        scrim = base.copy(alpha = LeanOptions.bgImageDim / 100f),
    )
}

fun DrawScope.drawBackgroundImage(plan: BackgroundImagePlan) {
    clipRect {
        drawRect(plan.base)
        drawImage(
            image = plan.image,
            dstOffset = plan.dstOffset,
            dstSize = plan.dstSize,
            colorFilter = plan.filter,
        )
        drawRect(plan.scrim)
    }
}

fun DrawScope.drawBackgroundSlice(plan: BackgroundImagePlan, origin: Offset, overlay: Color) {
    val imageLeft = plan.dstOffset.x.toFloat()
    val imageTop = plan.dstOffset.y.toFloat()
    val imageRight = imageLeft + plan.dstSize.width
    val imageBottom = imageTop + plan.dstSize.height

    val visibleLeft = max(imageLeft, origin.x)
    val visibleTop = max(imageTop, origin.y)
    val visibleRight = min(imageRight, origin.x + size.width)
    val visibleBottom = min(imageBottom, origin.y + size.height)

    val covered = visibleLeft <= origin.x && visibleTop <= origin.y &&
        visibleRight >= origin.x + size.width && visibleBottom >= origin.y + size.height
    if (!covered) drawRect(plan.base)

    if (visibleRight > visibleLeft && visibleBottom > visibleTop && plan.dstSize.width > 0 &&
        plan.dstSize.height > 0
    ) {
        val scaleX = plan.image.width.toFloat() / plan.dstSize.width
        val scaleY = plan.image.height.toFloat() / plan.dstSize.height
        val srcLeft = floor((visibleLeft - imageLeft) * scaleX).toInt().coerceIn(0, plan.image.width)
        val srcTop = floor((visibleTop - imageTop) * scaleY).toInt().coerceIn(0, plan.image.height)
        val srcRight = ceil((visibleRight - imageLeft) * scaleX).toInt().coerceIn(srcLeft, plan.image.width)
        val srcBottom = ceil((visibleBottom - imageTop) * scaleY).toInt().coerceIn(srcTop, plan.image.height)
        val dstLeft = floor(visibleLeft - origin.x).toInt()
        val dstTop = floor(visibleTop - origin.y).toInt()
        val dstRight = ceil(visibleRight - origin.x).toInt()
        val dstBottom = ceil(visibleBottom - origin.y).toInt()
        if (srcRight > srcLeft && srcBottom > srcTop && dstRight > dstLeft && dstBottom > dstTop) {
            drawImage(
                image = plan.image,
                srcOffset = IntOffset(srcLeft, srcTop),
                srcSize = IntSize(srcRight - srcLeft, srcBottom - srcTop),
                dstOffset = IntOffset(dstLeft, dstTop),
                dstSize = IntSize(dstRight - dstLeft, dstBottom - dstTop),
                colorFilter = plan.filter,
            )
        }
    }

    drawRect(overlay)
}

fun compositeOver(top: Color, bottom: Color): Color {
    val at = top.alpha
    val ab = bottom.alpha
    val outA = at + ab * (1f - at)
    if (outA <= 0f) return Color.Transparent
    val w = ab * (1f - at)
    return Color(
        red = (top.red * at + bottom.red * w) / outA,
        green = (top.green * at + bottom.green * w) / outA,
        blue = (top.blue * at + bottom.blue * w) / outA,
        alpha = outA,
    )
}
