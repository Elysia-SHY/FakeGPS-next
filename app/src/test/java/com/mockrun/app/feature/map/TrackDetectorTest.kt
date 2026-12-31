package com.mockrun.app.feature.map

import com.mockrun.app.domain.model.*
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class TrackDetectorTest {
    private val origin = WayPoint(31.0, 121.0)
    private fun scene(angle: Double = 0.0, dx: Double = 0.0, dy: Double = 0.0,
                      h: Double = 42.0, r: Double = 37.0, blue: Boolean = false,
                      filled: Boolean = false, rectangle: Boolean = false, gap: Boolean = false): IntArray {
        val size = TrackDetector.SIZE
        return IntArray(size * size) { i ->
            val x = i % size - size/2 - dx
            val y = i / size - size/2 - dy
            val u = abs(x * cos(angle) + y * sin(angle))
            val v = abs(y * cos(angle) - x * sin(angle))
            val d = if (rectangle) max(u - h, v) else hypot(max(0.0, u - h), v)
            when {
                gap && x in 10.0..15.0 && y > 0 -> 0x393933
                d <= r + 4 && (filled || d >= r - 4) -> if (blue) 0x365493 else 0x994844
                d < r -> 0x46764e
                else -> 0xaaaaaa
            }
        }
    }

    @Test fun rotationsAndOffsets() {
        for (a in listOf(0.0, 0.37, 1.57, 2.28)) {
            val o = requireNotNull(TrackDetector.detect(scene(a, 15.0, -8.0, blue = a > 1)))
            assertEquals(15.0, o.x, 1.5)
            assertEquals(-8.0, o.y, 1.5)
            assertEquals(400.5, o.length, 13.0)
        }
    }

    @Test fun smallerAndOccluded() {
        val o = requireNotNull(TrackDetector.detect(scene(0.26, h = 27.0, r = 23.0, gap = true)))
        assertEquals(252.5, o.length, 15.0)
    }

    @Test fun rejectsUnrelatedRegions() {
        assertNull(TrackDetector.detect(scene(dx = 94.0)))
        assertNull(TrackDetector.detect(scene(filled = true)))
        assertNull(TrackDetector.detect(scene(rectangle = true)))
        assertNull(TrackDetector.detect(IntArray(TrackDetector.SIZE * TrackDetector.SIZE)))
    }

    @Test fun picksTappedTrackAmongTwoAndIgnoresScatteredNoise() {
        val home = scene(h = 30.0, r = 26.0)
        val other = scene(dy = 95.0, blue = true)
        val rng = kotlin.random.Random(100)
        for (i in home.indices) {
            if (other[i] == 0x365493) home[i] = other[i]
            if (rng.nextDouble() < 0.035) home[i] = if (rng.nextBoolean()) 0x884944 else 0x666666
        }
        val found = requireNotNull(TrackDetector.detect(home))
        assertEquals(0.0, found.y, 2.0)
        assertEquals(283.36, found.length, 12.0)
    }

    @Test fun tapProducesAdjustablePreviewAndCancelDiscardsIt() = kotlinx.coroutines.test.runTest {
        val picker = TrackPicker(this)
        picker.reset()
        picker.tap(origin) { scene() }
        picker.tap(origin) { error("Repeated tap during analysis") }
        testScheduler.advanceUntilIdle()
        coroutineContext[kotlinx.coroutines.Job]!!.children.toList().forEach { it.join() }
        val before = requireNotNull(picker.preview)
        picker.offset = 2f
        val adjusted = requireNotNull(picker.preview)
        assertEquals(4 * PI, adjusted.totalDistanceMeters - before.totalDistanceMeters, 0.2)
        picker.clockwise = true
        assertEquals(adjusted.waypoints.reversed(), picker.preview?.waypoints)
        picker.close()
        assertFalse(picker.active)
        assertNull(picker.preview)
        picker.reset()
        picker.tap(origin) { scene() }
        picker.close()
        testScheduler.advanceUntilIdle()
        assertNull(picker.preview)
    }

    @Test fun assistedAndReverse() {
        val b = WayPoint(31.0, 121.00088)
        val c = WayPoint(31.000665, 121.0003)
        val oval = requireNotNull(Oval.assist(origin, b, c))
        val route = oval.route(origin, false)
        assertEquals(RouteMode.LOOP, route.mode)
        assertTrue(denseLoop(route.waypoints.map { it.copy() }))
        assertTrue(denseLoop(route.waypoints.reversed()))
        assertFalse(denseLoop(route.waypoints.dropLast(1)))
        assertFalse(denseLoop(listOf(origin, b, c, origin)))
        assertEquals(0.0, route.closingGapMeters, 0.0)
        assertEquals(400.0, route.totalDistanceMeters, 3.0)
        assertEquals(route.waypoints.reversed(), oval.route(origin, true).waypoints)
        assertNull(Oval.assist(origin, origin, c))
        assertNull(Oval.assist(origin, b, origin))
    }
}
