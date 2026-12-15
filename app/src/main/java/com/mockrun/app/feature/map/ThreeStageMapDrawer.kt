package com.mockrun.app.feature.map

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.AppShapes
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import com.mockrun.app.core.designsystem.ScreenInsets
import com.mockrun.app.core.designsystem.liquidGlass
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

enum class MapDrawerStage {
    COLLAPSED,
    HALF_EXPANDED,
    EXPANDED
}

/**
 * Actual, unconstrained content heights measured for each stage. The shared handle is added by
 * [calculateThreeStageDrawerAnchors], so callers never need to estimate card paddings.
 */
data class DrawerContentHeights(
    val collapsed: Dp,
    val halfExpanded: Dp,
    val expanded: Dp
)

/**
 * Full drawer heights measured from the screen bottom. Subtracting [bottomReservation] gives the
 * visible Liquid Glass surface height. This keeps collision math and Dock clearance in one unit.
 */
data class ThreeStageDrawerAnchors(
    val collapsed: Dp,
    val halfExpanded: Dp,
    val expanded: Dp,
    val bottomReservation: Dp
) {
    fun heightFor(stage: MapDrawerStage): Dp = when (stage) {
        MapDrawerStage.COLLAPSED -> collapsed
        MapDrawerStage.HALF_EXPANDED -> halfExpanded
        MapDrawerStage.EXPANDED -> expanded
    }

    fun surfaceHeightFor(stage: MapDrawerStage): Dp = heightFor(stage) - bottomReservation
}

private val DrawerHorizontalMargin = 12.dp
private val DrawerTopGap = 24.dp
private val DrawerMinimumAnchorGap = 32.dp
private val DrawerHandleHeight = 32.dp
private val DrawerMaxWidth = 560.dp
private val DrawerDragPositionalThreshold = 0.48f
private val DrawerDragVelocityThreshold = 720.dp
private val DrawerRubberBandMaxStretch = 20.dp
private val DrawerDefaultVelocityThresholdPx = 1_600f
private val DrawerSnapSpringSpec = spring<Float>(
    dampingRatio = 0.68f,
    stiffness = 320f
)

/**
 * Produces three ordered, Dock-safe anchors without forcing the expanded sheet to fill the screen.
 *
 * The expanded anchor is the natural measured content height, capped by:
 * `viewport - topChrome - 24dp`. The half anchor may additionally be capped to preserve the
 * route map-selection viewport. If content is taller than either cap, the shared drawer exposes
 * vertical scrolling inside that stage instead of adding blank space below the last control.
 */
internal fun calculateThreeStageDrawerAnchors(
    viewportHeight: Dp,
    topChromeHeight: Dp,
    bottomReservation: Dp,
    contentHeights: DrawerContentHeights,
    minMapVisibilityFraction: Float = 0f
): ThreeStageDrawerAnchors {
    // During split-screen resize a transient 0–1dp viewport must not create an empty coerceIn range.
    val safeViewport = viewportHeight.coerceAtLeast(2.dp)
    val safeTopChrome = topChromeHeight.coerceIn(0.dp, safeViewport - 1.dp)
    val safeBottom = bottomReservation.coerceIn(1.dp, safeViewport - 1.dp)

    // Dock top minus an 8dp breathing gap is represented directly by ScreenInsets.bottomBarHeight.
    val maxAnchor = (safeViewport - safeTopChrome - DrawerTopGap)
        .coerceAtLeast(safeBottom + 1.dp)
    val maxSurface = (maxAnchor - safeBottom).coerceAtLeast(1.dp)

    val naturalCollapsed = DrawerHandleHeight + contentHeights.collapsed
    val naturalHalf = DrawerHandleHeight + contentHeights.halfExpanded
    val naturalExpanded = DrawerHandleHeight + contentHeights.expanded

    val expandedSurface = minOf(naturalExpanded, maxSurface).coerceAtLeast(1.dp)
    if (expandedSurface < 3.dp) {
        // No room for two 1dp gaps. Collapse the anchors until the window has size again.
        val limit = safeBottom + expandedSurface
        return ThreeStageDrawerAnchors(limit, limit, limit, safeBottom)
    }
    // In short landscape windows spend space on the grip and scrollable content before anchor gaps.
    val availableGap = ((expandedSurface - DrawerHandleHeight) / 3f).coerceAtLeast(1.dp)
    val gap = minOf(DrawerMinimumAnchorGap, availableGap)

    val collapsedSurface = naturalCollapsed
        .coerceAtMost((expandedSurface - gap * 2f).coerceAtLeast(1.dp))
        .coerceAtLeast(1.dp)

    val naturalHalfSurface = naturalHalf
        .coerceAtMost((expandedSurface - gap).coerceAtLeast(collapsedSurface + 1.dp))
    var halfSurface = naturalHalfSurface
        .coerceAtLeast((collapsedSurface + gap).coerceAtMost(expandedSurface - 1.dp))

    if (minMapVisibilityFraction > 0f) {
        // The map viewport starts below top chrome. Anchor includes the Dock reservation.
        val maxHalfAnchor = safeViewport * (1f - minMapVisibilityFraction.coerceIn(0f, 0.9f)) -
            safeTopChrome
        val maxHalfSurface = (maxHalfAnchor - safeBottom)
            .coerceAtLeast(collapsedSurface + 1.dp)
            .coerceAtMost(expandedSurface - 1.dp)
        if (maxHalfSurface > collapsedSurface) {
            halfSurface = halfSurface.coerceAtMost(maxHalfSurface)
        }
    }

    halfSurface = halfSurface.coerceIn(
        (collapsedSurface + 1.dp).coerceAtMost(expandedSurface - 1.dp),
        (expandedSurface - 1.dp).coerceAtLeast(collapsedSurface + 1.dp)
    )

    return ThreeStageDrawerAnchors(
        collapsed = safeBottom + collapsedSurface,
        halfExpanded = safeBottom + halfSurface,
        expanded = safeBottom + expandedSurface,
        bottomReservation = safeBottom
    )
}

/**
 * Chooses a release target using only the current stage and its neighbours. A moderate drag or
 * ordinary flick moves exactly one step. No single gesture can skip the middle anchor.
 */
internal fun resolveDrawerStageAfterDrag(
    currentStage: MapDrawerStage,
    startHeight: Float,
    releasedHeight: Float,
    velocityY: Float,
    anchors: ThreeStageDrawerAnchors,
    positionalThreshold: Float = DrawerDragPositionalThreshold,
    velocityThreshold: Float = DrawerDefaultVelocityThresholdPx
): MapDrawerStage {
    val delta = releasedHeight - startHeight
    if (abs(delta) < 0.5f) return currentStage

    val ordered = MapDrawerStage.entries
    // The requested stage can already be EXPANDED while an interrupted spring is
    // still below HALF. Anchor this new gesture to what the user actually grabbed.
    val nearestStage = ordered.minBy { abs(anchors.heightFor(it).value - startHeight) }
    val reference = if (abs(anchors.heightFor(currentStage).value - startHeight) <=
        abs(anchors.heightFor(nearestStage).value - startHeight)) currentStage else nearestStage
    val currentIndex = reference.ordinal
    val movingUp = delta > 0f
    val adjacentIndex = (currentIndex + if (movingUp) 1 else -1).coerceIn(ordered.indices)
    val adjacentStage = ordered[adjacentIndex]
    val adjacentHeight = anchors.heightFor(adjacentStage).value
    val travelled = abs(releasedHeight - startHeight)
    val distanceToAdjacent = abs(adjacentHeight - startHeight)
    val crossedThreshold = distanceToAdjacent > 0f &&
        travelled >= distanceToAdjacent * positionalThreshold
    val matchingFlick = if (movingUp) {
        velocityY <= -velocityThreshold
    } else {
        velocityY >= velocityThreshold
    }

    return if (crossedThreshold || matchingFlick) adjacentStage else reference
}

/**
 * Maps raw drag distance beyond an anchor into an asymptotic elastic range. The sheet still reacts
 * immediately, but additional movement yields progressively less height before springing back.
 */
internal fun applyDrawerRubberBand(
    rawHeight: Float,
    minimum: Float,
    maximum: Float,
    maxStretch: Float
): Float {
    if (rawHeight in minimum..maximum) return rawHeight
    val safeStretch = maxStretch.coerceAtLeast(1f)
    return if (rawHeight < minimum) {
        val overshoot = minimum - rawHeight
        minimum - safeStretch * (1f - exp(-overshoot / safeStretch))
    } else {
        val overshoot = rawHeight - maximum
        maximum + safeStretch * (1f - exp(-overshoot / safeStretch))
    }
}

/**
 * Shared three-stage Liquid Glass drawer.
 *
 * A zero-height probe measures each stage at the final sheet width. Those measurements drive the
 * magnetic anchors and are refreshed whenever search results, lists, or route state change.
 */
@Composable
fun ThreeStageMapDrawer(
    stage: MapDrawerStage,
    onStageChange: (MapDrawerStage) -> Unit,
    topChromeHeight: Dp,
    modifier: Modifier = Modifier,
    horizontalMargin: Dp = DrawerHorizontalMargin,
    minMapVisibilityFraction: Float = 0f,
    onHeightChanged: (Int) -> Unit = {},
    content: @Composable ColumnScope.(MapDrawerStage) -> Unit
) {
    val bottomReservation = ScreenInsets.bottomBarHeight
    val isLiquidGlass = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val animationScope = rememberCoroutineScope()
    val latestOnHeightChanged by rememberUpdatedState(onHeightChanged)
    val latestOnStageChange by rememberUpdatedState(onStageChange)
    val animationsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val dragVelocityThresholdPx = with(density) { DrawerDragVelocityThreshold.toPx() }
    val rubberBandStretchDp = DrawerRubberBandMaxStretch.value

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val sheetWidth = (maxWidth - horizontalMargin * 2f)
            .coerceAtMost(DrawerMaxWidth)
            .coerceAtLeast(1.dp)
        val maxAnchor = (maxHeight - topChromeHeight - DrawerTopGap)
            .coerceAtLeast(bottomReservation + DrawerHandleHeight + 1.dp)
        val maxSurface = (maxAnchor - bottomReservation)
            .coerceAtLeast(DrawerHandleHeight + 1.dp)
        val maxContentHeight = (maxSurface - DrawerHandleHeight)
            .coerceAtLeast(1.dp)

        var measuredHeights by remember { mutableStateOf<DrawerContentHeights?>(null) }
        val anchors = measuredHeights?.let {
            calculateThreeStageDrawerAnchors(
                viewportHeight = maxHeight,
                topChromeHeight = topChromeHeight,
                bottomReservation = bottomReservation,
                contentHeights = it,
                minMapVisibilityFraction = minMapVisibilityFraction
            )
        }

        DrawerStageHeightProbe(
            width = sheetWidth,
            maxContentHeight = maxContentHeight,
            content = content,
            onMeasured = { next ->
                if (next != measuredHeights) measuredHeights = next
            }
        )

        val drawerHeight = remember { Animatable(0f) }
        var hasInitialAnchor by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var releaseId by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var dragHeight by remember { mutableStateOf<Float?>(null) }
        var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        // Height changes every frame. Recompose the panel only at stage boundaries.
        val visibleStage by remember(stage, anchors) {
            derivedStateOf {
                val height = dragHeight ?: drawerHeight.value
                when {
                    anchors == null -> stage
                    height >= (anchors.halfExpanded.value + anchors.expanded.value) / 2f ->
                        MapDrawerStage.EXPANDED
                    height >= (anchors.collapsed.value + anchors.halfExpanded.value) / 2f ->
                        MapDrawerStage.HALF_EXPANDED
                    else -> MapDrawerStage.COLLAPSED
                }
            }
        }
        val scrollState = rememberScrollState()

        LaunchedEffect(visibleStage) {
            scrollState.scrollTo(0)
        }

        // One writer for both programmatic changes and release springs. An interrupted
        // gesture owns dragHeight until it ends, even across press/release in one frame.
        LaunchedEffect(stage, anchors, isDragging, releaseId) {
            val targetAnchors = anchors ?: return@LaunchedEffect
            if (isDragging) return@LaunchedEffect
            dragHeight?.let { released ->
                drawerHeight.snapTo(released)
                if (isDragging) return@LaunchedEffect
                dragHeight = null
            }
            val target = targetAnchors.heightFor(stage).value
            if (!hasInitialAnchor) {
                drawerHeight.snapTo(target)
                hasInitialAnchor = true
            } else if (animationsEnabled) {
                drawerHeight.animateTo(
                    targetValue = target,
                    animationSpec = DrawerSnapSpringSpec
                )
            } else {
                drawerHeight.snapTo(target)
            }
        }

        fun changeStage(next: MapDrawerStage) {
            if (next == stage) return
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnStageChange(next)
        }

        fun cycleStage() {
            changeStage(when (stage) {
                MapDrawerStage.COLLAPSED -> MapDrawerStage.HALF_EXPANDED
                MapDrawerStage.HALF_EXPANDED -> MapDrawerStage.EXPANDED
                MapDrawerStage.EXPANDED -> MapDrawerStage.HALF_EXPANDED
            })
        }

        fun releaseDrag() {
            isDragging = false
            releaseId++
        }

        var nestedGestureStartHeight by remember { mutableStateOf<Float?>(null) }
        var nestedSettleJob by remember { mutableStateOf<Job?>(null) }
        var nestedTouchDown by remember { mutableStateOf(false) }
        fun finishNested(velocityY: Float) {
            val currentAnchors = anchors ?: return
            val startHeight = nestedGestureStartHeight ?: return
            val releasedHeight = dragHeight ?: return
            nestedGestureStartHeight = null
            releaseDrag()
            changeStage(resolveDrawerStageAfterDrag(
                currentStage = stage,
                startHeight = startHeight,
                releasedHeight = releasedHeight,
                velocityY = velocityY,
                anchors = currentAnchors,
                velocityThreshold = dragVelocityThresholdPx
            ))
        }

        fun scheduleNestedSettle() {
            nestedSettleJob?.cancel()
            if (nestedTouchDown || nestedGestureStartHeight == null) return
            nestedSettleJob = animationScope.launch {
                delay(120)
                finishNested(0f)
            }
        }

        DisposableEffect(anchors, stage) {
            onDispose {
                nestedSettleJob?.cancel()
                if (nestedGestureStartHeight != null) {
                    nestedGestureStartHeight = null
                    releaseDrag()
                }
            }
        }
        val nestedScrollConnection = remember(
            anchors,
            stage,
            dragVelocityThresholdPx,
            rubberBandStretchDp
        ) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    val currentAnchors = anchors ?: return Offset.Zero
                    if (
                        source != NestedScrollSource.UserInput ||
                        available.y == 0f ||
                        (isDragging && nestedGestureStartHeight == null)
                    ) {
                        return Offset.Zero
                    }

                    if (nestedGestureStartHeight == null) {
                        nestedGestureStartHeight = dragHeight ?: drawerHeight.value
                    }
                    isDragging = true
                    val currentHeight = dragHeight ?: drawerHeight.value
                    dragHeight = applyDrawerRubberBand(
                        rawHeight = currentHeight - available.y / density.density,
                        minimum = currentAnchors.collapsed.value,
                        maximum = currentAnchors.expanded.value,
                        maxStretch = rubberBandStretchDp
                    )
                    scheduleNestedSettle()
                    return Offset(0f, available.y)
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity
                ): Velocity {
                    if (nestedTouchDown) return Velocity.Zero
                    nestedSettleJob?.cancel()
                    finishNested(available.y)
                    return Velocity.Zero
                }
            }
        }

        val handleWidth by androidx.compose.animation.core.animateFloatAsState(
            targetValue = when {
                isDragging -> 58f
                visibleStage == MapDrawerStage.EXPANDED -> 48f
                visibleStage == MapDrawerStage.HALF_EXPANDED -> 42f
                else -> 36f
            },
            animationSpec = androidx.compose.animation.core.tween(155),
            label = "drawerGrip"
        )
        val handleModifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { handleCoordinates = it }
            .pointerInput(anchors, stage) {
                val currentAnchors = anchors ?: return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    nestedSettleJob?.cancel()
                    nestedGestureStartHeight = null
                    val downRootY = handleCoordinates?.localToRoot(down.position)?.y ?: down.position.y
                    val startHeight = dragHeight ?: drawerHeight.value
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, Offset(0f, downRootY))
                    var moved = false
                    down.consume()
                    dragHeight = startHeight
                    isDragging = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            if (!change.pressed) {
                                if (!moved) {
                                    cycleStage()
                                } else {
                                    changeStage(resolveDrawerStageAfterDrag(
                                        currentStage = stage,
                                        startHeight = startHeight,
                                        releasedHeight = dragHeight ?: startHeight,
                                        velocityY = velocityTracker.calculateVelocity().y,
                                        anchors = currentAnchors,
                                        velocityThreshold = dragVelocityThresholdPx
                                    ))
                                }
                                change.consume()
                                break
                            }

                            val rootY = handleCoordinates?.localToRoot(change.position)?.y
                                ?: change.position.y
                            velocityTracker.addPosition(change.uptimeMillis, Offset(0f, rootY))
                            val travel = rootY - downRootY
                            if (!moved && abs(travel) < viewConfiguration.touchSlop) continue
                            moved = true
                            // Use total travel so reversing an overstretch retraces the same curve.
                            dragHeight = applyDrawerRubberBand(
                                rawHeight = startHeight - travel / density.density,
                                minimum = currentAnchors.collapsed.value,
                                maximum = currentAnchors.expanded.value,
                                maxStretch = rubberBandStretchDp
                            )
                            change.consume()
                        }
                    } finally {
                        // Pointer cancellation, resize and multi-touch must also release ownership.
                        releaseDrag()
                    }
                }
            }
            .semantics {
                role = Role.Button
                stateDescription = when (stage) {
                    MapDrawerStage.COLLAPSED -> "已收起"
                    MapDrawerStage.HALF_EXPANDED -> "半展开"
                    MapDrawerStage.EXPANDED -> "已展开"
                }
                if (stage != MapDrawerStage.EXPANDED) expand {
                    changeStage(if (stage == MapDrawerStage.COLLAPSED) MapDrawerStage.HALF_EXPANDED else MapDrawerStage.EXPANDED)
                    true
                }
                if (stage != MapDrawerStage.COLLAPSED) collapse {
                    changeStage(if (stage == MapDrawerStage.EXPANDED) MapDrawerStage.HALF_EXPANDED else MapDrawerStage.COLLAPSED)
                    true
                }
                contentDescription = when (stage) {
                    MapDrawerStage.COLLAPSED -> "展开面板"
                    MapDrawerStage.HALF_EXPANDED -> "展开更多内容"
                    MapDrawerStage.EXPANDED -> "收起面板"
                }
                onClick(label = "切换面板档位") {
                    cycleStage()
                    true
                }
            }

        Box(
            modifier = Modifier
                .widthIn(max = DrawerMaxWidth + horizontalMargin * 2f)
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .drawerHeight { (dragHeight ?: drawerHeight.value).dp }
                .alpha(if (measuredHeights == null) 0f else 1f)
                .onSizeChanged { size ->
                    latestOnHeightChanged(size.height)
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawerHeight {
                        ((dragHeight ?: drawerHeight.value).dp - bottomReservation)
                            .coerceAtLeast(DrawerHandleHeight)
                    }
                    .offset(y = -bottomReservation)
                    .liquidGlass(
                        isLiquidGlass = isLiquidGlass,
                        shape = AppShapes.sheet,
                        elevation = 8.dp,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tintAlpha = 0.66f
                    )
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = handleModifier.height(DrawerHandleHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = handleWidth.dp, max = handleWidth.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                // Observe without consuming. A pause with a finger still down is
                                // not a release; the timeout is only a fallback for missing flings.
                                .pointerInput(anchors, stage) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        nestedTouchDown = true
                                        nestedSettleJob?.cancel()
                                        try {
                                            do {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                            } while (event.changes.any { it.pressed })
                                        } finally {
                                            nestedTouchDown = false
                                            scheduleNestedSettle()
                                        }
                                    }
                                }
                                .nestedScroll(nestedScrollConnection)
                                .verticalScroll(scrollState)
                        ) {
                            content(visibleStage)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Measures stage content without taking layout space. The probe is width-constrained exactly like
 * the visible sheet, while height is capped at the largest reachable content area.
 */
@Composable
private fun DrawerStageHeightProbe(
    width: Dp,
    maxContentHeight: Dp,
    content: @Composable ColumnScope.(MapDrawerStage) -> Unit,
    onMeasured: (DrawerContentHeights) -> Unit
) {
    val density = LocalDensity.current
    val latestOnMeasured by rememberUpdatedState(onMeasured)
    val widthPx = with(density) { width.roundToPx().coerceAtLeast(1) }
    val maxHeightPx = with(density) { maxContentHeight.roundToPx().coerceAtLeast(1) }

    SubcomposeLayout(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.dp)
    ) { constraints ->
        val constraintsWidth = widthPx.coerceAtMost(constraints.maxWidth.coerceAtLeast(1))
        val childConstraints = Constraints(maxWidth = constraintsWidth, maxHeight = maxHeightPx)
        val measuredPx = MapDrawerStage.entries.associateWith { stage ->
            val measurables = subcompose(stage) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics { }
                ) {
                    content(stage)
                }
            }
            measurables.maxOfOrNull { it.measure(childConstraints).height } ?: 0
        }
        val next = with(density) {
            DrawerContentHeights(
                collapsed = measuredPx.getValue(MapDrawerStage.COLLAPSED).toDp(),
                halfExpanded = measuredPx.getValue(MapDrawerStage.HALF_EXPANDED).toDp(),
                expanded = measuredPx.getValue(MapDrawerStage.EXPANDED).toDp()
            )
        }
        if (next.collapsed.value > 0f || next.halfExpanded.value > 0f || next.expanded.value > 0f) {
            latestOnMeasured(next)
        }
        layout(constraints.maxWidth, 0) {}
    }
}

private fun Modifier.drawerHeight(height: () -> Dp): Modifier = layout { measurable, constraints ->
    val px = height().roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val child = measurable.measure(constraints.copy(minHeight = px, maxHeight = px))
    layout(child.width, child.height) { child.placeRelative(0, 0) }
}
