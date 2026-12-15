package com.mockrun.app.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.mockrun.app.core.designsystem.AppAppearancePreferences
import com.mockrun.app.core.designsystem.AppShapes
import com.mockrun.app.core.designsystem.BottomBarMetrics
import com.mockrun.app.core.designsystem.GlassCapabilities
import com.mockrun.app.core.designsystem.LiquidGlassDefaults
import com.mockrun.app.core.designsystem.LocalGlassBackdrop
import com.mockrun.app.core.designsystem.LocalIsDarkTheme
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import androidx.compose.foundation.border
import com.mockrun.app.core.designsystem.MotionTokens
import com.mockrun.app.core.designsystem.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign

internal val DockBodyMaxTravel = 10.dp

data class FloatingTabItem(
    val route: String,
    val title: String,
    val icon: ImageVector
)

@Composable
fun AndroidFloatingBottomBar(
    modifier: Modifier = Modifier,
    tabs: List<FloatingTabItem>,
    currentPosition: Float,
    backdrop: com.kyant.backdrop.Backdrop? = LocalGlassBackdrop.current,
    onDockFocusChanged: (Boolean) -> Unit = {},
    onTabSelected: (Int) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val tabCount = tabs.size.coerceAtLeast(1)
    val liquidGlass = LocalLiquidGlassEnabled.current
    val latestOnTabSelected by rememberUpdatedState(onTabSelected)
    if (tabs.isEmpty()) return
    val latestSelected by rememberUpdatedState(currentPosition.roundToInt().coerceIn(0, tabCount - 1))
    val hapticFeedback = LocalHapticFeedback.current

    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    val detailed = liquidGlass && AppAppearancePreferences.detailedGlass.value
    val backdropPlan = dockBackdropPlan(
        glassEnabled = liquidGlass,
        detailed = detailed,
        hasBackdrop = backdrop != null,
        supportsBlur = GlassCapabilities.supportsBackdropBlur,
        supportsRefraction = GlassCapabilities.supportsRefraction,
        gestureActive = isPressed || isDragging
    )
    val glassChrome = backdropPlan.blurChrome
    var releaseId by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var previewIndex by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var touchPosition by remember { mutableStateOf(Offset.Zero) }
    var dragPosition by remember(tabCount) { mutableFloatStateOf(0f) }
    var releasedPosition by remember(tabCount) { mutableFloatStateOf(Float.NaN) }
    var heldDockOffset by remember { mutableFloatStateOf(0f) }
    var releasedDockOffset by remember { mutableFloatStateOf(Float.NaN) }
    var bodyReleaseVelocity by remember { mutableFloatStateOf(0f) }
    val dockOffset = remember { Animatable(0f) }
    var dragSample by remember { mutableStateOf<DockDragSample?>(null) }
    val pull = remember { Animatable(0f) }
    val indicatorPosition = remember(tabCount) {
        Animatable(currentPosition.coerceIn(0f, (tabCount - 1).toFloat()))
    }
    val animatorsEnabled = ValueAnimator.areAnimatorsEnabled()
    val density = LocalDensity.current
    val bodyTravelPx = with(density) {
        minOf(DockBodyMaxTravel, BottomBarMetrics.barHorizontalMargin - 2.dp).toPx()
    }
    val tabGutterPx = with(density) { 5.dp.toPx() }
    val tabTopInsetPx = with(density) { 3.dp.toPx() }
    val pressProgress = animateFloatAsState(
        targetValue = if ((isPressed || isDragging) && animatorsEnabled) 1f else 0f,
        animationSpec = MotionTokens.DockJellySpringSpec,
        label = "dockJellyProgress"
    )
    LaunchedEffect(animatorsEnabled) {
        if (!animatorsEnabled) {
            pull.snapTo(0f)
            return@LaunchedEffect
        }
        // Only the shared shape relaxes on idle. Neither drag position chases a spring.
        snapshotFlow { dragSample }.collectLatest { sample ->
            if (sample != null) {
                pull.snapTo(sample.pull)
                delay(58)
            }
            pull.animateTo(0f, MotionTokens.DockJellySpringSpec)
        }
    }
    val pressedLensEffects = remember {
        val effects: BackdropEffectScope.() -> Unit = {
            vibrancy()
            // Retain soft detail in the lens instead of revealing a suddenly crisp patch.
            blur(6.dp.toPx())
            // Use the original full-strength lens during the gesture without
            // rebuilding the shader for every new pointer position.
            lens(
                refractionHeight = 22.dp.toPx(),
                refractionAmount = 30.dp.toPx(),
                depthEffect = true,
                chromaticAberration = isDragging
            )
        }
        effects
    }

    val highlighted = if (previewIndex >= 0) previewIndex else latestSelected
    fun displayedPosition() = when {
        isDragging -> dragPosition
        !releasedPosition.isNaN() -> releasedPosition
        else -> indicatorPosition.value
    }
    fun displayedDockOffset(): Float = when {
        !animatorsEnabled -> 0f
        isPressed -> heldDockOffset
        !releasedDockOffset.isNaN() -> releasedDockOffset
        else -> dockOffset.value
    }.coerceIn(-bodyTravelPx, bodyTravelPx)
    fun dockScale(width: Float): DockBodyShape = if (animatorsEnabled) {
        dockBodyShape(width, bodyTravelPx, displayedDockOffset(), pressProgress.value, pull.value)
    } else DockBodyShape(1f, 1f)
    val bodyMotion: GraphicsLayerScope.() -> Unit = {
        val shape = dockScale(size.width)
        translationX = displayedDockOffset()
        translationY = if (animatorsEnabled) 1.1.dp.toPx() * pressProgress.value.coerceIn(-0.15f, 1f) else 0f
        scaleX = shape.width
        scaleY = shape.height
    }
    LaunchedEffect(isPressed, releaseId, animatorsEnabled, bodyTravelPx) {
        if (isPressed) return@LaunchedEffect
        if (!releasedDockOffset.isNaN()) {
            dockOffset.snapTo(releasedDockOffset)
            if (isPressed) return@LaunchedEffect
            releasedDockOffset = Float.NaN
        }
        if (animatorsEnabled) dockOffset.animateTo(
            targetValue = 0f,
            animationSpec = MotionTokens.DockReleaseSpringSpec,
            initialVelocity = dockBodyReleaseVelocity(bodyReleaseVelocity, bodyTravelPx)
        ) else dockOffset.snapTo(0f)
    }

    LaunchedEffect(if (isDragging) -1 else highlighted, isPressed, tabCount, releaseId, animatorsEnabled) {
        if (isDragging) return@LaunchedEffect
        if (!releasedPosition.isNaN()) {
            indicatorPosition.snapTo(releasedPosition)
            if (isDragging) return@LaunchedEffect
            releasedPosition = Float.NaN
        }
        val target = highlighted.toFloat()
        if (!animatorsEnabled) indicatorPosition.snapTo(target)
        else indicatorPosition.animateTo(target,
            if (isPressed) MotionTokens.DockTouchDownSpringSpec else MotionTokens.DockSnapSpringSpec
        )
    }

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = BottomBarMetrics.barHorizontalMargin, vertical = BottomBarMetrics.barVerticalMargin)
            .widthIn(max = BottomBarMetrics.barMaxWidth)
            .fillMaxWidth()
            .height(BottomBarMetrics.barHeight)
            // Hit testing belongs to the stable parent; the entire visual group below moves.
            .pointerInput(tabCount, animatorsEnabled, bodyTravelPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    val fullWidth = size.width.toFloat()
                    val slotWidth = ((fullWidth - 2f * tabGutterPx) / tabCount).coerceAtLeast(1f)
                    fun localX(x: Float): Float =
                        dockPointerInBody(x, fullWidth, displayedDockOffset(), dockScale(fullWidth).width) - tabGutterPx
                    fun fingerSlot(x: Float): Float = localX(x) / slotWidth - 0.5f

                    heldDockOffset = displayedDockOffset()
                    val startSlot = fingerSlot(down.position.x)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var releaseVelocity = 0f
                    var previousX = down.position.x
                    var previousSlot = startSlot
                    var previousTime = down.uptimeMillis
                    var lastHorizontalMove = down.uptimeMillis
                    val slop = viewConfiguration.touchSlop
                    val cancelMargin = slop * 2f
                    down.consume()
                    isPressed = true
                    previewIndex = targetIndexForIndicatorPosition(startSlot, tabCount)
                    touchPosition = Offset(localX(down.position.x), down.position.y - tabTopInsetPx)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val p = change.position
                            val total = p - down.position
                            val cancelled = change.isConsumed || event.changes.size > 1 ||
                                p.y < -cancelMargin || p.y > size.height + cancelMargin ||
                                p.x < -cancelMargin || p.x > size.width + cancelMargin
                            change.consume()
                            if (cancelled) break
                            tracker.addPosition(change.uptimeMillis, p)
                            if (!isDragging && maxOf(abs(total.x), abs(total.y)) > slop) {
                                if (abs(total.y) >= abs(total.x)) break
                                dragPosition = displayedPosition().coerceIn(0f, (tabCount - 1).toFloat())
                                previousX = down.position.x + total.x.sign * slop
                                previousSlot = fingerSlot(previousX)
                                isDragging = true
                            }
                            if (isDragging) {
                                val dx = p.x - previousX
                                if (dx != 0f) {
                                    if (animatorsEnabled) {
                                        heldDockOffset = dockBodyFollow(heldDockOffset, dx, bodyTravelPx)
                                        val elapsed = (change.uptimeMillis - previousTime).coerceAtLeast(8L)
                                        dragSample = DockDragSample(change.uptimeMillis, dockPull(dx * 1_000f / elapsed / slotWidth))
                                    }
                                    val slot = fingerSlot(p.x)
                                    dragPosition = dockFollowPosition(dragPosition, previousSlot, slot, tabCount)
                                    previousSlot = slot
                                    previousX = p.x
                                    previousTime = change.uptimeMillis
                                    lastHorizontalMove = change.uptimeMillis
                                }
                                val next = dockPreviewIndex(fingerSlot(p.x), previewIndex, tabCount)
                                if (previewIndex != next) {
                                    previewIndex = next
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            touchPosition = Offset(localX(p.x), p.y - tabTopInsetPx)
                            if (!change.pressed) {
                                if (isDragging && change.uptimeMillis - lastHorizontalMove <= 85L) {
                                    releaseVelocity = tracker.calculateVelocity().x
                                }
                                if (previewIndex != latestSelected) latestOnTabSelected(previewIndex)
                                break
                            }
                        }
                    } finally {
                        if (isDragging) releasedPosition = dragPosition
                        releasedDockOffset = heldDockOffset
                        bodyReleaseVelocity = releaseVelocity
                        dragSample = null
                        isPressed = false
                        isDragging = false
                        previewIndex = -1
                        releaseId++
                    }
                }
            }
            .graphicsLayer(bodyMotion)
            .testTag("dock-visual-group")
    ) {
        // Always retain detailed-mode chrome blur. During a gesture the lens
        // samples the same raw page as its sibling, never the blurred chrome.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassChrome) Modifier.testTag("dock-blurred-chrome") else Modifier)
                .liquidGlass(
                isLiquidGlass = glassChrome,
                shape = AppShapes.bar,
                elevation = if (glassChrome) 20.dp else 4.dp,
                containerColor = when {
                    glassChrome -> scheme.surface
                    liquidGlass -> scheme.surface.copy(alpha = if (isDark) 0.86f else 0.90f)
                    else -> scheme.surfaceContainerLowest
                },
                backdrop = backdrop,
                borderWidth = 0.75.dp,
                refractionHeight = 0.dp,
                refractionAmount = 0.dp,
                tintAlpha = if (isDark) 0.52f else 0.62f
            )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 3.dp)
                .drawWithCache {
                    val radius = size.minDimension * 1.25f
                    val glow = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.15f), Color.Transparent),
                        center = Offset.Zero, radius = radius
                    )
                    onDrawWithContent {
                        val strength = pressProgress.value
                        if (strength > 0.01f) {
                            translate(touchPosition.x, touchPosition.y) {
                                drawCircle(glow, radius, Offset.Zero, alpha = strength.coerceIn(0f, 1f),
                                    blendMode = BlendMode.Plus)
                            }
                        }
                        drawContent()
                    }
                }
        ) {
            val tabWidth = maxWidth / tabCount
            val tabWidthPx = with(LocalDensity.current) { tabWidth.toPx() }
            val selectedIndex = currentPosition
                .roundToInt()
                .coerceIn(0, tabCount - 1)
            val indicatorMotion: GraphicsLayerScope.() -> Unit = {
                translationX = tabWidthPx * displayedPosition().coerceIn(0f, (tabCount - 1).toFloat())
            }
            val indicatorModifier = Modifier
                .width(tabWidth)
                .fillMaxHeight()
                .padding(horizontal = 5.dp, vertical = 3.dp)
                .then(
                    if (backdropPlan.refractLens && backdrop != null) {
                        Modifier.testTag("dock-pressed-refraction").drawBackdrop(
                            backdrop = backdrop,
                            shape = { AppShapes.pill },
                            samplingScale = LiquidGlassDefaults.BackdropSamplingScale,
                            effects = pressedLensEffects,
                            highlight = {
                                Highlight.Default.copy(
                                    width = 0.7.dp,
                                    blurRadius = 0.35.dp,
                                    alpha = 0.58f + 0.40f * pressProgress.value
                                )
                            },
                            shadow = null,
                            layerBlock = indicatorMotion,
                            onDrawSurface = {
                                val press = if (animatorsEnabled) pressProgress.value else 1f
                                drawRect(scheme.primary.copy(alpha = if (isDark) 0.15f + 0.07f * press else 0.095f + 0.055f * press))
                                drawRect(Color.White.copy(alpha = 0.035f + 0.045f * press))
                            }
                        )
                    } else {
                        Modifier.graphicsLayer(indicatorMotion)
                            .clip(AppShapes.pill)
                            .background(if (detailed) scheme.primary.copy(alpha = if (isDark) 0.19f else 0.12f)
                                else scheme.onSurface.copy(alpha = 0.07f))
                            .then(if (detailed) Modifier
                                .background(Brush.verticalGradient(listOf(
                                    Color.White.copy(alpha = if (isDark) 0.10f else 0.30f),
                                    Color.Transparent
                                )))
                                .border(0.65.dp, Color.White.copy(alpha = if (isDark) 0.16f else 0.54f), AppShapes.pill)
                                else Modifier)
                    }
                )

            Box(modifier = indicatorModifier.testTag("dock-moving-lens"))

            Row(
                modifier = Modifier.fillMaxSize()
                    .onFocusChanged { onDockFocusChanged(it.hasFocus) }
                    .focusGroup()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tabs.forEachIndexed { index, tab ->
                    DockItem(
                        modifier = Modifier.weight(1f), tab = tab,
                        selected = index == selectedIndex, highlighted = index == highlighted,
                        onSelect = { if (index != selectedIndex) onTabSelected(index) }
                    )
                }
            }
        }
    }
}

internal data class DockBackdropPlan(val blurChrome: Boolean, val refractLens: Boolean)

internal fun dockBackdropPlan(
    glassEnabled: Boolean,
    detailed: Boolean,
    hasBackdrop: Boolean,
    supportsBlur: Boolean,
    supportsRefraction: Boolean,
    gestureActive: Boolean
): DockBackdropPlan {
    val blurChrome = glassEnabled && detailed && hasBackdrop && supportsBlur
    return DockBackdropPlan(
        blurChrome = blurChrome,
        refractLens = blurChrome && supportsRefraction && gestureActive
    )
}

private data class DockDragSample(val timestamp: Long, val pull: Float)

internal fun dockFollowPosition(current: Float, previousFinger: Float, finger: Float, count: Int): Float {
    if (count <= 1) return 0f
    val delta = finger - previousFinger
    val moved = current + delta
    // Close any grab offset through movement, not a timer. Correction can never
    // erase or reverse the direction of the latest finger sample.
    val correction = abs(delta) * 0.36f
    return (moved + (finger - moved).coerceIn(-correction, correction))
        .coerceIn(0f, (count - 1).toFloat())
}

internal fun dockBodyFollow(offset: Float, delta: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val current = offset.coerceIn(-limit, limit)
    if (delta == 0f) return current
    val direction = delta.sign
    val opposite = current * direction < 0f
    val travelToCenter = if (opposite) abs(current) / 0.60f else 0f
    if (abs(delta) <= travelToCenter) return current + 0.60f * delta

    val aligned = if (opposite) 0f else abs(current)
    val outbound = abs(delta) - travelToCenter
    return direction * (limit - (limit - aligned) * exp(-0.60f * outbound / limit))
}

internal fun dockPointerInBody(x: Float, width: Float, offset: Float, scaleX: Float): Float =
    (x - width / 2f - offset) / scaleX + width / 2f

internal fun dockPull(velocity: Float): Float =
    if (velocity.isFinite()) (velocity / 7f).coerceIn(-1f, 1f) else 0f

internal data class DockBodyShape(val width: Float, val height: Float)

internal fun dockBodyShape(
    barWidth: Float,
    travelLimit: Float,
    offset: Float,
    press: Float,
    pull: Float
): DockBodyShape {
    val pressure = press.coerceIn(-0.15f, 1.12f)
    val speed = abs(pull).coerceIn(0f, 1f)
    // The whole dock shares one horizontal budget for stretch and translation.
    val widthBudget = 1f + 2f * (travelLimit - abs(offset)).coerceAtLeast(0f) / barWidth.coerceAtLeast(1f)
    return DockBodyShape(
        width = minOf(widthBudget, (1f + 0.036f * pressure + 0.0135f * speed).coerceIn(0.9925f, 1.045f)),
        height = (1f - 0.086f * pressure - 0.049f * speed).coerceIn(0.865f, 1.018f)
    )
}

// Map real finger speed into the elastic motion and cap it for a single recoil.
internal fun dockBodyReleaseVelocity(velocity: Float, travelLimit: Float): Float =
    if (velocity.isFinite() && travelLimit > 0f) {
        (velocity * 0.6f).coerceIn(-travelLimit * 28f, travelLimit * 28f)
    } else 0f

internal fun indicatorPositionForTouch(
    xPx: Float,
    tabWidthPx: Float,
    tabCount: Int
): Float {
    if (tabCount <= 1 || tabWidthPx <= 0f) return 0f
    val safeTabWidth = tabWidthPx.coerceAtLeast(1f)
    val maxPosition = (tabCount - 1).toFloat()
    return (xPx / safeTabWidth - 0.5f).coerceIn(0f, maxPosition)
}

internal fun targetIndexForIndicatorPosition(
    indicatorPosition: Float,
    tabCount: Int
): Int {
    if (tabCount <= 1) return 0
    return indicatorPosition
        .roundToInt()
        .coerceIn(0, tabCount - 1)
}

@Composable
fun AndroidFloatingBottomBar(
    modifier: Modifier = Modifier,
    tabs: List<FloatingTabItem>,
    currentRoute: String?,
    onTabSelected: (String) -> Unit
) {
    val selectedIndex = remember(currentRoute, tabs) {
        tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    }

    AndroidFloatingBottomBar(
        modifier = modifier,
        tabs = tabs,
        currentPosition = selectedIndex.toFloat(),
        onTabSelected = { targetIndex ->
            onTabSelected(tabs[targetIndex].route)
        }
    )
}

// A small dead band avoids repeated haptics when the thumb rests on a boundary.
internal fun dockPreviewIndex(position: Float, previous: Int, count: Int): Int {
    if (previous in 0 until count && abs(position - previous) < 0.56f) return previous
    return targetIndexForIndicatorPosition(position, count)
}

@Composable
private fun DockItem(
    modifier: Modifier,
    tab: FloatingTabItem,
    selected: Boolean,
    highlighted: Boolean,
    onSelect: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val contentColor = androidx.compose.animation.animateColorAsState(
        if (highlighted) scheme.primary else scheme.onSurfaceVariant,
        animationSpec = androidx.compose.animation.core.tween(115), label = "tabTint"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .then(if (focused) Modifier.border(1.dp, scheme.onSurface, CircleShape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                when (event.key) {
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar -> {
                        if (event.type == KeyEventType.KeyUp) onSelect()
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                onClick(label = "切换到${tab.title}") {
                    onSelect()
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = contentColor.value,
            modifier = Modifier.size(23.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tab.title,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.value,
            maxLines = 1
        )
    }
}
