package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.SimulatedPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/** Each collector owns its motion state. No shared random walk, no wall clock. */
@Singleton
class RouteSimulator @Inject constructor(private val kinematicsEngine: KinematicsEngine) {
    companion object {
        const val UPDATE_INTERVAL_MS = 1000L
        const val LOOP_MAX_GAP_M = 300.0
        private const val MAX_ACTIVE_STEP_MS = 2 * UPDATE_INTERVAL_MS
    }

    /**
     * Emit the exact initial position before advancing. The service supplies an elapsed-realtime
     * clock and a live speed target, so dragging the slider does not start a new route.
     * A long scheduler freeze is treated as suspension, not distance to replay in a burst.
     */
    fun simulateRoute(
        route: Route,
        speedKmh: Float,
        startDistanceMeters: Double = 0.0,
        mode: RouteMode = route.mode,
        targetSpeedKmh: () -> Float = { speedKmh },
        clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
        workout: Workout = Workout(), startElapsedMs: Long = 0L, plan: MotionPlan = MotionPlan()
    ): Flow<SimulatedPoint> = flow {
        val actualMode = effectiveRouteMode(route, workout.mode(mode))
        val motion = RouteMotion.create(route, speedKmh, startDistanceMeters, actualMode, kinematicsEngine)
            ?: return@flow
        var sample = motion.sample()
        val finish = workout.finishMetres(motion.legMetres, actualMode)
        var activeMs = startElapsedMs
        if (activeMs >= workout.durationMs || sample.distanceTraveled >= finish) sample = sample.copy(isCompleted = true)
        var previous = clockMs()
        while (true) {
            emit(sample)
            if (sample.isCompleted) return@flow
            val processing = (clockMs() - previous).coerceIn(0L, UPDATE_INTERVAL_MS - 1L)
            delay(UPDATE_INTERVAL_MS - processing)
            val now = clockMs()
            // delay() waits at least its requested time, including in virtual-time tests.
            val elapsed = (now - previous).coerceIn(UPDATE_INTERVAL_MS, MAX_ACTIVE_STEP_MS)
            previous = now
            var remaining = minOf(elapsed, workout.durationMs - activeMs)
            var delta = 0f
            var moving = 0f
            while (remaining > 0 && !sample.isCompleted) {
                val chunk = minOf(remaining, workout.nextBoundary(activeMs) - activeMs)
                val target = plan.target(workout.target(activeMs, targetSpeedKmh()), activeMs)
                if (!RouteMotion.validSpeed(target) || chunk <= 0) return@flow
                sample = motion.advance(chunk / 1000.0, target, finish)
                delta += sample.deltaSeconds
                moving += sample.motionSeconds
                activeMs += chunk
                remaining -= chunk
            }
            sample = sample.copy(deltaSeconds = delta, motionSeconds = moving,
                isCompleted = sample.isCompleted || activeMs >= workout.durationMs)
        }
    }
}

internal fun effectiveRouteMode(route: Route, requested: RouteMode): RouteMode =
    if (requested == RouteMode.LOOP && route.closingGapMeters > RouteSimulator.LOOP_MAX_GAP_M)
        RouteMode.PING_PONG else requested
