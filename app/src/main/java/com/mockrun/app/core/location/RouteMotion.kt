package com.mockrun.app.core.location

import com.mockrun.app.core.data.SimParamStore
import com.mockrun.app.core.location.RoutePath.Companion.BRAKE
import com.mockrun.app.core.location.RoutePath.Companion.MAX_SPEED_MS
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.SimulatedPoint
import kotlin.math.*

/**
 * Pure, deterministic route integrator. x is metres along the original polyline, speed is
 * nonnegative m/s. Split time exactly at speed changes, waypoints, dwell and lap boundaries.
 */
internal class RouteMotion private constructor(
    private val path: RoutePath,
    private val mode: RouteMode,
    start: Double
) {
    private var lap = if (mode == RouteMode.ONE_WAY) 0 else {
        // A saved lap * length can divide back to 48.99999999999999, not 49.
        // Compare in the original metre domain so exact checkpoints keep their direction.
        val lower = floor(start / path.length).toInt()
        when {
            (lower + 1) * path.length <= start -> lower + 1
            lower * path.length > start -> lower - 1
            else -> lower
        }
    }
    private var reverse = mode == RouteMode.PING_PONG && lap % 2 != 0
    private var x = (start - lap * path.length).coerceIn(0.0, path.length)
        .let { if (reverse) path.length - it else it }
    private var next = path.segment(x) + if (reverse) 0 else 1
    private var speed = 0.0
    private var dwell = 0.0
    private var done = mode == RouteMode.ONE_WAY && start >= path.length

    fun sample(deltaSeconds: Double = 0.0, motionSeconds: Double = deltaSeconds): SimulatedPoint {
        val segment = path.segment(x)
        val point = path.point(x, segment)
        val leg = if (reverse) path.length - x else x
        val heading = path.heading(x, segment, point) + (if (reverse) 180.0 else 0.0)
        // A turn in place while waiting at either endpoint. Continue on the reverse leg.
        val phase = dwell / DWELL_SECONDS
        val bearing = ((heading - 180.0 * phase * phase * (3.0 - 2.0 * phase) + 720.0) % 360.0).toFloat()
        return SimulatedPoint(
            latitude = point.latitude, longitude = point.longitude, altitude = point.altitude,
            bearing = if (bearing >= 360f) 0f else bearing,
            speed = speed.toFloat(), progressPercent = (leg / path.length).toFloat(),
            distanceTraveled = lap * path.length + leg, isCompleted = done,
            lapIndex = lap, deltaSeconds = deltaSeconds.toFloat(), motionSeconds = motionSeconds.toFloat()
        )
    }

    val legMetres get() = path.length

    fun advance(seconds: Double, targetKmh: Float, stopAt: Double = Double.POSITIVE_INFINITY): SimulatedPoint {
        require(seconds.isFinite() && seconds >= 0.0)
        return integrate(seconds, targetKmh, stopAt)
    }

    // A null budget means a single leg from rest. Stop before a turn-around wait
    // or second loop: neither repeat mode has a finite total duration.
    private fun integrate(seconds: Double?, targetKmh: Float, stopAt: Double = Double.POSITIVE_INFINITY): SimulatedPoint {
        require(validSpeed(targetKmh))
        val requested = min(targetKmh / 3.6, if (path.closed) min(MAX_SPEED_MS, path.length / 2.0) else MAX_SPEED_MS)
        // Walkers build pace over several steps and ease off near cruising speed.
        // Fade the effect out continuously by 18 km/h. Split at an exact speed,
        // independent of how often the caller requests a location.
        val pedestrian = ((5.0 - requested) / 3.0).coerceIn(0.0, 1.0)
        val launchAccel = ACCEL - 0.4 * pedestrian
        val settleAccel = launchAccel * (1.0 - 0.5 * pedestrian)
        var remaining = seconds ?: Double.POSITIVE_INFINITY
        var moving = 0.0
        while (remaining > 0.0 && !done && (seconds != null || lap == 0)) {
            if (dwell > 0.0) {
                val dt = min(dwell, remaining)
                dwell -= dt
                remaining -= dt
                continue
            }
            val toKnot = abs(path.metres[next] - x)
            if (toKnot <= DISTANCE_EPS) {
                arrive()
                continue
            }
            val previous = if (reverse) next + 1 else next - 1
            val segment = min(previous, next)
            val fromKnot = abs(path.metres[previous] - x)
            val entry = path.core(next)
            val departure = path.core(previous)
            var cruise = path.terrainSpeed(segment, reverse, requested)
            var distance = toKnot
            var exit = path.limit(next, reverse)
            // Split exactly at the core boundaries even when a single tick crosses
            // several bends. Never accelerate out of a turn before heading settles.
            if (toKnot > entry + DISTANCE_EPS) {
                distance -= entry
                if (departure - fromKnot > DISTANCE_EPS) {
                    cruise = min(cruise, path.turnSpeed(previous))
                    val untilClear = departure - fromKnot
                    exit = sqrt(exit * exit + 2.0 * BRAKE * max(0.0, distance - untilClear))
                    distance = untilClear
                }
            } else {
                cruise = min(cruise, exit)
            }
            val brakeAt = max(0.0, (speed * speed - exit * exit) / (2.0 * BRAKE))
            // Choose a constant-acceleration phase. If accelerating, intersect the rising
            // v² curve with the downstream braking envelope; do not wait until the next tick.
            val acceleration: Double
            val phaseDistance: Double
            when {
                brakeAt >= distance - DISTANCE_EPS -> {
                    acceleration = -BRAKE
                    phaseDistance = distance
                }
                speed > cruise + SPEED_EPS -> {
                    acceleration = -BRAKE
                    phaseDistance = min(distance, (speed * speed - cruise * cruise) / (2.0 * BRAKE))
                }
                speed < cruise - SPEED_EPS -> {
                    val threshold = 0.7 * cruise
                    val launching = pedestrian > 0.0 && speed < threshold - SPEED_EPS
                    acceleration = if (launching) launchAccel else settleAccel
                    val goal = if (launching) threshold else cruise
                    val toGoal = (goal * goal - speed * speed) / (2.0 * acceleration)
                    val toBrake = (exit * exit - speed * speed + 2.0 * BRAKE * distance) / (2.0 * (acceleration + BRAKE))
                    phaseDistance = minOf(distance, toGoal, toBrake)
                }
                else -> {
                    acceleration = 0.0
                    phaseDistance = distance - brakeAt
                }
            }
            val left = stopAt - (lap * path.length + if (reverse) path.length - x else x)
            if (left <= DISTANCE_EPS) { done = true; break }
            val budget = min(phaseDistance, left)
            val finalSpeed = sqrt(max(0.0, speed * speed + 2.0 * acceleration * budget))
            val phaseTime = 2.0 * budget / (speed + finalSpeed)
            val finishedPhase = phaseTime <= remaining
            val dt = if (finishedPhase) phaseTime else remaining
            val nextSpeed = if (finishedPhase) finalSpeed else speed + acceleration * dt
            val moved = if (finishedPhase) budget else (speed + nextSpeed) * 0.5 * dt
            speed = max(0.0, nextSpeed)
            moving += dt
            remaining -= dt
            if (toKnot - moved <= DISTANCE_EPS) {
                arrive()
            } else {
                x += if (reverse) -moved else moved
            }
            if (left - moved <= DISTANCE_EPS) done = true
        }
        val elapsed = if (seconds == null) moving else seconds - remaining
        return sample(elapsed, moving.coerceIn(0.0, elapsed))
    }

    private fun arrive() {
        x = path.metres[next]
        if (next == path.end || next == 0) {
            when (mode) {
                RouteMode.ONE_WAY -> {
                    speed = 0.0
                    done = true
                    return
                }
                RouteMode.LOOP -> {
                    lap++
                    x = 0.0
                    next = 1
                    return
                }
                RouteMode.PING_PONG -> {
                    lap++
                    reverse = !reverse
                    speed = 0.0
                    dwell = DWELL_SECONDS
                }
            }
        }
        next += if (reverse) -1 else 1
    }

    companion object {
        private const val ACCEL = 1.3 // m/s²
        internal const val DWELL_SECONDS = 2.0
        private const val DISTANCE_EPS = 1e-8
        private const val SPEED_EPS = 1e-9

        fun validSpeed(kmh: Float) = kmh in SimParamStore.speedRange

        data class LegEstimate(val mode: RouteMode, val metres: Double, val seconds: Double)

        fun estimate(route: Route, speedKmh: Float): LegEstimate? {
            val motion = create(route, speedKmh, 0.0, route.mode, KinematicsEngine()) ?: return null
            val duration = motion.integrate(null, speedKmh).deltaSeconds
            if (!duration.isFinite() || duration <= 0f) return null
            return LegEstimate(motion.mode, motion.path.length, duration.toDouble())
        }

        fun create(
            route: Route,
            speedKmh: Float,
            start: Double,
            requestedMode: RouteMode,
            limits: KinematicsEngine
        ): RouteMotion? {
            if (route.waypoints.size < 2 || !validSpeed(speedKmh) || !start.isFinite()) return null
            val mode = effectiveRouteMode(route, requestedMode)
            val path = RoutePath.create(route, mode == RouteMode.LOOP, limits) ?: return null
            if (path.closed && path.length < 2.0) return null
            if (mode != RouteMode.ONE_WAY && start / path.length >= Int.MAX_VALUE) return null
            return RouteMotion(path, mode, max(0.0, start))
        }
    }
}
