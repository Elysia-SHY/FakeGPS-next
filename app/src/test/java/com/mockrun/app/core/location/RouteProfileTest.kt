package com.mockrun.app.core.location

import com.mockrun.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class RouteProfileTest {
    private fun point(x: Double, y: Double = 0.0, z: Double = 0.0) =
        WayPoint(Math.toDegrees(y / 6371000.0), Math.toDegrees(x / 6371000.0), z)

    private fun motion(vararg pts: WayPoint, mode: RouteMode = RouteMode.ONE_WAY, start: Double = 0.0) =
        requireNotNull(RouteMotion.create(Route(name = "profile", waypoints = pts.toList(), mode = mode),
            36f, start, mode, KinematicsEngine()))

    @Test fun rightAngle() {
        val m = motion(point(0.0), point(100.0), point(100.0, 100.0))
        val samples = List(4000) { m.advance(0.01, 36f) }
        val speeds = listOf(96, 98, 100, 102, 104).map { d -> samples.minBy { abs(it.distanceTraveled - d) }.speed }
        assertTrue(speeds[0] > speeds[1] && speeds[4] > speeds[3])
        for (i in 1..3) assertEquals(2.733f, speeds[i], 0.02f)
        assertEquals(200.0, samples.last().distanceTraveled, 1e-6)
        assertTrue(samples.last().isCompleted)
    }

    @Test fun walkingSettlesGraduallyWithoutChangingCruise() {
        val m = motion(point(0.0), point(100.0))
        val a = m.advance(1.0, 4.5f)
        val b = m.advance(0.5, 4.5f)
        assertTrue(a.speed in 0.85f..0.91f)
        assertTrue((b.speed - a.speed) * 2 < a.speed)
        assertEquals(1.25f, m.advance(2.0, 4.5f).speed, 1e-5f)
    }

    @Test fun sameHillHasDifferentPaceOnReturn() {
        val a = point(0.0)
        val b = point(200.0, z = 20.0)
        val up = motion(a, b, mode = RouteMode.PING_PONG)
        val down = motion(a, b, mode = RouteMode.PING_PONG, start = 200.001)
        assertEquals(2.05f, up.advance(10.0, 9f).speed, 1e-5f)
        assertEquals(2.40f, down.advance(10.0, 9f).speed, 1e-5f)
        assertEquals(2.5f, motion(a, point(200.0)).advance(10.0, 9f).speed, 1e-5f)
    }

    @Test fun crestIsSmoothAndNoOvershoot() {
        val route = Route(name = "hill", waypoints = listOf(point(0.0), point(100.0, z = 10.0), point(150.0)))
        val path = requireNotNull(RoutePath.create(route, false, KinematicsEngine()))
        fun height(x: Double) = path.point(x, path.segment(x)).altitude
        assertEquals(10.0, height(100.0), 1e-8)
        assertTrue(height(99.9) > 9.999 && height(100.1) > 9.999)
        assertTrue((0..1500).all { height(it / 10.0) in 0.0..10.0 })
        val estimate = requireNotNull(RouteMotion.estimate(route, 9f))
        val m = requireNotNull(RouteMotion.create(route, 9f, 0.0, route.mode, KinematicsEngine()))
        assertFalse(m.advance(estimate.seconds - 0.01, 9f).isCompleted)
        assertTrue(m.advance(0.02, 9f).isCompleted)
    }
}
