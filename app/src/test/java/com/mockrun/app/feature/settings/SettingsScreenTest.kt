package com.mockrun.app.feature.settings

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.mockrun.app.core.designsystem.AppAppearancePreferences
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import com.mockrun.app.core.designsystem.MockRunTheme
import com.mockrun.app.core.designsystem.useLiquidGlass
import org.junit.Assert.assertTrue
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
class SettingsScreenTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun settingsNavigationAndMaterialPreference() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        AppAppearancePreferences.initialize(activity)
        var libraryOpened = false
        try {
            activity.setContent {
                MockRunTheme {
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides useLiquidGlass()) {
                        SettingsScreen(onNavigateToLibrary = { libraryOpened = true })
                    }
                }
            }
            compose.onNodeWithText("备份与恢复").performClick()
            compose.onNodeWithText("导出备份").assertIsDisplayed().assertHasClickAction()
            compose.onNodeWithText("从文件恢复").assertIsDisplayed().assertHasClickAction()
            compose.onNodeWithText("备份未加密", substring = true).assertExists()
            compose.onNodeWithContentDescription("返回设置").performClick()
            compose.onNodeWithText("外观").performClick()
            compose.onNodeWithText("流畅").assertIsSelected()
            compose.onNodeWithText("精细").performClick().assertIsSelected()
            compose.onNodeWithText("流畅").performClick().assertIsSelected()
            compose.onNodeWithText("跟随系统省电模式").assertIsOff().performClick()
            val power = activity.getSystemService(android.os.PowerManager::class.java)
            fun setPowerSaver(active: Boolean) = compose.runOnIdle {
                org.robolectric.Shadows.shadowOf(power).setIsPowerSaveMode(active)
                activity.sendBroadcast(android.content.Intent(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            }
            setPowerSaver(true)
            compose.onNodeWithText("系统正在省电，已暂时切换为实色").assertIsOn()
            setPowerSaver(false)
            compose.onNodeWithText("实时模糊、边缘折射与高光").assertIsOn()
            compose.onNodeWithText("液态玻璃").assertIsOn().performClick()
            compose.onNodeWithText("跟随系统省电模式").assertDoesNotExist()
            compose.onNodeWithText("液态玻璃").assertIsOff().performClick()
            compose.onNodeWithText("跟随系统省电模式").assertIsOn()
            compose.onNodeWithContentDescription("返回设置").performClick()
            compose.onNodeWithText("版本更新").performClick()
            compose.onNodeWithContentDescription("刷新同步").assertIsDisplayed()
            compose.onNodeWithContentDescription("返回设置").performClick()
            compose.onNodeWithText("诊断与日志").performClick()
            compose.onNodeWithText("保护隐私（不生成敏感日志）").performScrollTo().assertIsOn()
            compose.onNodeWithText("最近一次 BLE 采集").performScrollTo().assertIsDisplayed()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("蓝牙：", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("查看诊断报告").performScrollTo().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("诊断报告预览").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("诊断报告预览").assertIsDisplayed()
            compose.onNodeWithText("复制").performClick()
            compose.runOnIdle {
                val cm = activity.getSystemService(android.content.ClipboardManager::class.java)
                val clip = requireNotNull(cm?.primaryClip)
                val report = clip.getItemAt(0).text.toString()
                assertTrue(report.startsWith("FakeGPS-next · 通用应用诊断"))
                assertTrue(report.contains("AppOps"))
                assertTrue(report.contains("通用应用日志"))
                assertTrue(!report.contains("LSPosed") && !report.contains("设备型号"))
                assertTrue(clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)
            }
            compose.onNodeWithText("保存文本").assertHasClickAction()
            compose.onNodeWithText("附上本应用可见的 LSPosed 状态").assertDoesNotExist()
            compose.onNodeWithText("关闭").performClick()
            compose.onNodeWithText("保护隐私（不生成敏感日志）").performScrollTo().assertIsOn().performClick()
            compose.onNodeWithText("关闭隐私保护？").assertIsDisplayed()
            compose.onNodeWithText("关闭保护").performClick()
            compose.onNodeWithText("保护隐私（不生成敏感日志）").assertIsOff().performClick()
            compose.onNodeWithText("保护隐私（不生成敏感日志）").assertIsOn()
            compose.onNodeWithText("设备型号").performScrollTo().assertIsDisplayed()
            compose.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("路线库").performClick()
            compose.runOnIdle { assertTrue(libraryOpened) }
        } finally {
            activity.setContent { }
            compose.waitForIdle()
            controller.pause().stop().destroy()
        }
    }
}
