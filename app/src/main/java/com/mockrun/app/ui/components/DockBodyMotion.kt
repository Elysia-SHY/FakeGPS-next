package com.mockrun.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.BottomBarMetrics
import com.mockrun.app.core.designsystem.MotionTokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** All values are px. Downward travel also has to clear the system gesture inset. */
internal data class DockTravel(val x: Float, val up: Float, val down: Float, val edge: Float) {
    companion object {
        fun from(density: Density) = with(density) {
            val edge = minOf(5.5.dp, BottomBarMetrics.barHorizontalMargin - 2.dp).toPx()
            DockTravel(
                x = minOf(4.dp.toPx(), edge),
                up = 7.dp.toPx(),
                down = minOf(3.5.dp, BottomBarMetrics.barVerticalMargin - 2.dp).toPx(),
                edge = edge
            )
        }
    }

    fun clamp(p: Offset) = Offset(p.x.coerceIn(-x, x), p.y.coerceIn(-up, down))

    fun target(origin: Offset, delta: Offset) = Offset(
        rubberAxis(origin.x, delta.x, x, x, 0.135f),
        rubberAxis(origin.y, delta.y, up, down, 0.185f)
    )

    fun releaseVelocity(raw: Offset, at: Offset) = Offset(
        dockBodyReleaseVelocity(raw.x, at.x, x),
        dockBodyReleaseVelocity(raw.y, at.y, if (at.y < 0f) up else down)
    )
}

// Absolute displacement, not accumulated clipped deltas: returning along the
// same path always returns to the pickup point, regardless of input frequency.
private fun rubberAxis(start: Float, delta: Float, negative: Float, positive: Float, gain: Float): Float {
    if (!delta.isFinite() || delta == 0f) return start
    val room = if (delta > 0f) positive - start else negative + start
    if (room <= 0f) return start
    val pull = abs(delta) * gain
    return start + delta.sign * room * (pull / (room + pull))
}

internal fun dockBodyReleaseVelocity(velocity: Float, at: Float, limit: Float): Float {
    if (!velocity.isFinite() || limit <= 0f) return 0f
    val attenuation = if (velocity * at > 0f) (1f - abs(at) / limit).coerceIn(0f, 1f) else 1f
    return (velocity * 0.12f).coerceIn(-limit * 10f, limit * 10f) * attenuation
}

/**
 * The direct component follows the pointer in its input frame; only the remaining
 * 36% trails on a short spring. Release starts at the actual displayed transform.
 * Reads of the high-frequency values stay in the graphics layer / pointer handler.
 */
internal class DockBodyMotion(private val limits: DockTravel, private val enabled: Boolean) {
    private val spring = Animatable(Offset.Zero, Offset.VectorConverter)
    private var origin = Offset.Zero
    private var goal by mutableStateOf(Offset.Zero)
    private var handoff by mutableStateOf<Offset?>(null)
    private var momentum = Offset.Zero
    var pressed by mutableStateOf(false)
        private set

    val offset: Offset
        get() = when {
            !enabled -> Offset.Zero
            pressed -> limits.clamp(goal * 0.64f + (handoff ?: spring.value) * 0.36f)
            else -> handoff ?: limits.clamp(spring.value)
        }

    fun grab() {
        origin = offset
        goal = origin
        // A re-grab may arrive before the release spring has even had one frame.
        handoff = origin
        pressed = true
    }

    fun move(delta: Offset) {
        if (enabled) goal = limits.target(origin, delta)
    }

    fun release(velocity: Offset) {
        val from = offset
        handoff = from
        momentum = limits.releaseVelocity(velocity, from)
        pressed = false
    }

    // One effect per press/release, not per MOVE. Animatable transfers velocity
    // between overlapping follow requests and cancels the previous animation.
    suspend fun animate() {
        if (!enabled) return
        if (pressed) {
            spring.snapTo(origin)
            if (!pressed) return
            handoff = null
            coroutineScope {
                snapshotFlow { goal }.collect { target ->
                    launch { spring.animateTo(target, MotionTokens.DockFollowSpringSpec) }
                }
            }
        } else {
            val from = handoff ?: return
            spring.snapTo(from)
            if (pressed) return
            handoff = null
            spring.animateTo(Offset.Zero, MotionTokens.DockReleaseSpringSpec, initialVelocity = momentum)
        }
    }
}

internal data class DockBodyShape(val width: Float, val height: Float)

internal fun dockBodyShape(width: Float, limits: DockTravel, offset: Offset, press: Float): DockBodyShape {
    val pressure = press.coerceIn(-0.15f, 1.12f)
    val side = (abs(offset.x) / limits.x).coerceIn(0f, 1f)
    val lift = (-offset.y / limits.up).coerceIn(0f, 1f)
    val sink = (offset.y / limits.down).coerceIn(0f, 1f)
    val widthBudget = 1f + 2f * (limits.edge - abs(offset.x)).coerceAtLeast(0f) / width.coerceAtLeast(1f)
    return DockBodyShape(
        width = minOf(widthBudget, 1f + 0.006f * pressure + 0.004f * side - 0.008f * lift),
        height = 1f - 0.026f * pressure - 0.010f * side + 0.057f * lift - 0.012f * sink
    )
}
