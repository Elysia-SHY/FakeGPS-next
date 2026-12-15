package com.mockrun.app.feature.route

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.Density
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
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w640dp-h360dp-land-xhdpi")
class RouteImportDialogTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun withActivity(test: (ComponentActivity) -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            test(controller.get())
        } finally {
            controller.get().setContent {}
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }

    @Test fun largeTextLandscapeSelectsOneValidSegmentAndDoesNotMixLandmarks() = withActivity { activity ->
        val selected = mutableListOf<Int>()
        activity.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                MockRunTheme(darkTheme = true) {
                    GpxSegmentPicker(
                        requestId = 1,
                        segments = listOf(
                            GpxSegmentChoice(10, "无可用路线", 1),
                            GpxSegmentChoice(11, "河北段", 81),
                            GpxSegmentChoice(12, "河南段", 57)
                        ),
                        standaloneWaypointCount = 3,
                        onSelect = { selected.add(it) },
                        onCancel = {}
                    )
                }
            }
        }
        val confirm = compose.onNodeWithText("导入所选路段")
        val list = compose.onNode(hasScrollAction())
        confirm.assertIsDisplayed().assertIsNotEnabled()
        list.performScrollToNode(hasText("文件另有 3 个独立地标，不会添加到路线。"))
        compose.onNodeWithText("文件另有 3 个独立地标，不会添加到路线。").assertIsDisplayed()
        list.performScrollToNode(hasText("无可用路线"))
        compose.onNodeWithText("无可用路线").assertIsNotEnabled()
        list.performScrollToNode(hasText("河北段"))
        compose.onNodeWithText("河北段").performClick().assertIsSelected()
        list.performScrollToNode(hasText("河南段"))
        compose.onNodeWithText("河南段").performClick().assertIsSelected()
        confirm.assertIsEnabled().performClick()
        assertEquals(listOf(12), selected)
    }

    @Test fun discardAndRestoreUseDifferentConfirmationText() = withActivity { activity ->
        val actions = mutableListOf<String>()
        activity.setContent {
            MockRunTheme {
                DraftReplacementDialog("导入 GPX", true, { actions.add("restore") }, { actions.add("cancel") })
            }
        }
        compose.onNodeWithText("恢复上一个草稿？").assertIsDisplayed()
        compose.onNodeWithText("保留草稿").performClick()
        assertEquals(listOf("cancel"), actions)
    }
}
