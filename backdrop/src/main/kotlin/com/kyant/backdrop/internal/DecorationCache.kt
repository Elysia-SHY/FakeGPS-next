package com.kyant.backdrop.internal

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection

/**
 * One display list per decoration node. Position and the live backdrop are
 * deliberately excluded. The outline comes from ShapeProvider, which retains
 * it until the shape or its geometry changes.
 */
internal class DecorationCache<T : Any> {
    private var style: T? = null
    private var outline: Outline? = null
    private var size = Size.Unspecified
    private var density = 0f
    private var direction = LayoutDirection.Ltr

    fun needsRecording(
        style: T,
        outline: Outline,
        size: Size,
        density: Float,
        direction: LayoutDirection
    ): Boolean {
        if (this.style == style && this.outline === outline && this.size == size &&
            this.density == density && this.direction == direction
        ) return false

        this.style = style
        this.outline = outline
        this.size = size
        this.density = density
        this.direction = direction
        return true
    }

    fun clear() {
        style = null
        outline = null
    }
}
