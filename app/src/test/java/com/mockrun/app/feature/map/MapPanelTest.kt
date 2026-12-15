package com.mockrun.app.feature.map

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import com.mockrun.app.feature.map.tabs.*
import com.mockrun.app.domain.model.SimulationState
import com.mockrun.app.domain.model.WayPoint
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mockrun.app.core.designsystem.MockRunTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
class MapPanelTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun locationAndRouteDrawers() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val route = mutableStateOf(false)
        val points = mutableStateOf(listOf(WayPoint(31.215, 121.55)))
        val actions = mutableListOf<String>()
        try {
            activity.setContent {
                MockRunTheme(darkTheme = route.value) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        if (route.value) {
                            RouteBottomPanel(
                                stage = RouteStage.SELECTING, waypoints = points.value,
                                simState = SimulationState(), selectedSpeed = 5f,
                                onAddWaypoint = { points.value += WayPoint(31.22, 121.56) },
                                onFinishSelecting = { actions.add("finish") },
                                onUndoWaypoint = {}, onClearWaypoints = {}, onReselect = {},
                                onOpenConfig = {}, onSaveRoute = {}, onStartSimulation = {},
                                onPauseSimulation = {}, onResumeSimulation = {}, onStopSimulation = {}
                            )
                        } else {
                            LocationControlPanel(
                                isMockActive = false, latitude = 31.215, longitude = 121.55,
                                address = "上海市 · 世纪公园", searchQuery = "", searchResults = emptyList(),
                                isSearching = false, onSearchQueryChange = {}, onSearchResultSelect = {},
                                onClearSearch = {}, onStartMock = {}, onStopMock = {},
                                onResetRealLocation = { actions.add("restore") },
                                onSaveLocation = { actions.add("save") }, onSelectSavedRoute = {}
                            )
                        }
                    }
                }
            }
            fun snap(name: String) = compose.runOnIdle {
                val view = activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                val dir = java.io.File("build/outputs/feature-previews").apply { mkdirs() }
                java.io.File(dir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            fun expand() {
                compose.onNodeWithContentDescription("展开面板")
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                compose.waitForIdle()
            }
            expand()
            compose.onNodeWithText("回到真机").performClick()
            compose.onNodeWithText("收藏地点").performClick()
            snap("location-panel")
            compose.runOnIdle { route.value = true }
            expand()
            compose.onNodeWithText("选择终点").assertIsDisplayed()
            compose.onNodeWithText("完成规划").assertIsNotEnabled()
            compose.onNodeWithText("添加第 2 点").performClick()
            compose.onNodeWithText("31.22000, 121.56000").assertIsDisplayed()
            compose.onNodeWithText("完成规划").assertIsEnabled().performClick()
            snap("route-panel")
            compose.runOnIdle { assertEquals(listOf("restore", "save", "finish"), actions) }
        } finally {
            activity.setContent { }
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }
}
