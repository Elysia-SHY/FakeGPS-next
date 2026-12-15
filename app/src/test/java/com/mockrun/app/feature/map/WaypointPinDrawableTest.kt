package com.mockrun.app.feature.map

import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "420dpi", application = Application::class)
class WaypointPinDrawableTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun drawingPreservesLegacyShapeColorsAndAllDigits() {
        val cases = listOf(1 to false, 2 to false, 12 to false, 317 to false, 10000 to true)
        val channels = intArrayOf(0, 8, 16, 24)
        for ((number, terminal) in cases) {
            val icon = MapPinHelper.getWaypointPin(context, number, terminal)
            val expected = legacyIcon(number, terminal)
            val actual = render(icon, icon.intrinsicWidth, icon.intrinsicHeight)
            assertEquals(expected.width, actual.width)
            assertEquals(expected.height, actual.height)
            val left = pixels(expected)
            val right = pixels(actual)
            for (i in left.indices) {
                for (shift in channels) {
                    val diff = kotlin.math.abs((left[i] ushr shift and 255) - (right[i] ushr shift and 255))
                    check(diff <= 2) { "Waypoint $number, pixel $i, channel $shift differs by $diff" }
                }
            }
            expected.recycle()
            actual.recycle()
        }
    }

    @Test
    fun sameNumberHasIndependentBoundsAlphaAndTint() {
        val normal = MapPinHelper.getWaypointPin(context, 37, false)
        val modified = MapPinHelper.getWaypointPin(context, 37, false)
        assertNotSame(normal, modified)
        val full = render(normal, normal.intrinsicWidth, normal.intrinsicHeight)
        modified.alpha = 128
        modified.setTintList(ColorStateList(arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
            intArrayOf(Color.RED, Color.BLUE)))
        assertTrue(modified.isStateful)
        modified.state = intArrayOf(android.R.attr.state_pressed)
        val width = modified.intrinsicWidth * 2
        val height = modified.intrinsicHeight + 8
        val mixed = render(modified, width, height, 7)
        assertEquals(normal.intrinsicWidth, normal.bounds.width())
        assertEquals(255, normal.alpha)
        assertEquals(128, Color.alpha(mixed.getPixel(7 + width / 2, 7 + height / 2)))
        assertEquals(Color.RED and 0xFFFFFF, mixed.getPixel(7 + width / 2, 7 + height / 2) and 0xFFFFFF)
        assertEquals(0, Color.alpha(mixed.getPixel(0, 0)))
        assertEquals(255, Color.alpha(full.getPixel(full.width / 2, full.height / 2)))
        full.recycle()
        mixed.recycle()
    }

    @Test
    fun thousandsOfMarkerIconsDoNotOwnIndividualBitmaps() {
        val icons = List(6_000) { i -> MapPinHelper.getWaypointPin(context, i + 1, i == 5_999) }
        assertTrue(icons.none { it is BitmapDrawable })
        assertFalse(icons[0] === icons[1])
        val labelA = render(icons[4_444], icons[4_444].intrinsicWidth, icons[4_444].intrinsicHeight)
        val labelB = render(icons[4_445], icons[4_445].intrinsicWidth, icons[4_445].intrinsicHeight)
        assertFalse(pixels(labelA).contentEquals(pixels(labelB)))
        labelA.recycle()
        labelB.recycle()
    }

    @Test
    fun intrinsicDimensionsFollowNewContextDensity() {
        val d = Configuration(context.resources.configuration).apply { densityDpi = 320 }
        val lowerDensity = context.createConfigurationContext(d)
        val dense = MapPinHelper.getWaypointPin(context, 19, false)
        val lower = MapPinHelper.getWaypointPin(lowerDensity, 19, false)
        fun expected(c: Context) = (34 * c.resources.displayMetrics.density).toInt()
        assertEquals(expected(context), dense.intrinsicWidth)
        assertEquals(expected(lowerDensity), lower.intrinsicWidth)
        assertEquals(lower.intrinsicWidth, lower.intrinsicHeight)
        assertTrue(dense.intrinsicWidth > lower.intrinsicWidth)
    }

    private fun render(icon: Drawable, width: Int, height: Int, offset: Int = 0): Bitmap {
        val result = Bitmap.createBitmap(width + offset * 2, height + offset * 2, Bitmap.Config.ARGB_8888)
        icon.setBounds(offset, offset, offset + width, offset + height)
        icon.draw(Canvas(result))
        return result
    }

    private fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

    /** Old raster icon, independent of the new shared renderer. */
    private fun legacyIcon(number: Int, terminal: Boolean): Bitmap {
        val density = context.resources.displayMetrics.density
        val side = (34 * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = side / 2f
        canvas.drawCircle(center, center + 1.5f * density, center - 1.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(62, 0, 0, 0)
        })
        canvas.drawCircle(center, center, center - 3f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(when {
                number == 1 -> "#34C759"
                terminal -> "#FF9500"
                else -> "#0F6C6D"
            })
        })
        canvas.drawCircle(center, center, center - 3.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        })
        val label = number.toString()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (if (label.length > 2) 10f else 12f) * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = text.fontMetrics.run { center - (ascent + descent) / 2f }
        canvas.drawText(label, center, baseline, text)
        return bitmap
    }
}
