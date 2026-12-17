package com.mockrun.app.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, manifest = Config.NONE)
class SimParamStoreTest {
    @Test fun cruiseTargetsSurviveReopeningAndStayBounded() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        for (speed in listOf(1f, 8.5f, 80f, 80.5f, 100f, 119.9f, 120f)) {
            SimParamStore.saveSpeedKmh(app, speed)
            assertEquals(speed, SimParamStore.loadSpeedKmh(app))
            assertEquals(speed, SimParamStore.restoredSpeedKmh(speed))
        }
        SimParamStore.saveSpeedKmh(app, 121f)
        assertEquals(120f, SimParamStore.loadSpeedKmh(app))
        SimParamStore.saveSpeedKmh(app, Float.NaN)
        assertEquals(120f, SimParamStore.loadSpeedKmh(app))
        assertEquals(120f, SimParamStore.restoredSpeedKmh(999f))
        assertEquals(8f, SimParamStore.restoredSpeedKmh(Float.POSITIVE_INFINITY))
        assertEquals(8f, SimParamStore.restoredSpeedKmh(0f))
    }
}
