package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RouteMotionTest {
    private fun wp(east: Double, north: Double = 0.0, altitude: Double = 0.0) =
        WayPoint(Math.toDegrees(north / 6371000.0), Math.toDegrees(east / 6371000.0), altitude)
    private fun route(vararg points: WayPoint, mode: RouteMode = RouteMode.ONE_WAY) =
        Route(name = "motion", waypoints = points.toList(), mode = mode)
    private fun motion(route: Route, start: Double = 0.0, speed: Float = 18f) =
        requireNotNull(RouteMotion.create(route, speed, start, route.mode, KinematicsEngine()))
    private fun solver() = RouteSimulator(KinematicsEngine())

    @Test
    fun `leg estimates share playback acceleration braking and high speed targets`() {
        val r = route(wp(0.0), wp(5000.0))
        for (target in listOf(80f, 100f, 120f)) {
            val eta = requireNotNull(RouteMotion.estimate(r, target))
            val solver = motion(r, speed = target)
            var p = solver.advance(45.0, target)
            assertEquals(target, p.speed * 3.6f, 0.0001f)
            var elapsed = p.deltaSeconds.toDouble()
            while (!p.isCompleted && elapsed < 300) {
                p = solver.advance(1.0, target)
                elapsed += p.deltaSeconds
            }
            assertTrue(p.isCompleted)
            assertEquals(eta.seconds, elapsed, 0.001)
            assertEquals(r.totalDistanceMeters, eta.metres, 1e-6)
            assertTrue(eta.seconds > eta.metres * 3.6 / target)
        }
        assertNull(RouteMotion.estimate(r, 120.01f))
        assertNull(RouteMotion.estimate(r, 0.99f))
        assertNull(RouteMotion.estimate(r, Float.NaN))
    }

    @Test
    fun `first leg estimates include curvature and effective loop without waiting forever`() {
        val turn = route(wp(0.0), wp(70.0), wp(70.0, 70.0))
        val straight = route(wp(0.0), wp(140.0))
        val leg = requireNotNull(RouteMotion.estimate(turn, 120f))
        assertTrue(leg.seconds > requireNotNull(RouteMotion.estimate(straight, 120f)).seconds)
        assertTrue(motion(turn).advance(leg.seconds + .001, 120f).isCompleted)
        val tiny = route(wp(0.0), wp(1.1), mode = RouteMode.LOOP)
        val tinyLeg = requireNotNull(RouteMotion.estimate(tiny, 120f))
        assertEquals(2.2, tinyLeg.metres, 1e-5)
        assertTrue(tinyLeg.seconds >= 2.0)
        assertEquals(0, motion(tiny).advance(tinyLeg.seconds - .002, 120f).lapIndex)
        assertEquals(1, motion(tiny).advance(tinyLeg.seconds + .002, 120f).lapIndex)
        val openLoop = route(wp(0.0), wp(500.0), mode = RouteMode.LOOP)
        val outbound = requireNotNull(RouteMotion.estimate(openLoop, 100f))
        assertEquals(RouteMode.PING_PONG, outbound.mode)
        assertEquals(500.0, outbound.metres, 1e-6)
        assertEquals(0, motion(openLoop).advance(outbound.seconds - .001, 100f).lapIndex)
        assertEquals(1, motion(openLoop).advance(outbound.seconds + .001, 100f).lapIndex)
    }

    @Test
    fun `start and live speed changes integrate acceleration and preserve distance`() {
        val m = motion(route(wp(0.0), wp(300.0)))
        assertEquals(0f, m.sample().speed)
        val first = m.advance(1.0, 18f)
        assertEquals(1.3f, first.speed, 1e-6f)
        assertEquals(0.65, first.distanceTraveled, 1e-9)
        val cruise = m.advance(9.0, 18f)
        assertEquals(5f, cruise.speed)
        assertEquals(50.0 - 25.0 / 2.6, cruise.distanceTraveled, 1e-8)
        val brake = m.advance(1.0, 3.6f)
        assertEquals(3.2f, brake.speed, 1e-6f)
        assertEquals(4.1, brake.distanceTraveled - cruise.distanceTraveled, 1e-8)
        val slower = m.advance(5.0, 1f)
        assertEquals(1f / 3.6f, slower.speed, 1e-6f)
        val restart = motion(route(wp(0.0), wp(300.0)), slower.distanceTraveled).sample()
        assertEquals(0f, restart.speed)
        assertEquals(0f, restart.deltaSeconds)
        assertEquals(slower.longitude, restart.longitude, 0.0)
    }

    @Test
    fun `endpoint is exact and braking is bounded even below one tick`() {
        for (metres in listOf(0.001, 0.5, 1.0, 12.345, 105.7)) {
            val route = route(wp(0.0), wp(metres, altitude = -13.4))
            val m = motion(route)
            var p = m.sample()
            repeat(100) {
                if (!p.isCompleted) {
                    val next = m.advance(0.5, 80f)
                    assertTrue(next.speed <= p.speed + 1.3001f * next.deltaSeconds + 1e-5f)
                    assertTrue(p.speed <= next.speed + 1.8001f * next.deltaSeconds + 1e-5f)
                    assertTrue(next.distanceTraveled in p.distanceTraveled..route.totalDistanceMeters)
                    p = next
                }
            }
            assertTrue(p.isCompleted)
            assertEquals(0f, p.speed)
            assertEquals(route.totalDistanceMeters, p.distanceTraveled, 0.0)
            assertEquals(-13.4, p.altitude, 0.0)
            assertEquals(90f, p.bearing, 1e-4f)
            assertEquals(route.waypoints.last().longitude, p.longitude, 0.0)
            assertEquals(p.copy(deltaSeconds = 0f, motionSeconds = 0f), motion(route, metres + 5.0).sample())
        }
    }

    @Test
    fun `corner envelope crosses dense approach and bearing blends over the turn`() {
        val r = Route(name = "turn", waypoints = (0..100).map { wp(it.toDouble()) } + wp(100.0, 120.0))
        val m = motion(r)
        val pts = List(1600) { m.advance(0.01, 72f) }
        val approach = pts.first { it.distanceTraveled > 93 }
        val bend = pts.minBy { abs(it.distanceTraveled - 100.0) }
        assertTrue(approach.speed > bend.speed + 2.0)
        assertTrue(bend.speed < 1.3)
        assertTrue(bend.bearing in 40f..50f)
        assertTrue(pts.zipWithNext().all { (a, b) -> abs(b.bearing - a.bearing) < 5.0f })
    }

    @Test
    fun `dateline crossing follows great circle and interpolates altitude`() {
        val r = route(WayPoint(60.0, 179.0, -10.0), WayPoint(60.0, -179.0, 40.0))
        val p = motion(r, r.totalDistanceMeters / 2).sample()
        assertEquals(180.0, abs(p.longitude), 1e-6)
        assertTrue(p.latitude > 60.0)
        assertEquals(15.0, p.altitude, 1e-8)
        assertEquals(90f, p.bearing, 1e-4f)
        assertEquals(r.totalDistanceMeters / 2.0, Route.haversineDistance(r.waypoints.first(), WayPoint(p.latitude, p.longitude)), 1e-5)
    }

    @Test
    fun `near north turn uses shorter arc and never reports 360`() {
        val r = route(wp(0.0), wp(-2.0, 100.0), wp(0.0, 200.0))
        val s = Route.haversineDistance(r.waypoints[0], r.waypoints[1])
        for (i in -20..20) {
            val h = motion(r, s + i * 0.2).sample().bearing
            assertTrue(h >= 0f && h < 360f && min(h, 360f - h) < 2f)
        }
    }

    @Test
    fun `endpoints dwell with zero speed and no progress creep`() {
        val r = route(wp(0.0), wp(3.75), mode = RouteMode.PING_PONG)
        val m = motion(r)
        val samples = List(500) { m.advance(0.025, 22f) }
        for (lap in 1..2) {
            val stopped = samples.filter { it.lapIndex == lap && it.speed == 0f }
            assertEquals(80, stopped.size)
            for (p in stopped) {
                assertEquals(lap * r.totalDistanceMeters, p.distanceTraveled, 0.0)
                assertEquals(r.waypoints[lap % 2].longitude, p.longitude, 0.0)
            }
        }
    }

    @Test
    fun `clock includes scheduler delays but rebases a sleep without catch up burst`() = runTest {
        val r = route(wp(0.0), wp(600.0))
        var count = 0
        val samples = solver().simulateRoute(
            r, 36f, clockMs = { testScheduler.currentTime + if (testScheduler.currentTime >= 3000L) 120_000L else 0L }
        ).onEach {
            count++
            if (count == 2) delay(1234)
        }.take(5).toList()
        assertEquals(listOf(0f, 1f, 1.235f, 2f, 1f), samples.map { it.deltaSeconds })
        assertEquals(0.65 * 5.235 * 5.235, samples.last().distanceTraveled, 1e-7)
        assertEquals(4235L, testScheduler.currentTime)
    }

    @Test
    fun `live target does not reset acceleration or schedule`() = runTest {
        var target = 36f
        val samples = solver().simulateRoute(
            route(wp(0.0), wp(600.0)), target, targetSpeedKmh = { target },
            clockMs = { testScheduler.currentTime }
        ).onEach {
            if (it.speed >= 10f) target = 9f
            delay(73)
        }.take(10).toList()
        assertEquals(10f, samples[8].speed)
        assertEquals(8.2f, samples[9].speed, 1e-5f)
        assertEquals(9073L, testScheduler.currentTime)
    }
    @Test(timeout = 20000L)
    fun `subdivision invariance over many turns laps and speed changes`() {
        val rng = Random(20261217)
        for (mode in RouteMode.entries) {
            val points = List(50) { wp(rng.nextDouble(0.0, 30.0), rng.nextDouble(0.0, 20.0)) }
            val r = Route(name = "stress", waypoints = points, mode = mode)
            val a = motion(r)
            val b = motion(r)
            repeat(1200) {
                val speed = rng.nextInt(1, 121).toFloat()
                val dt = rng.nextDouble(0.04, 2.0)
                val p = a.advance(dt, speed)
                repeat(10) { b.advance(dt / 10.0, speed) }
                val q = b.sample()
                assertEquals(mode.name, p.distanceTraveled, q.distanceTraveled, 0.001)
                assertEquals(p.speed, q.speed, 0.001f)
                assertTrue(p.speed.isFinite() && p.speed >= 0f)
                assertEquals(p.lapIndex, q.lapIndex)
                assertTrue(p.bearing >= 0f && p.bearing < 360f)
            }
        }
    }

    @Test(timeout = 20000L)
    fun `hundred kilometre dense route closes exactly without cumulative error`() {
        val r = Route(name = "long", waypoints = (0..100000).map { wp(it.toDouble()) })
        val m = motion(r)
        var p = m.sample()
        for (i in 1..6000) {
            p = m.advance(1.0, 80f)
            if (p.isCompleted) break
        }
        assertTrue(p.isCompleted)
        assertEquals(100000.0, p.distanceTraveled, 1e-5)
        assertEquals(r.totalDistanceMeters, p.distanceTraveled, 0.0)
    }

    @Test
    fun `short loop survives changing speed and resuming`() {
        val r = route(wp(0.0), wp(5.0), mode = RouteMode.LOOP)
        val m = motion(r, speed = 2f)
        val p = m.advance(1.5, 80f)
        val q = motion(r, p.distanceTraveled, 80f).sample()
        assertEquals(p.distanceTraveled, q.distanceTraveled, 1e-9)
        assertEquals(p.longitude, q.longitude, 1e-9)
        assertEquals(0f, q.speed)
    }

    @Test
    fun `invalid inputs fail closed and duplicate waypoints do not freeze`() = runTest {
        val r = route(wp(0.0), wp(1.0))
        val calc = solver()
        for (kmh in listOf(0f, Float.NaN, Float.POSITIVE_INFINITY, -5f, Float.MIN_VALUE)) {
            assertTrue(calc.simulateRoute(r, kmh).toList().isEmpty())
        }
        val bad = listOf(
            route(wp(0.0), wp(0.0)), route(wp(1.0), WayPoint(91.0, 70.0)),
            route(wp(1.0), WayPoint(Double.NaN, 0.0)), route(wp(2.0), wp(4.0, altitude = Double.NaN))
        )
        for (x in bad) assertTrue(calc.simulateRoute(x, 9f).toList().isEmpty())
        assertTrue(calc.simulateRoute(r, 9f, Double.NaN).toList().isEmpty())
        val duplicate = route(wp(0.0), wp(0.0), wp(2.3), wp(2.3))
        assertTrue(calc.simulateRoute(duplicate, 9f).toList().last().isCompleted)
    }

    @Test
    fun `exact lap checkpoints never land on the previous leg after division rounding`() {
        val r = route(WayPoint(0.0, 0.0), WayPoint(0.0, 0.001), mode = RouteMode.PING_PONG)
        for (lap in 1..500) {
            val distance = lap * r.totalDistanceMeters
            val sample = motion(r, distance).sample()
            assertEquals(lap, sample.lapIndex)
            assertEquals(0f, sample.progressPercent)
            assertEquals(if (lap % 2 == 1) 270f else 90f, sample.bearing, 1e-5f)
            assertEquals(distance, sample.distanceTraveled, 0.0)
        }
        val justBefore = motion(r, 7 * r.totalDistanceMeters - 0.001).sample()
        assertEquals(6, justBefore.lapIndex)
        assertTrue(justBefore.progressPercent > 0.999f)
    }

    @Test
    fun `split out fractional waits without losing active elapsed time at turnarounds`() {
        val r = route(wp(0.0), wp(3.75), mode = RouteMode.PING_PONG)
        val m = motion(r)
        // Arrival lies within a one-second sample, not on its endpoint.
        val toEnd = sqrt(2.0 * r.totalDistanceMeters * (1.0 / 1.3 + 1.0 / 1.8))
        val samples = List(6) { m.advance(1.0, 18f) }
        assertTrue(samples.all { it.deltaSeconds == 1f && it.motionSeconds in 0f..it.deltaSeconds })
        assertEquals(4.0, samples.sumOf { it.motionSeconds.toDouble() }, 1e-6)
        val arrival = samples[3]
        assertEquals(0f, arrival.speed)
        assertEquals(toEnd - 3.0, arrival.motionSeconds.toDouble(), 1e-6)
        assertEquals(0f, samples[4].motionSeconds)
        assertEquals(4.0 - toEnd, samples[5].motionSeconds.toDouble(), 1e-6)
        assertTrue(samples[5].speed > 0f)
        assertEquals(0f, motion(r, arrival.distanceTraveled).sample().motionSeconds)
    }
}
