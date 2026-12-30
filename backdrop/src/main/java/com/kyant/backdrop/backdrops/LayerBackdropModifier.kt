package com.kyant.backdrop.backdrops

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.recordLayer
import kotlin.math.roundToInt

fun Modifier.layerBackdrop(
    backdrop: LayerBackdrop,
    enabled: Boolean = true,
    snapshotKey: Any? = null,
    freeze: Boolean = false,
    refreshTick: Long = 0L
): Modifier =
    this then LayerBackdropElement(
        backdrop = backdrop,
        enabled = enabled,
        snapshotKey = snapshotKey,
        freeze = freeze,
        refreshTick = refreshTick
    )

private class LayerBackdropElement(
    val backdrop: LayerBackdrop,
    val enabled: Boolean,
    val snapshotKey: Any?,
    val freeze: Boolean,
    val refreshTick: Long
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode {
        return LayerBackdropNode(
            backdrop = backdrop,
            enabled = enabled,
            snapshotKey = snapshotKey,
            freeze = freeze,
            refreshTick = refreshTick
        )
    }

    override fun update(node: LayerBackdropNode) {
        val prevEnabled = node.enabled
        val prevFreeze = node.freeze
        node.backdrop = backdrop
        node.enabled = enabled
        node.snapshotKey = snapshotKey
        node.freeze = freeze
        node.refreshTick = refreshTick
        if (enabled && (!prevEnabled || (freeze && !prevFreeze))) {
            backdrop.invalidateSnapshot()
        }
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
        properties["enabled"] = enabled
        properties["snapshotKey"] = snapshotKey
        properties["freeze"] = freeze
        properties["refreshTick"] = refreshTick
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false
        if (backdrop != other.backdrop) return false
        if (enabled != other.enabled) return false
        if (snapshotKey != other.snapshotKey) return false
        if (freeze != other.freeze) return false
        if (refreshTick != other.refreshTick) return false
        return true
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + enabled.hashCode()
        result = 31 * result + (snapshotKey?.hashCode() ?: 0)
        result = 31 * result + freeze.hashCode()
        result = 31 * result + refreshTick.hashCode()
        return result
    }
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop,
    var enabled: Boolean,
    var snapshotKey: Any?,
    var freeze: Boolean,
    var refreshTick: Long
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!enabled || size.isUnspecified || size.width < 1f || size.height < 1f) return
        val curSize = IntSize(
            size.width.roundToInt().coerceAtLeast(1),
            size.height.roundToInt().coerceAtLeast(1)
        )
        val sizeChanged = curSize != backdrop.lastRecordedSize
        val shouldRecord = when {
            freeze -> !backdrop.hasRecordedContent || sizeChanged
            snapshotKey != null -> !backdrop.hasRecordedContent || sizeChanged ||
                backdrop.lastSnapshotKey != snapshotKey || backdrop.lastRefreshTick != refreshTick
            else -> true
        }
        if (shouldRecord) {
            backdrop.isRecording = true
            try {
                recordLayer(this@LayerBackdropNode, backdrop.graphicsLayer, curSize) {
                    backdrop.onDraw(this@draw)
                }
                backdrop.lastRecordedSize = curSize
                backdrop.lastSnapshotKey = snapshotKey
                backdrop.lastRefreshTick = refreshTick
                backdrop.hasRecordedContent = true
                backdrop.version++
            } finally {
                backdrop.isRecording = false
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
    }
}
