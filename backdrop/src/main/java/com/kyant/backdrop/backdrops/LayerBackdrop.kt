package com.kyant.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.InverseLayerScope

private val DefaultOnDraw: ContentDrawScope.() -> Unit = { drawContent() }

@Composable
fun rememberLayerBackdrop(
    graphicsLayer: GraphicsLayer = rememberGraphicsLayer(),
    onDraw: ContentDrawScope.() -> Unit = DefaultOnDraw
): LayerBackdrop {
    return remember(graphicsLayer, onDraw) {
        LayerBackdrop(graphicsLayer, onDraw)
    }
}

@Stable
class LayerBackdrop internal constructor(
    val graphicsLayer: GraphicsLayer,
    internal val onDraw: ContentDrawScope.() -> Unit
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    internal var layerCoordinates: LayoutCoordinates? by mutableStateOf(null)
    val originInWindow: Offset
        get() = layerCoordinates?.takeIf { it.isAttached }?.positionInWindow() ?: Offset.Zero
    var hasRecordedContent: Boolean by mutableStateOf(false)
        internal set
    val isReady: Boolean
        get() = hasRecordedContent && layerCoordinates?.isAttached == true
    var isRecording: Boolean = false
        internal set
    var version: Long by mutableLongStateOf(0L)
        internal set
    internal var lastRecordedSize: IntSize = IntSize.Zero
    internal var lastSnapshotKey: Any? = null
    internal var lastRefreshTick: Long = -1L
    internal var lastResumeGeneration: Int = -1
    internal var needsReRecord: Boolean = false

    fun invalidateSnapshot() {
        needsReRecord = true
        lastSnapshotKey = null
        lastRefreshTick = -1L
        lastResumeGeneration = -1
    }

    private var inverseLayerScope: InverseLayerScope? = null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        if (!hasRecordedContent || isRecording) return
        val coords = coordinates ?: return
        val layerCoords = layerCoordinates ?: return
        if (!coords.isAttached || !layerCoords.isAttached) return
        withTransform({
            if (layerBlock != null) {
                with(obtainInverseLayerScope()) { inverseTransform(density, layerBlock) }
            }
            val offset =
                try {
                    layerCoords.localPositionOf(coords)
                } catch (_: Exception) {
                    coords.positionInWindow() - layerCoords.positionInWindow()
                }
            translate(-offset.x, -offset.y)
        }) {
            drawLayer(graphicsLayer)
        }
    }

    private fun obtainInverseLayerScope(): InverseLayerScope {
        return inverseLayerScope?.apply { reset() }
            ?: InverseLayerScope().also { inverseLayerScope = it }
    }
}
