package com.mockrun.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockGestureMathTest {

    @Test fun onlySupportedDetailedGlassLayersAPressedLensOverPersistentBlur() {
        fun plan(
            glass: Boolean = true,
            detailed: Boolean = true,
            source: Boolean = true,
            blur: Boolean = true,
            refraction: Boolean = true,
            pressed: Boolean = true
        ) = dockBackdropPlan(glass, detailed, source, blur, refraction, pressed)

        assertEquals(DockBackdropPlan(blurChrome = true, refractLens = true), plan())
        val blurOnly = DockBackdropPlan(blurChrome = true, refractLens = false)
        assertEquals(blurOnly, plan(pressed = false))
        assertEquals(blurOnly, plan(refraction = false))
        val neither = DockBackdropPlan(blurChrome = false, refractLens = false)
        assertEquals(neither, plan(detailed = false))
        assertEquals(neither, plan(detailed = false, pressed = false))
        assertEquals(neither, plan(glass = false))
        assertEquals(neither, plan(blur = false))
        assertEquals(neither, plan(source = false))
    }

    @Test
    fun `touch position maps to an indicator centered under the finger`() {
        val tabWidth = 200f

        assertEquals(
            1f,
            indicatorPositionForTouch(xPx = 300f, tabWidthPx = tabWidth, tabCount = 4),
            0.0001f
        )
        assertEquals(
            3f,
            indicatorPositionForTouch(xPx = 700f, tabWidthPx = tabWidth, tabCount = 4),
            0.0001f
        )
    }

    @Test
    fun `indicator travel stays between the first and last tab centers`() {
        val tabWidth = 200f

        assertEquals(
            0f,
            indicatorPositionForTouch(xPx = 10f, tabWidthPx = tabWidth, tabCount = 4),
            0.0001f
        )
        assertEquals(
            3f,
            indicatorPositionForTouch(xPx = 790f, tabWidthPx = tabWidth, tabCount = 4),
            0.0001f
        )
    }

    @Test
    fun `release position resolves to the nearest tab slot`() {
        assertEquals(0, targetIndexForIndicatorPosition(0.49f, tabCount = 4))
        assertEquals(1, targetIndexForIndicatorPosition(0.50f, tabCount = 4))
        assertEquals(2, targetIndexForIndicatorPosition(1.50f, tabCount = 4))
        assertEquals(3, targetIndexForIndicatorPosition(2.90f, tabCount = 4))
    }

    @Test
    fun `single tab and zero width remain safe`() {
        assertEquals(
            0f,
            indicatorPositionForTouch(xPx = 100f, tabWidthPx = 0f, tabCount = 1),
            0.0001f
        )
        assertEquals(
            0f,
            indicatorPositionForTouch(xPx = 100f, tabWidthPx = 0f, tabCount = 4),
            0.0001f
        )
        assertEquals(0, targetIndexForIndicatorPosition(3f, tabCount = 1))
    }

    @Test fun boundaryJitterDoesNotTogglePreview() {
        assertEquals(0, dockPreviewIndex(0.54f, 0, 4))
        assertEquals(1, dockPreviewIndex(0.60f, 0, 4))
        assertEquals(1, dockPreviewIndex(0.46f, 1, 4))
        assertEquals(0, dockPreviewIndex(0.40f, 1, 4))
        assertEquals(3, dockPreviewIndex(3f, 0, 4))
    }

    @Test fun wholeDockReleaseCarriesBoundedMomentumInEitherDirection() {
        val limit = DockBodyMaxTravel.value
        assertEquals(10f, limit, 0.001f)
        assertEquals(280f, dockBodyReleaseVelocity(1_000f, limit), 0.001f)
        assertEquals(-280f, dockBodyReleaseVelocity(-1_000f, limit), 0.001f)
        assertEquals(0f, dockBodyReleaseVelocity(Float.NaN, limit), 0.001f)
        assertEquals(60f, dockBodyReleaseVelocity(100f, limit), 0.001f)
        assertEquals(-60f, dockBodyReleaseVelocity(-100f, limit), 0.001f)
    }

    @Test fun interruptingASpringDoesNotTeleportToTheFinger() {
        // A tap on the fourth item becomes a drag before the lens has even reached item two.
        assertEquals(0.25f, dockFollowPosition(0.25f, 2.8f, 2.8f, 4), 0.001f)
        val forward = dockFollowPosition(0.25f, 2.8f, 3f, 4)
        assertTrue(forward in 0.45f..0.53f)
        // No pending tween can take another step in the old direction.
        assertTrue(dockFollowPosition(forward, 3f, 2.5f, 4) < forward)
        assertEquals(1.1f, dockFollowPosition(2.8f, 2.8f, 1.1f, 4), 0.001f)
    }

    @Test fun wholeDockStretchAndOffsetStayInsideOneInsetBudget() {
        val limit = DockBodyMaxTravel.value
        for (width in listOf(220f, 328f, 480f)) {
            val rest = dockBodyShape(width, limit, 0f, 0f, 0f)
            val pressed = dockBodyShape(width, limit, 0f, 1f, 0f)
            val fast = dockBodyShape(width, limit, 0f, 1f, dockPull(9f))
            assertTrue(pressed.width > rest.width && pressed.height < rest.height)
            assertTrue(fast.width > pressed.width && fast.height < pressed.height)
            assertTrue(fast.width <= 1.045f && fast.height >= 0.865f)
            for (dx in listOf(-1_000f, -38f, 38f, 1_000f)) {
                val shift = dockBodyFollow(0f, dx, limit)
                val shape = dockBodyShape(width, limit, shift, 1f, dockPull(dx))
                assertTrue(kotlin.math.abs(shift) + width * (shape.width - 1f) / 2f <= limit + 0.001f)
                assertTrue(dockBodyFollow(shift, -dx.signForTest(), limit) * dx < shift * dx)
            }
        }
    }

    @Test fun pointerMappingInvertsTheTranslationAndScaleOfTheWholeDock() {
        val bodyWidth = 320f
        val offset = -10f
        val scale = 1.04f
        val localX = 230f
        val renderedX = (localX - bodyWidth / 2f) * scale + bodyWidth / 2f + offset
        assertEquals(localX, dockPointerInBody(renderedX, bodyWidth, offset, scale), 0.001f)
    }

    private fun Float.signForTest() = if (this < 0f) -1f else 1f
}
