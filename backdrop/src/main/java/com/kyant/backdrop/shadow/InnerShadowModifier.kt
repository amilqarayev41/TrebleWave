package com.kyant.backdrop.shadow

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.BackdropLifecycleRegistry
import com.kyant.backdrop.ShapeProvider
import com.kyant.backdrop.clipOutline

internal class InnerShadowElement(
    val shapeProvider: ShapeProvider,
    val shadow: () -> InnerShadow?
) : ModifierNodeElement<InnerShadowNode>() {

    override fun create(): InnerShadowNode {
        return InnerShadowNode(shapeProvider, shadow)
    }

    override fun update(node: InnerShadowNode) {
        node.shapeProvider = shapeProvider
        node.shadow = shadow
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "innerShadow"
        properties["shapeProvider"] = shapeProvider
        properties["shadow"] = shadow
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InnerShadowElement) return false

        if (shapeProvider != other.shapeProvider) return false
        if (shadow != other.shadow) return false

        return true
    }

    override fun hashCode(): Int {
        var result = shapeProvider.hashCode()
        result = 31 * result + shadow.hashCode()
        return result
    }
}

internal class InnerShadowNode(
    var shapeProvider: ShapeProvider,
    var shadow: () -> InnerShadow?
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var shadowLayer: GraphicsLayer? = null

    private val paint = Paint()
    private var clipPath: Path? = null

    private var prevRadius = Float.NaN
    private var hasCachedLayer = false
    private var cachedSize: Size = Size.Unspecified
    private var cachedDensity: Float = Float.NaN
    private var cachedLayoutDirection: LayoutDirection? = null
    private var cachedShape: Shape? = null
    private var cachedColor: Color = Color.Unspecified
    private var cachedOffset: DpOffset = DpOffset.Unspecified
    private var cachedOutline: Outline? = null
    private var cachedResumeGen: Int = -1

    override fun ContentDrawScope.draw() {
        drawContent()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val shadow = shadow() ?: return
        if (shadow.alpha <= 0.001f) return

        val shadowLayer = shadowLayer
        if (shadowLayer != null && size.isSpecified && size.width >= 1f && size.height >= 1f) {
            val radius = shadow.radius.toPx()
            val curResumeGen = BackdropLifecycleRegistry.resumeGeneration
            val curShape = shapeProvider.shape
            val needsRecord = !hasCachedLayer ||
                cachedResumeGen != curResumeGen ||
                cachedSize != size ||
                cachedDensity != density ||
                cachedLayoutDirection != layoutDirection ||
                cachedShape != curShape ||
                cachedColor != shadow.color ||
                cachedOffset != shadow.offset

            val outline = if (needsRecord || cachedOutline == null) {
                curShape.createOutline(size, layoutDirection, this).also { cachedOutline = it }
            } else {
                cachedOutline!!
            }
            val clipPath =
                if (outline is Outline.Rounded) {
                    clipPath ?: Path().also { clipPath = it }
                } else {
                    null
                }

            if (prevRadius != radius) {
                shadowLayer.renderEffect =
                    if (radius > 0f) {
                        BlurEffect(radius, radius, TileMode.Decal)
                    } else {
                        null
                    }
                prevRadius = radius
            }

            if (needsRecord) {
                val offsetX = shadow.offset.x.toPx()
                val offsetY = shadow.offset.y.toPx()
                configurePaint(shadow)
                shadowLayer.record {
                    val canvas = drawContext.canvas
                    canvas.save()
                    canvas.clipOutline(outline, clipPath)
                    canvas.drawOutline(outline, paint)
                    canvas.translate(offsetX, offsetY)
                    canvas.drawOutline(outline, ShadowMaskPaint)
                    canvas.translate(-offsetX, -offsetY)
                    canvas.restore()
                }
                cachedSize = size
                cachedDensity = this.density
                cachedLayoutDirection = layoutDirection
                cachedShape = curShape
                cachedColor = shadow.color
                cachedOffset = shadow.offset
                cachedResumeGen = curResumeGen
                hasCachedLayer = true
            }

            shadowLayer.alpha = shadow.alpha
            shadowLayer.blendMode = shadow.blendMode

            val canvas = drawContext.canvas
            canvas.save()
            canvas.clipOutline(outline, clipPath)
            drawLayer(shadowLayer)
            canvas.restore()
        }
    }

    override fun onAttach() {
        val graphicsContext = requireGraphicsContext()
        shadowLayer =
            graphicsContext.createGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
            }
        hasCachedLayer = false
        prevRadius = Float.NaN
    }

    override fun onDetach() {
        val graphicsContext = requireGraphicsContext()
        shadowLayer?.let { layer ->
            graphicsContext.releaseGraphicsLayer(layer)
            shadowLayer = null
        }
        clipPath = null
        cachedOutline = null
        hasCachedLayer = false
        prevRadius = Float.NaN
    }

    private fun DrawScope.configurePaint(shadow: InnerShadow) {
        paint.color = shadow.color
    }
}

private val ShadowMaskPaint = Paint().apply {
    blendMode = BlendMode.Clear
}
