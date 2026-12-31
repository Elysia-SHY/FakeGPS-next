package com.mockrun.app.serviceqa

import com.mockrun.app.core.location.*

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.SimulationStatus
import com.mockrun.app.domain.model.WayPoint
import com.mockrun.app.hook.HookStateBridge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowService

/** Only the service and route model run. The location and bridge boundaries are local test doubles. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33], application = Application::class, manifest = Config.NONE,
    instrumentedPackages = ["com.mockrun.app.core.location", "com.mockrun.app.hook"],
    shadows = [RouteSpeedServiceTest.Startup::class, RouteSpeedServiceTest.Output::class,
        RouteSpeedServiceTest.Bridge::class]
)
@Suppress("UNUSED_PARAMETER")
class RouteSpeedServiceTest {
    @Implements(className = "com.mockrun.app.core.location.Hilt_MockLocationService", isInAndroidSdk = false)
    class Startup : ShadowService() {
        @Implementation fun onCreate() = Unit
    }

    @Implements(value = MockLocationEngine::class, isInAndroidSdk = false)
    class Output {
        @Implementation fun register(forceProvider: Boolean) = true
        @Implementation fun inject(lat: Double, lon: Double, alt: Double, speed: Float, bearing: Float, accuracy: Float) = Unit
        @Implementation fun unregister() = Unit
    }

    @Implements(value = HookStateBridge::class, isInAndroidSdk = false)
    class Bridge {
        @Implementation fun setRouteSimulationMode(route: Boolean) = Unit
        @Implementation fun update(ctx: Context?, active: Boolean, lat: Double, lon: Double, alt: Double, bear: Float, spd: Float) = Unit
        companion object {
            var last: Triple<Boolean, Double, Int>? = null
        }
        @Implementation fun publishSensorState(active: Boolean, steps: Long, cadence: Int, fraction: Float) {
            last = Triple(active, steps + fraction.toDouble(), cadence)
        }
    }

    @Test fun cadenceSwitchPublishesFractionAndStopsOnPause() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = RootSuBridge()
        RootSuBridge::class.java.getDeclaredField("isRootedCache").apply {
            isAccessible = true
            set(root, true)
        }
        val engine = SensorMockEngine(root, app)
        engine.setCadenceMode(CadenceMode.RUN)
        engine.setCadenceEnabled(true)
        engine.updateTick(10f, 0.5f)
        assertEquals(Triple(true, 1.5, 180), Bridge.last)
        engine.updateTick(0f, 0f)
        assertEquals(Triple(false, 1.5, 0), Bridge.last)
        engine.updateTick(10f, 0.5f)
        assertEquals(Triple(true, 3.0, 180), Bridge.last)
        engine.setCadenceEnabled(false)
        engine.updateTick(10f, 1f)
        assertEquals(Triple(false, 3.0, 0), Bridge.last)
    }

    private fun confirmRoot(root: RootSuBridge) {
        RootSuBridge::class.java.getDeclaredField("isRootedCache").apply {
            isAccessible = true
            set(root, true)
        }
    }

    @Test fun lateRootRestoresChoiceWithoutResettingPausedCadence() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = RootSuBridge()
        CadencePrefs.saveIntent(app, true, CadenceMode.RUN, 180)
        val engine = SensorMockEngine(root, app)
        engine.applyPersistedIntent()
        assertFalse(engine.sensorState.value.isEnabled)
        confirmRoot(root)
        engine.applyPersistedIntent()
        assertTrue(engine.sensorState.value.isEnabled)
        engine.updateTick(0f, 0f)
        engine.applyPersistedIntent()
        assertEquals(0, engine.sensorState.value.cadenceStepsPerMin)
        engine.applyPersistedIntent(rootAvailable = false)
        assertFalse(engine.sensorState.value.isEnabled)
        assertTrue(CadencePrefs.load(app).enabled)
        engine.applyPersistedIntent()
        assertTrue(engine.sensorState.value.isEnabled)
        engine.setCadenceEnabled(false)
        engine.applyPersistedIntent()
        assertFalse(engine.sensorState.value.isEnabled)
    }

    @Test fun highSpeedAndPausedRetargetingPreserveTheRoute() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val controller = Robolectric.buildService(MockLocationService::class.java)
        val service = controller.get()
        service.simulator = RouteSimulator(KinematicsEngine())
        service.stateRepo = SimulationStateRepository()
        val root = RootSuBridge()
        confirmRoot(root)
        service.sensorEngine = SensorMockEngine(root, app)
        service.sensorEngine.setCadenceMode(CadenceMode.RUN)
        service.sensorEngine.setCadenceEnabled(true)
        controller.create()
        fun send(action: String, speed: Float = 120f) {
            service.onStartCommand(Intent(action).putExtra(MockLocationService.EXTRA_SPEED, speed), 0, 1)
        }
        val repo = service.stateRepo
        try {
            repo.prepareRoute(Route(name = "straight", waypoints = listOf(WayPoint(0.0, 0.0), WayPoint(0.0, 0.05))))
            send(MockLocationService.ACTION_START)
            runBlocking { withTimeout(5000) { repo.state.first { it.currentSpeedKmh > 0f } } }
            val sensor = service.sensorEngine.sensorState
            runBlocking { withTimeout(5000) { sensor.first { it.stepCount > 0 } } }
            assertEquals(180, sensor.value.cadenceStepsPerMin)
            assertEquals(120f, repo.currentState.speedKmh)
            send(MockLocationService.ACTION_PAUSE)
            send(MockLocationService.ACTION_SET_SPEED, 105.5f)
            send(MockLocationService.ACTION_SET_SPEED, Float.NaN)
            send(MockLocationService.ACTION_SET_SPEED, 121f)
            val paused = repo.currentState
            assertEquals(105.5f, paused.speedKmh)
            assertEquals(SimulationStatus.Paused, paused.status)
            val pausedSteps = sensor.value.stepCount
            Thread.sleep(1100)
            assertEquals(0, sensor.value.cadenceStepsPerMin)
            assertEquals(pausedSteps, sensor.value.stepCount)
            assertEquals(paused, repo.currentState)
            service.onStartCommand(Intent(MockLocationService.ACTION_SEEK_DISTANCE)
                .putExtra(MockLocationService.EXTRA_SEEK_DISTANCE_M, 500.0), 0, 2)
            assertEquals(500.0, repo.currentState.distanceTraveledMeters, 0.0001)
            assertEquals(SimulationStatus.Paused, repo.currentState.status)
            send(MockLocationService.ACTION_RESUME)
            runBlocking { withTimeout(5000) { repo.state.first { it.distanceTraveledMeters > 500.0 } } }
            runBlocking { withTimeout(5000) { sensor.first { it.stepCount > pausedSteps } } }
            assertEquals(105.5f, repo.currentState.speedKmh)
            assertTrue(repo.currentState.currentSpeedKmh in 0.1f..10f)
        } finally {
            controller.destroy()
        }
    }
}
