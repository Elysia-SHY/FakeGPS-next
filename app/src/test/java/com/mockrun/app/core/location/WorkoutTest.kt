package com.mockrun.app.core.location

import com.mockrun.app.domain.model.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class WorkoutTest {
    private val sim = RouteSimulator(KinematicsEngine())
    private val route = Route(name = "line", waypoints = listOf(WayPoint(0.0,0.0), WayPoint(0.0,0.0005)))
    @Test fun distanceEndsAtFractionalTickEvenAcrossTurn() = runTest {
        val last = sim.simulateRoute(route, 18f, workout = Workout(GoalKind.DISTANCE, 82)).toList().last()
        assertEquals(82.0, last.distanceTraveled, 0.000001)
        assertEquals(1, last.lapIndex)
        assertTrue(last.isCompleted)
    }
    @Test fun roundTripAndLoopCountWholeCircuits() = runTest {
        for (mode in listOf(RouteMode.PING_PONG, RouteMode.LOOP)) {
            val last = sim.simulateRoute(route, 12f, mode = mode, workout = Workout(GoalKind.LAPS, 2)).toList().last()
            assertEquals(route.totalDistanceMeters * 4, last.distanceTraveled, 1e-6)
            assertEquals(if (mode == RouteMode.LOOP) 2 else 4, last.lapIndex)
        }
    }
    @Test fun progressAndBounds() {
        assertEquals(0.375f, Workout(GoalKind.LAPS,2).fraction(0,0.0,1,RouteMode.PING_PONG,0.5f))
        assertEquals(0.75f, Workout(GoalKind.LAPS,2).fraction(0,0.0,1,RouteMode.LOOP,0.5f))
        assertTrue(runCatching { Workout(GoalKind.TIME, -1) }.isFailure)
        assertTrue(runCatching { Workout.decode("INTERVAL|0|5@NaN") }.isFailure)
        assertTrue(runCatching { Workout(GoalKind.INTERVAL, stages = List(25) { Stage(5, 5f) }) }.isFailure)
        assertEquals(Workout(), Workout.decode(""))
    }
    @Test fun resumedTimeAndIntervalsRespectBoundaries() = runTest {
        val goal = Workout(GoalKind.INTERVAL, stages = listOf(Stage(2, 4f), Stage(4, 12f)))
        assertEquals(goal, Workout.decode(goal.encode()))
        assertEquals(12f, goal.target(2000, 6f))
        val samples = sim.simulateRoute(route, 8f, workout = goal, startElapsedMs = 1500).toList()
        assertEquals(4.5, samples.sumOf { it.deltaSeconds.toDouble() }, 0.001)
        assertTrue(samples.last().isCompleted)
        assertEquals(1, sim.simulateRoute(route, 4f, workout = Workout(GoalKind.TIME, 2),
            startElapsedMs = 2000).toList().size)
    }
}
