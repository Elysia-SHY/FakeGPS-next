package com.mockrun.app.ui.components

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.mockrun.app.core.designsystem.AppAppearancePreferences
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import com.mockrun.app.core.designsystem.MockRunTheme
import com.mockrun.app.feature.disclaimer.DisclaimerGateScreen
import com.mockrun.app.feature.disclaimer.DisclaimerPrefs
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
class NoticeAndDockTest {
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

    private fun snapshot(activity: ComponentActivity, name: String) = compose.runOnIdle {
        val view = activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val dir = java.io.File("build/outputs/feature-previews").apply { mkdirs() }
        java.io.File(dir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun confirmationNeedsReadingAndExactPhrase() = withActivity { activity ->
        var accepted = 0
        activity.setContent {
            MockRunTheme(darkTheme = false) {
                DisclaimerGateScreen(onAccepted = { accepted++ }, onDecline = {})
            }
        }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("继续阅读").assertIsDisplayed()
        snapshot(activity, "notice-read")
        compose.onNodeWithText("法律适用").performScrollTo()
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.onNodeWithText("下一步").performClick()
        snapshot(activity, "notice-confirm")
        compose.onNode(hasSetTextAction()).performTextInput("我已")
        compose.onNodeWithText("同意并进入").assertIsNotEnabled()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("下一步").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement(DisclaimerPrefs.requiredPhrase)
        compose.onNodeWithText("同意并进入").assertIsEnabled().performClick()
        assertEquals(1, accepted)
    }

    @Test fun releaseCommitsOnceAndSlideAwayCancels() = withActivity { activity ->
        val index = mutableIntStateOf(0)
        val actions = mutableListOf<Int>()
        val tabs = listOf("定位", "路线", "功能", "设置").map { FloatingTabItem(it, it, Icons.Default.Place) }
        activity.setContent {
            MockRunTheme {
                AndroidFloatingBottomBar(tabs = tabs, currentPosition = index.intValue.toFloat(),
                    onTabSelected = { actions.add(it); index.intValue = it })
            }
        }
        val first = compose.onNodeWithText("定位")
        val last = compose.onNodeWithText("设置")
        val dx = last.fetchSemanticsNode().boundsInRoot.center.x - first.fetchSemanticsNode().boundsInRoot.center.x
        first.performTouchInput { swipe(center, center + Offset(dx, 0f), 300) }
        compose.waitForIdle()
        last.assertIsSelected()
        last.performTouchInput { swipe(center, center - Offset(dx, 360f), 300) }
        compose.waitForIdle()
        last.assertIsSelected()
        last.performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf(3), actions)
    }

    @Test fun verticalOrMultiTouchCancelsAndReversalCommitsOnlyTheFinalPreview() = withActivity { activity ->
        val index = mutableIntStateOf(0)
        val actions = mutableListOf<Int>()
        val tabs = listOf("定位", "路线", "功能", "设置").map { FloatingTabItem(it, it, Icons.Default.Place) }
        activity.setContent {
            MockRunTheme {
                AndroidFloatingBottomBar(tabs = tabs, currentPosition = index.intValue.toFloat(),
                    onTabSelected = { actions.add(it); index.intValue = it })
            }
        }
        val first = compose.onNodeWithText("定位")
        val last = compose.onNodeWithText("设置")
        val dx = last.fetchSemanticsNode().boundsInRoot.center.x - first.fetchSemanticsNode().boundsInRoot.center.x
        last.performTouchInput {
            down(center)
            moveBy(Offset(-20f, 36f))
            up()
        }
        last.performTouchInput {
            down(0, center)
            down(1, center + Offset(12f, 0f))
            up(1)
            up(0)
        }
        first.assertIsSelected()
        first.performTouchInput {
            down(center)
            moveBy(Offset(dx, 0f))
            moveBy(Offset(-2f * dx / 3f, 0f))
            up()
        }
        compose.onNodeWithText("路线").assertIsSelected()
        assertEquals(listOf(1), actions)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun hardwareKeySelectsFocusedTabOnce() = withActivity { activity ->
        val index = mutableIntStateOf(0)
        val actions = mutableListOf<Int>()
        val tabs = listOf("定位", "路线", "功能", "设置").map { FloatingTabItem(it, it, Icons.Default.Place) }
        activity.setContent {
            MockRunTheme {
                AndroidFloatingBottomBar(tabs = tabs, currentPosition = index.intValue.toFloat(),
                    onTabSelected = { actions.add(it); index.intValue = it })
            }
        }
        val route = compose.onNodeWithText("路线")
        route.performSemanticsAction(SemanticsActions.RequestFocus)
        route.assertIsFocused().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }
        route.assertIsSelected()
        assertEquals(listOf(1), actions)
    }

    @Test fun detailedGlassKeepsChromeBlurUnderTheLensThroughPressDragAndCancel() = withActivity { activity ->
        val previous = AppAppearancePreferences.detailedGlass.value
        val actions = mutableListOf<Int>()
        val tabs = listOf("定位", "路线", "功能", "设置").map { FloatingTabItem(it, it, Icons.Default.Place) }
        try {
            AppAppearancePreferences.detailedGlass.value = true
            activity.setContent {
                MockRunTheme {
                    CompositionLocalProvider(LocalLiquidGlassEnabled provides true) {
                        AndroidFloatingBottomBar(tabs = tabs, currentPosition = 0f, backdrop = emptyBackdrop(),
                            onTabSelected = { actions.add(it) })
                    }
                }
            }
            val chrome = compose.onNodeWithTag("dock-blurred-chrome")
            val lens = compose.onNodeWithTag("dock-pressed-refraction")
            val first = compose.onNodeWithText("定位")
            val next = compose.onNodeWithText("路线")
            val width = next.fetchSemanticsNode().boundsInRoot.center.x - first.fetchSemanticsNode().boundsInRoot.center.x
            chrome.assertExists()
            lens.assertDoesNotExist()
            first.performTouchInput { down(center); advanceEventTime(600) }
            lens.assertExists()
            chrome.assertExists()
            first.performTouchInput { moveBy(Offset(width, 0f)) }
            lens.assertExists()
            chrome.assertExists()
            first.performTouchInput { cancel() }
            lens.assertDoesNotExist()
            chrome.assertExists()
            assertEquals(emptyList<Int>(), actions)
            first.performTouchInput { down(center) }
            lens.assertExists()
            chrome.assertExists()
            first.performTouchInput { up() }
            lens.assertDoesNotExist()
            chrome.assertExists()
            compose.runOnIdle { AppAppearancePreferences.detailedGlass.value = false }
            first.performTouchInput { down(center); advanceEventTime(600) }
            lens.assertDoesNotExist()
            chrome.assertDoesNotExist()
            first.performTouchInput { up() }
        } finally {
            compose.runOnIdle { AppAppearancePreferences.detailedGlass.value = previous }
        }
    }

    @Test fun allFourTabsMoveAndReverseTogetherThenReturnToTheirAnchor() = withActivity { activity ->
        val actions = mutableListOf<Int>()
        val index = mutableIntStateOf(1)
        val tabs = listOf("定位", "路线", "功能", "设置").map { FloatingTabItem(it, it, Icons.Default.Place) }
        activity.setContent {
            MockRunTheme {
                AndroidFloatingBottomBar(tabs = tabs, currentPosition = index.intValue.toFloat(),
                    onTabSelected = { actions.add(it); index.intValue = it })
            }
        }
        val route = compose.onNodeWithText("路线")
        val group = compose.onNodeWithTag("dock-visual-group")
        fun groupX() = group.fetchSemanticsNode().boundsInRoot.center.x
        fun centers() = tabs.map { compose.onNodeWithText(it.title).fetchSemanticsNode().boundsInRoot.center.x }
        val rest = centers()
        val bodyRest = groupX()
        val width = rest[2] - rest[1]
        route.performTouchInput {
            down(center)
            moveBy(Offset(width * 0.85f, 0f))
        }
        val right = centers()
        val bodyRight = groupX()
        org.junit.Assert.assertTrue(right.indices.all { right[it] > rest[it] + width * 0.045f })
        org.junit.Assert.assertTrue(bodyRight > bodyRest + width * 0.07f)
        route.performTouchInput { moveBy(Offset(-width * 0.40f, 0f)) }
        val reversed = centers()
        org.junit.Assert.assertTrue(reversed.indices.all { reversed[it] < right[it] - width * 0.045f })
        org.junit.Assert.assertTrue(groupX() < bodyRight - width * 0.07f)
        assertEquals(emptyList<Int>(), actions)
        route.performTouchInput { cancel() }
        route.assertIsSelected()
        assertEquals(bodyRest, groupX(), 2f)
        centers().forEachIndexed { i, x -> assertEquals(rest[i], x, 2f) }
        route.performTouchInput {
            down(center)
            moveBy(Offset(width, 0f))
            up()
        }
        compose.onNodeWithText("功能").assertIsSelected()
        assertEquals(listOf(2), actions)
        assertEquals(bodyRest, groupX(), 2f)
        centers().forEachIndexed { i, x -> assertEquals(rest[i], x, 2f) }
    }
}
