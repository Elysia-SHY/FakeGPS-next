package com.kyant.backdrop.backdrops

import androidx.compose.ui.Modifier
import com.kyant.backdrop.canDrawLayers
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.kyant.backdrop.internal.recordLayer
import androidx.compose.ui.unit.IntSize

fun Modifier.layerBackdrop(backdrop: LayerBackdrop): Modifier =
    this then LayerBackdropElement(backdrop)

private class LayerBackdropElement(
    val backdrop: LayerBackdrop
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode {
        return LayerBackdropNode(backdrop)
    }

    override fun update(node: LayerBackdropNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
        }
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false

        if (backdrop != other.backdrop) return false

        return true
    }

    override fun hashCode(): Int {
        return backdrop.hashCode()
    }
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        if (!canDrawLayers) return drawContent()
        // Record once and replay the display list for the visible page. A
        // cropped or customized export still needs its own drawing pass.
        if (backdrop.canReplayContent && size.width > 0f && size.height > 0f) {
            backdrop.captureTopPx = 0
            recordLayer(backdrop.graphicsLayer) { this@draw.drawContent() }
            drawLayer(backdrop.graphicsLayer)
            return
        }

        drawContent()
        val fullHeight = size.height.toInt().coerceAtLeast(1)
        val captureHeight = (
            fullHeight * backdrop.captureHeightFraction.coerceIn(0.05f, 1f)
            ).toInt().coerceIn(1, fullHeight)
        val captureTop = fullHeight - captureHeight
        backdrop.captureTopPx = captureTop
        recordLayer(
            layer = backdrop.graphicsLayer,
            size = IntSize(size.width.toInt().coerceAtLeast(1), captureHeight)
        ) {
            withTransform({
                translate(0f, -captureTop.toFloat())
            }) {
                backdrop.onDraw(this@draw)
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
        backdrop.captureTopPx = 0
    }
}
