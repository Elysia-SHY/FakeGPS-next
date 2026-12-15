package com.kyant.backdrop.internal

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecorationCacheTest {
    private val cache = DecorationCache<String>()
    private val bounds = Outline.Rectangle(Rect(0f, 0f, 120f, 80f))

    private fun record(
        style: String = "light",
        outline: Outline = bounds,
        size: Size = Size(120f, 80f),
        density: Float = 2f,
        direction: LayoutDirection = LayoutDirection.Ltr
    ) = cache.needsRecording(style, outline, size, density, direction)

    @Test fun unchangedDecorationRecordsOnceUntilDetached() {
        assertEquals(1, (1..120).count { record() })
        cache.clear()
        assertTrue(record())
        assertFalse(record())
    }

    @Test fun invalidatesWhenDrawingInputsChange() {
        assertTrue(record())
        assertTrue(record(style = "dark"))
        assertTrue(record())
        assertTrue(record(outline = Outline.Rectangle(bounds.rect)))
        assertTrue(record())
        assertTrue(record(size = Size(121f, 80f)))
        assertTrue(record())
        assertTrue(record(density = 3f))
        assertTrue(record())
        assertTrue(record(direction = LayoutDirection.Rtl))
        assertFalse(record(direction = LayoutDirection.Rtl))
    }
}
