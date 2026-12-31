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
