package com.mockrun.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import kotlin.math.abs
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

    @Test fun releaseInheritsBothAxesWithoutKickingThroughTheTravelLimit() {
        val travel = DockTravel.from(Density(1f))
        assertEquals(4f, travel.x, 0.001f)
        assertEquals(7f, travel.up, 0.001f)
        assertEquals(3.5f, travel.down, 0.001f)
        val v = travel.releaseVelocity(Offset(10_000f, -10_000f), Offset(3f, -5f))
        assertEquals(10f, v.x, 0.001f)
        assertEquals(-20f, v.y, 0.001f)
        assertEquals(-40f, dockBodyReleaseVelocity(-1000f, 3f, travel.x), 0.001f)
        assertEquals(0f, dockBodyReleaseVelocity(Float.NaN, 0f, travel.x), 0.001f)
        assertEquals(0f, dockBodyReleaseVelocity(500f, travel.x, travel.x), 0.001f)
    }

    @Test fun returningToTheAnchorDoesNotAccumulateRubberBandDrift() {
        val limits = DockTravel.from(Density(1f))
        val body = DockBodyMotion(limits, true)
        body.grab()
        body.move(Offset(72f, -125f))
        val partial = body.offset
        body.move(Offset(250f, -400f))
        assertTrue(body.offset.x > partial.x && body.offset.y < partial.y)
        body.move(Offset(72f, -125f))
        assertEquals(partial, body.offset)
        body.move(Offset.Zero)
        assertEquals(Offset.Zero, body.offset)
    }

    @Test fun regrabInTheReleaseFrameStartsExactlyWhereTheBarWasDrawn() {
        val body = DockBodyMotion(DockTravel.from(Density(2.625f)), true)
        body.grab()
        body.move(Offset(-672f, -320f))
        val atRelease = body.offset
        body.release(Offset(-1_500f, -1_300f))
        assertEquals(atRelease, body.offset)
        body.grab()
        assertEquals(atRelease.x, body.offset.x, 0.001f)
        assertEquals(atRelease.y, body.offset.y, 0.001f)
        body.move(Offset(70f, 65f))
        assertTrue(body.offset.x > atRelease.x && body.offset.y > atRelease.y)
    }

    @Test fun disabledAnimationsRetainPointerOwnershipButDoNotMove() {
        val body = DockBodyMotion(DockTravel.from(Density(1f)), false)
        body.grab()
        assertTrue(body.pressed)
        body.move(Offset(100f, -500f))
        assertEquals(Offset.Zero, body.offset)
        body.release(Offset(1000f, -1000f))
        assertTrue(!body.pressed)
        assertEquals(Offset.Zero, body.offset)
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

    @Test fun twoDimensionalStretchAndOffsetStayWithinTheInsetBudgetAtEveryDensity() {
        for (density in listOf(1f, 2f, 2.625f, 4f)) {
            val limits = DockTravel.from(Density(density))
            val leftUp = limits.target(Offset.Zero, Offset(-72f, -125f) * density)
            assertTrue(leftUp.x / density in -3.0f..-2.7f)
            assertTrue(leftUp.y / density in -5.6f..-5.1f)
            for (width in listOf(220f, 328f, 480f).map { it * density }) {
                val pressed = dockBodyShape(width, limits, Offset.Zero, 1f)
                val lifted = dockBodyShape(width, limits, leftUp, 1f)
                assertTrue(pressed.width > 1f && pressed.height < 1f)
                assertTrue(lifted.width < pressed.width && lifted.height > pressed.height)
                for (x in listOf(-10_000f, -18f, 0f, 18f, 10_000f)) {
                    for (y in listOf(-10_000f, -60f, 0f, 60f, 10_000f)) {
                        val d = limits.target(Offset.Zero, Offset(x, y) * density)
                        val shape = dockBodyShape(width, limits, d, 1f)
                        assertTrue(abs(d.x) <= limits.x && d.y in -limits.up..limits.down)
                        assertTrue(abs(d.x) + width * (shape.width - 1f) / 2f <= limits.edge + 0.001f)
                        assertTrue(shape.height in 0.94f..1.04f)
                        assertTrue(shape.width in 0.99f..1.011f)
                    }
                }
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

}
