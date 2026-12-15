package com.mockrun.app.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.MotionTokens

internal val LocalTabActive = compositionLocalOf { true }

@Composable
internal fun TabBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled && LocalTabActive.current, onBack)
}

/**
 * Compose only on first visit. At rest the other tabs have no placed children.
 * Keep the outgoing surface behind the destination and out of touch/accessibility.
 */
@Composable
internal fun TabPane(index: Int, selected: Int, content: @Composable () -> Unit) {
    val active = selected == index
    val motion = tween<Float>(if (active) 260 else 160, easing = MotionTokens.EaseOutStrong)
    val progress = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = motion,
        label = "tabVisibility"
    )
    // Reverse from the presented offset, not the opposite side of the screen.
    val signedOffset = animateFloatAsState(
        targetValue = when {
            active -> 0f
            index < selected -> -1f
            else -> 1f
        },
        animationSpec = motion,
        label = "tabOffset"
    )
    var visited by remember { mutableStateOf(false) }
    val visible by remember { derivedStateOf { progress.value > 0f } }
    if (!active && !visited) return
    if (active && !visited) SideEffect { visited = true }
    Box(
        Modifier.fillMaxSize()
            .zIndex(if (active) 1f else 0f)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        .changes.forEach { it.consume() }
                }
            })
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                val travel = 22.dp.toPx()
                layout(child.width, child.height) {
                    if (active || visible) child.placeWithLayer(0, 0) {
                        translationX = signedOffset.value * travel
                        alpha = progress.value
                    }
                }
            }
    ) {
        CompositionLocalProvider(LocalTabActive provides active) { content() }
    }
}
