package com.mockrun.app.feature.map

import android.app.Application
import com.mockrun.app.ui.components.BookmarkBottomSheet
import com.mockrun.app.ui.components.BookmarkKind
import com.mockrun.app.core.location.BookmarkOffsetSettings
import com.mockrun.app.domain.model.Route
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

    @Test fun searchNetworkFailureIsDistinctFromNoMatches() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val error = mutableStateOf<String?>("暂时无法搜索地点，请检查网络后重试")
        val query = mutableStateOf("世纪公园")
        try {
            controller.get().setContent {
                MockRunTheme {
                    MapSearchState(
                        isSearching = false,
                        query = query.value,
                        resultCount = 0,
                        emptyText = "未找到地点",
                        searchError = error.value
                    )
                }
            }
            compose.onNodeWithText("暂时无法搜索地点，请检查网络后重试").assertIsDisplayed()
            compose.onNodeWithText("未找到地点").assertDoesNotExist()
            compose.runOnIdle { error.value = null }
            compose.onNodeWithText("未找到地点").assertIsDisplayed()
            compose.runOnIdle { query.value = "" }
            compose.onNodeWithText("未找到地点").assertDoesNotExist()
        } finally {
            controller.get().setContent {}
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }

    @Test fun collapsedRouteActionsStackAtDoubleFontSize() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val actions = mutableListOf<String>()
        try {
            controller.get().setContent {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                    MockRunTheme {
                        RouteBottomPanel(
                            stage = RouteStage.SELECTING,
                            waypoints = listOf(WayPoint(31.2, 121.5), WayPoint(31.21, 121.51)),
                            simState = SimulationState(),
                            selectedSpeed = 5f,
                            onAddWaypoint = { actions.add("add") },
                            onFinishSelecting = { actions.add("finish") },
                            onRemoveWaypoint = {}, onReverseWaypoints = {}, onUndoWaypoint = {},
                            onClearWaypoints = {}, onReselect = {}, onOpenConfig = {},
                            onSaveRoute = {}, onStartSimulation = {}, onPauseSimulation = {},
                            onResumeSimulation = {}, onStopSimulation = {}
                        )
                    }
                }
            }
            val add = compose.onNodeWithText("添加第 3 点")
            val finish = compose.onNodeWithText("完成规划")
            add.performScrollTo().assertIsDisplayed().performClick()
            finish.performScrollTo().assertIsDisplayed().performClick()
            assertEquals(listOf("add", "finish"), actions)
        } finally {
            controller.get().setContent {}
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }

    @Test fun interruptedDrawerDragReleasesAndTalkBackCanReturnToCollapsed() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val stage = mutableStateOf(MapDrawerStage.COLLAPSED)
        val bodyHeight = mutableStateOf(210.dp)
        val changes = mutableListOf<MapDrawerStage>()
        try {
            controller.get().setContent {
                MockRunTheme {
                    ThreeStageMapDrawer(
                        stage = stage.value,
                        onStageChange = { changes.add(it); stage.value = it },
                        topChromeHeight = 64.dp
                    ) { visible ->
                        val height = when (visible) {
                            MapDrawerStage.COLLAPSED -> 60.dp
                            MapDrawerStage.HALF_EXPANDED -> bodyHeight.value
                            MapDrawerStage.EXPANDED -> 430.dp
                        }
                        Box(Modifier.height(height))
                    }
                }
            }
            val grip = compose.onNodeWithContentDescription("展开面板")
            val originalY = grip.fetchSemanticsNode().boundsInRoot.top
            grip.performTouchInput {
                down(center)
                moveBy(Offset(0f, -220f))
            }
            // A new measured anchor restarts pointerInput before the old pointer's up.
            compose.runOnIdle { bodyHeight.value = 240.dp }
            compose.waitForIdle()
            grip.performTouchInput { cancel() }
            compose.waitForIdle()
            assertEquals(originalY, grip.fetchSemanticsNode().boundsInRoot.top, 1f)
            assertEquals(emptyList<MapDrawerStage>(), changes)
            grip.performSemanticsAction(SemanticsActions.Expand)
            compose.onNodeWithContentDescription("展开更多内容")
                .performSemanticsAction(SemanticsActions.Collapse)
            grip.assertIsDisplayed()
            assertEquals(listOf(MapDrawerStage.HALF_EXPANDED, MapDrawerStage.COLLAPSED), changes)
        } finally {
            controller.get().setContent {}
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }

    @Test fun bookmarkSearchAndOffset() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val offset = mutableStateOf(BookmarkOffsetSettings())
        val routes = listOf("世纪公园", "滨江步道", "图书馆", "公园东门").mapIndexed { i, name ->
            Route(i + 1L, name, listOf(WayPoint(31.215, 121.55)))
        }
        try {
            activity.setContent {
                MockRunTheme(darkTheme = false) {
                    BookmarkBottomSheet(BookmarkKind.LOCATION, routes, null, offset.value,
                        { offset.value = it }, {}, {}, {}, {}, { _, _ -> })
                }
            }
            compose.onNodeWithText("地点收藏").assertIsDisplayed()
            compose.onAllNodesWithContentDescription("重命名收藏地点")[0].assertHasClickAction()
            compose.runOnIdle {
                val view = android.view.inspector.WindowInspector.getGlobalWindowViews().last()
                val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                val dir = java.io.File("build/outputs/feature-previews").apply { mkdirs() }
                java.io.File(dir, "bookmarks.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            compose.onNodeWithText("偏移距离").assertDoesNotExist()
            compose.onNode(isToggleable()).performClick()
            compose.onNodeWithText("偏移距离").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).performTextInput("公园")
            compose.onNodeWithText("滨江步道").assertDoesNotExist()
            compose.onNodeWithText("公园东门").assertIsDisplayed()
            compose.onNodeWithContentDescription("清除搜索内容").performClick()
            compose.onNodeWithText("滨江步道").assertIsDisplayed()
        } finally {
            activity.setContent { }
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }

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
                                onRemoveWaypoint = { idx -> points.value = points.value.filterIndexed { i, _ -> i != idx } },
                                onReverseWaypoints = { points.value = points.value.reversed() },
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
            compose.onNodeWithText("编辑航点").performClick()
            compose.onNodeWithText("航点编辑").assertIsDisplayed()
            compose.onNodeWithText("反转路线").assertIsEnabled()
            snap("route-editor")
            compose.onNodeWithText("反转路线").performClick()
            compose.onNodeWithText("31.21500, 121.55000").assertIsDisplayed()
            compose.onNodeWithContentDescription("清空全部").performClick()
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithText("完成规划").assertIsEnabled()
            compose.onNodeWithText("起点").performClick()
            compose.onNodeWithText("删除此点").performClick()
            compose.onNodeWithText("完成规划").assertIsNotEnabled()
            compose.runOnIdle { assertEquals(listOf("restore", "save", "finish"), actions) }
        } finally {
            activity.setContent { }
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }
}
