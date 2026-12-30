package com.kyant.backdrop

import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal fun DrawScope.recordLayer(
    node: DelegatableNode,
    layer: GraphicsLayer,
    size: IntSize = if (this.size.isUnspecified) {
        IntSize.Zero
    } else {
        IntSize(
            this.size.width.roundToInt().coerceAtLeast(1),
            this.size.height.roundToInt().coerceAtLeast(1)
        )
    },
    block: DrawScope.() -> Unit
) {
    if (size.width <= 0 || size.height <= 0) return
    val density = node.requireDensity()
    layer.record(size) {
        val prevDensity = drawContext.density
        drawContext.density = density
        try {
            this.block()
        } finally {
            drawContext.density = prevDensity
        }
    }
}
