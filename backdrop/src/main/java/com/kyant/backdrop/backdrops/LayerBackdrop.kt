package com.kyant.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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

    internal class OwnerEntry(
        val owner: Any,
        val invalidate: () -> Unit,
        var coordinates: LayoutCoordinates? = null
    )

    override val isCoordinatesDependent: Boolean = true

    // LIFO stack of attached screen/layer capture nodes sharing this single GraphicsLayer.
    // Plain non-State fields avoid onGloballyPositioned recomposition churn during scroll/drag.
    private val owners = ArrayList<OwnerEntry>()
    private var exportedCoordinates: LayoutCoordinates? = null

    internal var layerCoordinates: LayoutCoordinates?
        get() = owners.lastOrNull()?.coordinates ?: exportedCoordinates
        set(value) {
            exportedCoordinates = value
            updateReadiness()
        }

    val originInWindow: Offset
        get() = layerCoordinates?.takeIf { it.isAttached }?.positionInWindow() ?: Offset.Zero

    private var _hasRecordedContent: Boolean = false
    var hasRecordedContent: Boolean
        get() = _hasRecordedContent
        internal set(value) {
            if (_hasRecordedContent != value) {
                _hasRecordedContent = value
                updateReadiness()
            }
        }

    // Only flips when readiness genuinely changes (false <-> true), never on scroll/position updates.
    private var readyState: Boolean by mutableStateOf(false)

    val isReady: Boolean
        get() = readyState && layerCoordinates?.isAttached == true

    var isRecording: Boolean = false
        internal set

    var version: Long = 0L
        internal set

    internal var lastRecordedSize: IntSize = IntSize.Zero
    internal var lastSnapshotKey: Any? = null
    internal var lastRefreshTick: Long = -1L
    internal var lastResumeGeneration: Int = -1
    internal var needsReRecord: Boolean = false

    internal fun attachOwner(owner: Any, invalidate: () -> Unit, coordinates: LayoutCoordinates? = null) {
        val existingIdx = owners.indexOfFirst { it.owner === owner }
        val entry = if (existingIdx >= 0) {
            owners.removeAt(existingIdx).also {
                if (coordinates != null) it.coordinates = coordinates
            }
        } else {
            OwnerEntry(owner = owner, invalidate = invalidate, coordinates = coordinates)
        }
        owners.add(entry)
        needsReRecord = true
        lastSnapshotKey = null
        updateReadiness()
    }

    internal fun updateOwnerCoordinates(owner: Any, coordinates: LayoutCoordinates) {
        val idx = owners.indexOfFirst { it.owner === owner }
        if (idx >= 0) {
            owners[idx].coordinates = coordinates
            if (idx == owners.lastIndex) {
                updateReadiness()
            }
        }
    }

    internal fun detachOwner(owner: Any) {
        val idx = owners.indexOfFirst { it.owner === owner }
        if (idx >= 0) {
            val wasTop = idx == owners.lastIndex
            owners.removeAt(idx)
            if (wasTop) {
                val nextTop = owners.lastOrNull()
                if (nextTop != null) {
                    needsReRecord = true
                    lastSnapshotKey = null
                    nextTop.invalidate()
                }
                updateReadiness()
            }
        }
    }

    internal fun isActiveOwner(owner: Any): Boolean {
        return owners.lastOrNull()?.owner === owner
    }

    private fun updateReadiness() {
        val nowReady = _hasRecordedContent && layerCoordinates?.isAttached == true
        if (readyState != nowReady) {
            readyState = nowReady
        }
    }

    fun invalidateSnapshot() {
        needsReRecord = true
        lastSnapshotKey = null
        lastRefreshTick = -1L
        lastResumeGeneration = -1
        owners.lastOrNull()?.invalidate?.invoke()
    }

    private var inverseLayerScope: InverseLayerScope? = null

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        if (!_hasRecordedContent || isRecording) return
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
