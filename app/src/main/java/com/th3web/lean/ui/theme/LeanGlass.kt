package com.th3web.lean.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo

internal fun glassPanelIsInvisible(): Boolean =
    LeanOptions.glassPanels && LeanOptions.glassTint <= 0

fun Modifier.leanGlass(shape: Shape, fill: Color): Modifier {
    val samplesBackdrop = LeanOptions.glassPanels &&
        LeanOptions.bgStyle == "image" &&
        LeanOptions.glassTint > 0
    return this.clip(shape)
        .then(GlassElement(fill))
        .then(if (samplesBackdrop) Modifier.graphicsLayer() else Modifier)
}

private data class GlassElement(val fill: Color) : ModifierNodeElement<GlassNode>() {
    override fun create(): GlassNode = GlassNode(fill)

    override fun update(node: GlassNode) {
        node.fill = fill
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "leanGlass"
        properties["fill"] = fill
    }
}

private class GlassNode(var fill: Color) :
    Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var origin = Offset.Zero
    private var root = Size.Zero

    private var positionMatters = false

    override fun onPlaced(coordinates: LayoutCoordinates) {
        val nextOrigin = coordinates.positionInRoot()
        val size = coordinates.findRootCoordinates().size
        val nextRoot = Size(size.width.toFloat(), size.height.toFloat())
        if (nextOrigin != origin || nextRoot != root) {
            origin = nextOrigin
            root = nextRoot
            if (positionMatters) invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val glassOn = LeanOptions.glassPanels
        val seeThrough = glassOn &&
            currentValueOf(LocalGlassBackdrop) &&
            LeanOptions.bgStyle == "image" &&
            !LeanPower.frugal
        if (glassPanelIsInvisible()) {
            positionMatters = false
            drawContent()
            return
        }
        val image = if (seeThrough) BackgroundImage.forBlur(glassBlur()) else null
        positionMatters = image != null
        val plan = if (image != null) GlassPlan.of(image, root, LeanColors.Background) else null
        val tinted = if (glassOn) fill.copy(alpha = LeanOptions.glassTint / 100f) else fill
        when {
            image == null -> drawRect(tinted)
            plan == null -> drawRect(tinted)
            else -> drawBackgroundSlice(
                plan,
                origin,
                compositeOver(top = tinted, bottom = plan.scrim),
            )
        }
        drawContent()
    }
}

val LocalGlassBackdrop = staticCompositionLocalOf { false }

@Composable
fun GlassBackdrop(content: @Composable () -> Unit) {
    val painted = LeanOptions.bgStyle == "image"
    CompositionLocalProvider(LocalGlassBackdrop provides painted, content = content)
}

private object GlassPlan {
    private var image: ImageBitmap? = null
    private var window: Size = Size.Zero
    private var base: Color = Color.Unspecified
    private var look: Int = Int.MIN_VALUE
    private var plan: BackgroundImagePlan? = null

    fun of(
        image: ImageBitmap,
        window: Size,
        base: Color,
    ): BackgroundImagePlan? {
        if (window.width <= 0f || window.height <= 0f) return null
        val look = LeanOptions.bgImageZoom * 31 + LeanOptions.bgImageAlign.hashCode() * 7 +
            LeanOptions.bgImageSaturation * 3 + LeanOptions.bgImageDim
        val cached = plan
        if (cached != null && this.image === image && this.window == window &&
            this.base == base && this.look == look
        ) {
            return cached
        }
        val fresh = backgroundImagePlan(image, window, base)
        this.image = image
        this.window = window
        this.base = base
        this.look = look
        plan = fresh
        return fresh
    }
}

internal fun glassBlur(): Int {
    val background = LeanOptions.bgImageBlur
    val frosted = maxOf(background, GlassMinBlur)
    val density = LeanOptions.glassTint.coerceIn(0, 100)
    return background + (frosted - background) * density / 100
}

private const val GlassMinBlur = 45
