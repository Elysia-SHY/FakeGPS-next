package com.mockrun.app.serviceqa

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.mockrun.app.core.location.*
import com.mockrun.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, manifest = Config.NONE)
class RouteTasksTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val route = Route(name = "test", waypoints = listOf(WayPoint(0.0,0.0), WayPoint(0.0,0.01)))
    private val point = RouteCheckpoint(8f, RouteMode.PING_PONG, CadencePrefs.Snapshot(true, CadenceMode.RUN, 160))

    @Test fun betaOneCheckpointAndTitleAreReadableWithoutSidecar() {
        val id = RouteTasks.create(app, route, point)
        val dir = java.io.File(app.noBackupFilesDir, "routes-v1")
        java.io.File(dir, "$id.title").delete()
        java.io.File(dir, "$id.state").writeText(
            """{"speed":8,"mode":"PING_PONG","enabled":true,"cadence":"RUN","custom":160,"metres":0,"elapsed":0,"steps":0}""")
        assertEquals(TaskSummary(id, "test", point), RouteTasks.list(app).single().getOrThrow())
        assertEquals(point, RouteTasks.read(app, id).checkpoint)
    }

    @Test fun listingDoesNotDecodeGeometryAndAdvancedSettingsSurvive() {
        val advanced = point.copy(plan = MotionPlan(PaceMode.CUSTOM, 7, 15), stepFraction = 0.75)
        val id = RouteTasks.create(app, route, advanced)
        assertEquals(advanced, RouteTasks.read(app, id).checkpoint)
        java.io.File(app.noBackupFilesDir, "routes-v1/$id.route").writeText("invalid")
        assertEquals(advanced, RouteTasks.list(app).single().getOrThrow().checkpoint)
        assertTrue(runCatching { RouteTasks.read(app, id) }.isFailure)
    }

    @Test fun longRoutesRoundTripWithoutFlatteningNamesOrPoints() {
        val longRoute = route.copy(name = "跑道 · 南区", waypoints = List(20000) { WayPoint(30.0, 110.0 + it * 0.00001) })
        val id = RouteTasks.create(app, longRoute, point)
        val row = RouteTasks.list(app).single().getOrThrow()
        assertEquals(longRoute.name, row.name)
        val loaded = RouteTasks.read(app, id).route
        assertEquals(longRoute.waypoints, loaded.waypoints)
        RouteTasks.delete(app, id)
        assertTrue(RouteTasks.list(app).isEmpty())
    }

    @Test fun workoutCheckpointSurvivesSwitching() {
        val workout = Workout(GoalKind.INTERVAL, stages = listOf(Stage(200, 8f),Stage(100, 10f)))
        val advanced = point.copy(workout = workout, elapsed = 220000, metres = 346.0)
        val old = RouteTasks.create(app, route, advanced)
        RouteTasks.create(app, route, point)
        val checkpoint = RouteTasks.read(app, old).checkpoint
        assertEquals(advanced, checkpoint)
        assertEquals(10f, checkpoint.workout.target(checkpoint.elapsed, 4f))
    }

    @Test fun independentProgressAndDeletion() {
        val a = RouteTasks.create(app, route, point)
        val b = RouteTasks.create(app, route, point)
        val moved = point.copy(speed = 9f, metres = 2345.67, elapsed = 12345, steps = 90)
        RouteTasks.save(app, a, moved)
        assertEquals(moved, RouteTasks.read(app, a).checkpoint)
        assertEquals(point, RouteTasks.read(app, b).checkpoint)
        RouteTasks.delete(app, a)
        assertEquals(b, RouteTasks.list(app).single().getOrThrow().id)
    }

    @Test fun temporaryReplacementNeverInheritsProgress() {
        RouteTasks.create(app, route, point.copy(metres = 56.0), true)
        RouteTasks.create(app, route.copy(name = "new"), point, true)
        assertEquals(point, RouteTasks.read(app, RouteTasks.TEMP).checkpoint)
        assertTrue(runCatching { RouteTasks.delete(app, "../other") }.isFailure)
        assertTrue(runCatching { RouteCheckpoint.decode(point.copy(metres = -1.0).encode()) }.isFailure)
    }
}
