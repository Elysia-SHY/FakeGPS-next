package com.mockrun.app.feature.mock

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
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
class FeatureDashboardTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun actionsAndNavigation() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val running = mutableStateOf(false)
        val joystick = mutableStateOf(false)
        val dark = mutableStateOf(false)
        val actions = mutableListOf<String>()
        try {
            activity.setContent {
                MockRunTheme(darkTheme = dark.value) {
                    FeatureDashboard(
                        address = "上海市 · 世纪公园", source = "地图选定点",
                        latitude = 31.215, longitude = 121.55,
                        running = running.value, joystick = joystick.value,
                        appCount = 2, placeCount = 3,
                        onCopy = { actions.add("copy") }, onMap = { actions.add("map") },
                        onRestore = { actions.add("restore") }, onJoystick = { joystick.value = it },
                        onToggle = { running.value = !running.value },
                        joystickOptions = { Text("尺寸") }
                    ) { Text("详情 · ${it.title}") }
                }
            }
            compose.onNodeWithText("开启虚拟定位").assertIsDisplayed()
            fun snap(name: String) = compose.runOnIdle {
                val view = activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                val dir = java.io.File("build/outputs/feature-previews").apply { mkdirs() }
                java.io.File(dir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
            snap("features-light")
            compose.onNodeWithContentDescription("复制坐标").performClick()
            compose.onNodeWithText("地图选点").performClick()
            compose.onNodeWithText("回到真机").performClick()
            compose.runOnIdle { assertEquals(listOf("copy", "map", "restore"), actions) }
            compose.onNodeWithText("开启虚拟定位").performClick()
            compose.onNodeWithText("停止虚拟定位").assertIsDisplayed()
            compose.runOnIdle { dark.value = true }
            snap("features-dark")
            compose.onNodeWithContentDescription("悬浮摇杆").performClick()
            compose.onNodeWithText("尺寸").assertIsDisplayed()
            FeaturePage.entries.filterNot { it == FeaturePage.Home }.forEach { page ->
                compose.onNodeWithText(page.title).performScrollTo().performClick()
                compose.onNodeWithText("详情 · ${page.title}").assertIsDisplayed()
                if (page == FeaturePage.System) {
                    compose.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
                } else compose.onNodeWithContentDescription("返回功能").performClick()
                compose.onNodeWithText("功能").assertExists()
            }
        } finally {
            activity.setContent { }
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }
}
