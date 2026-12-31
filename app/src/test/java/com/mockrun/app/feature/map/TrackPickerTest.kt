package com.mockrun.app.feature.map

import android.app.Application
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import com.mockrun.app.core.designsystem.MockRunTheme
import com.mockrun.app.domain.model.*
import com.mockrun.app.feature.map.tabs.RouteBottomPanel
import com.mockrun.app.feature.map.tabs.RouteStage
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.TilesOverlay
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
class TrackPickerTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun tileCaptureUsesProjectionAndPreservesOffCentreTap() {
        val map = MapView(ApplicationProvider.getApplicationContext<Application>())
        try {
            map.setUseDataConnection(false)
            map.layout(0, 0, 1080, 1600)
            map.controller.setZoom(18.0)
            val center = GeoPoint(31.0, 121.0)
            map.controller.setCenter(center)
            map.overlayManager.tilesOverlay = object : TilesOverlay(map.tileProvider, map.context) {
                override fun draw(canvas: Canvas, projection: Projection) {
                    val p = projection.toPixels(center, null)
                    val scale = projection.metersToPixels(1f)
                    val paint = Paint().apply {
                        color = 0xffaa4946.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = 8 * scale
                    }
                    canvas.translate(p.x.toFloat(), p.y.toFloat())
                    canvas.rotate(34f)
                    canvas.drawRoundRect(-79*scale, -37*scale, 79*scale, 37*scale, 37*scale, 37*scale, paint)
                }
            }
            val tap = GeoPoint(31.00009, 121.0001)
            val pixels = requireNotNull(satelliteCrop(map, tap))
            val oval = requireNotNull(TrackDetector.detect(pixels))
            assertEquals(-9.5, oval.x, 2.0)
            assertEquals(10.0, oval.y, 2.0)
            assertEquals(400.0, oval.length, 15.0)
            val second = requireNotNull(TrackDetector.detect(requireNotNull(satelliteCrop(map, center))))
            assertEquals(oval.length, second.length, 1.0)
            val route = oval.route(WayPoint(tap.latitude, tap.longitude), false)
            assertEquals(0.0, route.closingGapMeters, 0.0)
        } finally { map.onDetach() }
    }

    @Test fun panelCanCancelOrAdoptGeneratedRoute() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val picker = TrackPicker(scope)
        var result: Route? = null
        try {
            controller.get().setContent {
                MockRunTheme {
                    RouteBottomPanel(stage = RouteStage.SELECTING, waypoints = emptyList(),
                        simState = SimulationState(), selectedSpeed = 8f,
                        onAddWaypoint = {}, onFinishSelecting = {}, onRemoveWaypoint = {},
                        onReverseWaypoints = {}, onUndoWaypoint = {}, onClearWaypoints = {},
                        onReselect = {}, onOpenConfig = {}, onSaveRoute = {}, onStartSimulation = {},
                        onPauseSimulation = {}, onResumeSimulation = {}, onStopSimulation = {},
                        onFindTrack = { picker.reset() },
                        trackControls = if (picker.active) {
                            { TrackControls(picker) { result = it; picker.close() } }
                        } else null)
                }
            }
            fun click(text: String) = compose.onNodeWithText(text).assertIsDisplayed().performClick()
            click("识别操场")
            click("取消")
            compose.runOnIdle { assertNull(result) }
            click("识别操场")
            click("三点辅助")
            compose.runOnIdle {
                for (point in listOf(WayPoint(31.0,121.0), WayPoint(31.0,121.00088), WayPoint(31.000665,121.0003))) {
                    picker.tap(point) { error("manual mode must not capture") }
                }
            }
            click("逆时针")
            compose.runOnIdle { assertTrue(picker.clockwise) }
            click("使用路线")
            compose.runOnIdle {
                assertEquals(RouteMode.LOOP, result?.mode)
                assertEquals(400.0, requireNotNull(result).totalDistanceMeters, 3.0)
            }
        } finally {
            scope.cancel()
            controller.get().setContent {}
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }
}
