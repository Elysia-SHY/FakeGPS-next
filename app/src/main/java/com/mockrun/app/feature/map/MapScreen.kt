package com.mockrun.app.feature.map
import androidx.compose.material3.MaterialTheme
import com.mockrun.app.core.designsystem.AppSemanticColors

import com.mockrun.app.feature.map.SearchLocationDialog
import com.mockrun.app.feature.map.RoadRouteDialog
import com.mockrun.app.feature.map.MapFloatingActions
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import com.mockrun.app.feature.route.rememberGpxPickerLauncher
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import org.osmdroid.views.overlay.Overlay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.animation.core.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mockrun.app.feature.map.tabs.LocationControlPanel
import com.mockrun.app.feature.map.tabs.RouteBottomPanel
import com.mockrun.app.feature.map.tabs.RouteConfigDialog
import com.mockrun.app.feature.map.tabs.RouteStage
import com.mockrun.app.feature.track.TrackRecordScreen
import com.mockrun.app.ui.viewmodel.TrackViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import com.mockrun.app.ui.components.PermissionGuideDialog
import com.mockrun.app.hook.HookChannelStatus
import com.mockrun.app.hook.XposedStatusHelper
import com.mockrun.app.util.Diag
import com.mockrun.app.util.HookChannelPrefs
import com.mockrun.app.util.PermissionIssueType
import com.mockrun.app.util.logFailure
import com.mockrun.app.core.designsystem.LiquidGlassDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import com.mockrun.app.core.location.AddressResolver
import com.mockrun.app.core.location.BookmarkLocationOffset
import com.mockrun.app.core.location.CoordinateConverter
import com.mockrun.app.core.location.RoadMode
import com.mockrun.app.core.location.RoadRouteResult
import com.mockrun.app.core.location.SearchResultItem
import com.mockrun.app.domain.model.WayPoint
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.MultiTargetRule
import com.mockrun.app.ui.components.AppPickerBottomSheet
import com.mockrun.app.ui.components.BookmarkBottomSheet
import com.mockrun.app.ui.components.BookmarkKind
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.sp
import com.mockrun.app.BuildConfig
import com.mockrun.app.core.designsystem.*
import com.mockrun.app.ui.viewmodel.MapViewModel
import com.mockrun.app.ui.viewmodel.SimulationViewModel
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.mockrun.app.core.data.SimParamStore
import com.mockrun.app.core.location.MotionPlan
import com.mockrun.app.core.location.Workout
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.view.MotionEvent

/** 反向地理编码尚未返回时的占位文案；收藏命名据此判断地址是否可用。 */
private const val ADDRESS_PLACEHOLDER = "正在获取当前地址..."

/** 是否已拿到精确定位权限；未授予时首屏只能停留在兜底坐标。 */
private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

/**
 * 真机定位拿不到（无权限 / 无 fix）时的兜底坐标。
 *
 * 只有在真实物理位置始终拿不到的情况下才会停留在这里；一旦定位返回，
 * 首屏相机与初始目标点会立刻切到真实位置（见 [MapScreen] 内的真实位置引导）。
 */
private val DEFAULT_FALLBACK_COORD = 39.9042 to 116.4074

/** 中央准星 Pin 块的固有高度（dp），只用于让水滴尖端对准屏幕中心。 */
private val CENTER_PIN_BLOCK_HEIGHT = 83.dp

/** Pin 尖端相对 Pin 块中心的固定偏移，与抽屉高度完全无关。 */
private val PIN_TIP_BELOW_BLOCK_CENTER = CENTER_PIN_BLOCK_HEIGHT / 2 - 8.dp

private val CROSSHAIR_FADE_BAND = 48.dp

/**
 * Crosshair opacity is derived only from whether the drawer has reached the screen centre. The
 * crosshair position never reads drawer height, so dragging the sheet cannot push it toward the
 * status bar.
 */
internal fun crosshairAlphaForDrawer(
    containerHeightPx: Int,
    panelHeightPx: Int,
    fadeBandPx: Int
): Float {
    if (containerHeightPx <= 0 || panelHeightPx <= 0) return 1f
    val drawerTop = containerHeightPx - panelHeightPx
    val center = containerHeightPx / 2f
    val halfBand = fadeBandPx.coerceAtLeast(1) / 2f
    return ((drawerTop - center + halfBand) / (halfBand * 2f)).coerceIn(0f, 1f)
}

/**
 * 右列悬浮控件（缩放胶囊 + 物理定位 FAB）的几何常量，与实现逐条对齐：
 * - 54dp / 12dp 来自 MapFloatingActions（MapFloatingActions.kt:54「全览路线」FAB、
 *   :80「真机物理定位」FAB，以及它自己 Column 的 spacedBy(12.dp)）。
 *   ROUTE 且航点 >= 2 时两个圆同时在列里，所以那一档 FAB 块高 = 54 + 12 + 54 = 120dp。
 * - 缩放控件固定为 176dp，绝不随抽屉高度压缩。
 * - 56dp 是顶部图标簇高度，用于推出右列顶边不得越过的限制线。
 */
private val RIGHT_FAB_SIZE = 54.dp
private val RIGHT_FAB_GAP = 12.dp
private val RIGHT_FAB_BLOCK_ROUTE = RIGHT_FAB_SIZE * 2 + RIGHT_FAB_GAP
/** 控件列底边与抽屉顶边之间的呼吸距离。 */
private val RIGHT_PANEL_GAP = 12.dp
/**
 * 顶部图标簇的高度：地址条右侧「底图 / 收藏 / 更多」三个 48dp IconButton，
 * 外加那层 Row 的上下各 4dp 内边距（MapScreen.kt:855）= 56dp；
 * 实测占据 y ∈ [statusBarTop + 4, statusBarTop + 60]。
 */
private val TOP_ICON_ROW_HEIGHT = 56.dp
/** 控件列顶边与顶部图标簇之间的呼吸距离。 */
private val TOP_MARGIN = 12.dp

private data class RightControlsVisibility(
    val zoom: Boolean,
    val actions: Boolean
)

/**
 * 应用分流胶囊行（「全局通用」+ 各应用分流 +「添加分流」）的固有高度 [估算]：
 * 胶囊 48dp + LazyRow 上下各 4dp 内边距 = 56dp（顶部 Column 的第二行，仅定位页有）。
 * 与 TOP_ICON_ROW_HEIGHT 一样，只用于 onGloballyPositioned 首次回填之前的那一帧。
 */
private val TOP_CAPSULE_ROW_HEIGHT = 56.dp

enum class MapTab {
    LOCATION,
    ROUTE
}

internal enum class MapOverlayMode {
    SINGLE_LOCATION,
    ROUTE
}

internal fun overlayModeFor(tab: MapTab): MapOverlayMode = when (tab) {
    MapTab.LOCATION -> MapOverlayMode.SINGLE_LOCATION
    MapTab.ROUTE -> MapOverlayMode.ROUTE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    mapViewModel: MapViewModel,
    simulationViewModel: SimulationViewModel,
    initialTab: MapTab = MapTab.LOCATION,
    sharedMapBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    isTablet: Boolean = false,
    // 保留参数以兼容 AppNavigation 的调用点（navBar + 94 的旧硬编码值）。
    // 页内所有底部安全区已改由 ScreenInsets 实时推导，此值不再参与布局。
    @Suppress("UNUSED_PARAMETER")
    bottomBarPadding: Dp = 76.dp,
    onNavigateToLibrary: () -> Unit = {},
    isTrackEntryVisible: () -> Boolean = { true },
    onRestoreDraft: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val pageActive = rememberTabVisibility()
    val activeMapTab = initialTab
    val routeFraction = animateFloatAsState(
        if (initialTab == MapTab.ROUTE) 1f else 0f,
        animationSpec = tween(260, easing = com.mockrun.app.core.designsystem.MotionTokens.EaseOutStrong), label = "mapTab"
    )
    val overlayCache = remember { MapOverlayCache() }

    var routeStage by remember { mutableStateOf(RouteStage.SELECTING) }
    // 模拟参数设置页的全部配置都跨会话保留：配速 / 运行方式落 SimParamStore，
    // 步频模式 / 自定义步频 / 步频仿真开关落 CadencePrefs（引擎启动时已读回 sensorState）。
    var workout by remember { mutableStateOf(Workout.load(context)) }
    var showWorkout by remember { mutableStateOf(false) }
    var areaCenter by remember { mutableStateOf<WayPoint?>(null) }
    val areaPrefs = remember { com.mockrun.app.core.location.RouteHealth.options(context) }
    var autoTrack by remember { mutableStateOf(areaPrefs.getBoolean("auto_track", false)) }
    var suggested by remember { mutableStateOf<Route?>(null) }
    var motionPlan by remember { mutableStateOf(MotionPlan.load(context)) }
    var selectedSpeed by remember { mutableFloatStateOf(SimParamStore.loadSpeedKmh(context)) }
    // 未保存的手绘路线也需要独立保存运行方式，不能只依赖已保存路线的 mode。
    var draftRouteMode by remember {
        mutableStateOf(SimParamStore.loadRouteMode(context))
    }
    var center by remember { mutableStateOf(false) }
    var showRouteConfigDialog by remember { mutableStateOf(false) }

    val drawnWaypoints by mapViewModel.drawnWaypoints.collectAsState()
    val simState by simulationViewModel.state.collectAsState()
    val joystickLocation by simulationViewModel.joystickLocation.collectAsState()
    // 收藏夹：定位标签读地点收藏，路线标签读航线收藏
    val bookmarkedLocations by mapViewModel.bookmarkedLocations.collectAsState()
    val savedTracks by mapViewModel.savedTracks.collectAsState()
    val selectedRoute by mapViewModel.selectedRoute.collectAsState()

    // 选中**已保存**路线时同步草稿模式；否则加载后直接保存会把原模式改回单程。
    // 手绘新路线（id == 0）不能覆盖草稿模式：它默认是单程，会把参数页持久化下来的
    // 运行方式冲掉，用户重启后看到「折返」变回「单程」。
    LaunchedEffect(selectedRoute?.id, selectedRoute?.mode) {
        val route = selectedRoute ?: return@LaunchedEffect
        if (route.id > 0L) {
            draftRouteMode = route.mode
        }
    }

    // 运行方式任何一次变化（对话框调整 / 选中已保存路线）都实时落盘，
    // 保证下次冷启动恢复的是用户最后一次实际使用的参数。
    LaunchedEffect(draftRouteMode) {
        SimParamStore.saveRouteMode(context, draftRouteMode)
    }

    val searchQuery by mapViewModel.searchQuery.collectAsState()
    val searchResults by mapViewModel.searchResults.collectAsState()
    val searchError by mapViewModel.searchError.collectAsState()
    val isSearching by mapViewModel.isSearching.collectAsState()

    LaunchedEffect(simState.status, drawnWaypoints) {
        if (simState.status is com.mockrun.app.domain.model.SimulationStatus.Running ||
            simState.status is com.mockrun.app.domain.model.SimulationStatus.Paused) {
            routeStage = RouteStage.RUNNING
        } else if (drawnWaypoints.size >= 2 && routeStage != RouteStage.SELECTING) {
            routeStage = RouteStage.READY
        } else if (drawnWaypoints.size < 2 && routeStage == RouteStage.READY) {
            // 航点被删到少于 2 个时必须退出 READY。
            // 原实现缺这一分支：删除正在使用的路线（RouteLibraryScreen 的书签图标
            // -> 删除当前路线）会触发 MapViewModel.clearWaypoints()，此时
            // selectedRoute 变 null、drawnWaypoints 变空，但 routeStage 仍停在 READY，
            // 于是「开启模拟」按钮保持可用。点下去会用空 waypoints 构造 Route，
            // 传给 RouteSimulator.simulateRoute 的 require(size >= 2) 抛
            // IllegalArgumentException，而它发生在 serviceScope.launch 内、
            // 无 CoroutineExceptionHandler 兜底 —— 直接崩进程。
            routeStage = RouteStage.SELECTING
        }
    }

    val isPointMockActive by simulationViewModel.isPointMockActive.collectAsState()
    val pointMockLocation by simulationViewModel.pointMockLocation.collectAsState()
    val isJoystickRunning by simulationViewModel.isJoystickActive.collectAsState()
    val selectedTargetLocation by simulationViewModel.selectedTargetLocation.collectAsState()
    val realPhysicalLocation by simulationViewModel.realPhysicalLocation.collectAsState()
    val multiTargetRules by simulationViewModel.multiTargetRules.collectAsState()
    val activeTargetKey by simulationViewModel.activeTargetKey.collectAsState()
    val isRootAvailable by simulationViewModel.isRootAvailable.collectAsState()
    val sensorState by simulationViewModel.sensorState.collectAsState()
    // v2.4.1：轨迹录制从「关于 → 路线库」提到路线面板，直接可见
    val trackViewModel: TrackViewModel = hiltViewModel()
    // rememberSaveable：横竖屏切换会重建 Activity，用 remember 会把录制页直接关掉
    var showTrackScreen by rememberSaveable { mutableStateOf(false) }

    // ---- 生效通道指示 ----
    // 地图页的「虚拟定位中」只说明应用层在模拟；hook 可能没生效（LSPosed 未激活、作用域没勾）。
    // 这里把真实通道算出来显示，避免"以为在伪造、实际是真值"。
    var lsposedAlive by remember { mutableStateOf(XposedStatusHelper.isLsposedHookReallyActive(context)) }
    val hookChannelPref = remember(isPointMockActive) { HookChannelPrefs.get(context) }
    LaunchedEffect(isPointMockActive) {
        // 只有正在模拟时才轮询：逻辑定位停止后就没人看了，不必持续 IPC。
        while (isPointMockActive) {
            lsposedAlive = XposedStatusHelper.isLsposedHookReallyActive(context)
            delay(3000)
        }
        lsposedAlive = XposedStatusHelper.isLsposedHookReallyActive(context)
    }
    val hookChannelStatus = remember(hookChannelPref, lsposedAlive, isPointMockActive) {
        HookChannelStatus.resolve(
            preference = hookChannelPref,
            isLsposedAlive = lsposedAlive,
            // 应用侧发布的"是否 active"镜像：框架活着但没拿到配置时，这里仍是 false
            hookConfigActive = com.mockrun.app.hook.HookStateBridge.isHookActive,
            isMockActive = isPointMockActive || isJoystickRunning
        )
    }
    var showMapAppPickerSheet by remember { mutableStateOf(false) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var routeNameInput by remember { mutableStateOf("") }
    var currentMapType by remember { mutableStateOf(MapSourceType.AUTONAVI_AUTO) }
    var showMapTypeMenu by remember { mutableStateOf(false) }
    var showBookmarkSheet by remember { mutableStateOf(false) }
    var bookmarkOffsetSettings by remember { mutableStateOf(BookmarkLocationOffset.load(context)) }

    val isSystemDark = isSystemInDarkTheme()
    val shouldApplyDarkMap = when (currentMapType) {
        MapSourceType.AUTONAVI_AUTO -> isSystemDark
        MapSourceType.AUTONAVI_DARK -> true
        else -> false
    }
    val coroutineScope = rememberCoroutineScope()
    var updateCenterJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var skipNextMapCenterSync by remember { mutableStateOf(false) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    // 冷启动先取一次系统缓存的真实物理位置（无权限 / 无 fix 时为 null，随后由实时定位补上）。
    val startupRealLocation = remember { CoordinateConverter.getRealDeviceLocation(context) }
    var userRealLocation by remember { mutableStateOf(startupRealLocation) }
    // 用户一旦自己拖动 / 点选地图或选过点，就不再把相机抢回真实位置。
    var hasUserTookOverCamera by remember { mutableStateOf(false) }
    var realLocationApplied by remember { mutableStateOf(false) }
    var locationAimingCoord by remember {
        mutableStateOf(
            pointMockLocation?.let { it.latitude to it.longitude }
                ?: selectedTargetLocation?.let { it.latitude to it.longitude }
                ?: startupRealLocation
                ?: DEFAULT_FALLBACK_COORD
        )
    }
    var routeAimingCoord by remember {
        mutableStateOf(
            selectedRoute?.waypoints?.firstOrNull()?.let { it.latitude to it.longitude }
                ?: startupRealLocation
                ?: DEFAULT_FALLBACK_COORD
        )
    }
    var currentZoom by remember { mutableDoubleStateOf(16.0) }

    // 中央 Pin 固定在屏幕中心；抽屉实测高度只用于计算覆盖后的淡出透明度。
    var mapBoxHeightPx by remember { mutableIntStateOf(0) }
    var locationHeight by remember { mutableIntStateOf(0) }
    var routeHeight by remember { mutableIntStateOf(0) }
    val bottomPanelHeightPx by remember {
        derivedStateOf {
            when {
                locationHeight == 0 -> routeHeight
                routeHeight == 0 -> locationHeight
                else -> (locationHeight + (routeHeight - locationHeight) * routeFraction.value).toInt()
            }
        }
    }
    // 顶部控件簇（状态栏 + 地址条 + 定位页的应用分流胶囊行）的实测高度。
    // 与 bottomPanelHeightPx 一起构成本页「地图可用区」的上下边界：
    // 右列悬浮控件的顶边限制线与底部抽屉的高度上限都由它推导。
    var primaryHeightPx by remember { mutableIntStateOf(0) }
    var topChromeHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val isLiquidGlass = LocalLiquidGlassEnabled.current
    val selectionColors = AppSelectionColors.current
    val pageBackdrop = sharedMapBackdrop ?: if (isLiquidGlass) rememberLayerBackdrop() else null

    // 顶部安全区高度（只用于 onGloballyPositioned 首次回填之前的兜底估算）。
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // 顶部控件簇的实测高度 = 状态栏 + 地址条（56dp）+ 定位页的应用分流胶囊行（56dp）。
    // 首帧还没有实测值时用常量兜底，之后完全跟随实测（旋转、平板、字体缩放都会自动跟上）。
    // 这是「地图可用区」的上边界：右列悬浮控件与底部抽屉都不许越过它。
    val topChromeFallback = statusBarTop + TOP_ICON_ROW_HEIGHT +
        (if (activeMapTab == MapTab.LOCATION) TOP_CAPSULE_ROW_HEIGHT else 0.dp)
    val topChromeHeight = if (topChromeHeightPx > 0) {
        with(density) { topChromeHeightPx.toDp() }
    } else {
        topChromeFallback
    }
    // The location drawer may expand under the secondary app-diversion capsule row, but never
    // under the primary address/tool card. Route mode has no secondary row.
    val panelTopChromeHeight = statusBarTop + if (primaryHeightPx > 0) {
        with(density) { primaryHeightPx.toDp() }
    } else TOP_ICON_ROW_HEIGHT + 8.dp

    // 右列顶边不得越过的限制线 = 顶部控件簇实测底边 + 呼吸。
    // 旧实现写死「状态栏 + 56dp 图标行 + 12dp」，漏掉了定位页第二行的应用分流胶囊行
    // （它的底边比图标行再低 56dp）：抽屉长高、右列被压缩上移时，缩放控件会被顶进
    // 胶囊行里盖住「添加分流」等入口。改为跟随实测高度后这条重叠在物理上不可能发生。
    val rightColumnTopLimit = topChromeHeight + TOP_MARGIN

    val collapsedPanelFallback = ScreenInsets.bottomBarHeight +
        if (activeMapTab == MapTab.LOCATION) 96.dp else 84.dp

    // The zoom capsule has a fixed 176dp geometry. If the drawer leaves less than that (plus the
    // FAB block and breathing room), it fades out instead of being squeezed. derivedStateOf keeps
    // the map page out of per-frame recomposition while the drawer itself is being dragged.
    val rightControlsVisibility by remember(
        activeMapTab,
        drawnWaypoints.size,
        density,
        rightColumnTopLimit
    ) {
        derivedStateOf {
            val fabBlock = if (activeMapTab == MapTab.ROUTE && drawnWaypoints.size >= 2) {
                RIGHT_FAB_BLOCK_ROUTE
            } else {
                RIGHT_FAB_SIZE
            }
            if (mapBoxHeightPx == 0 || bottomPanelHeightPx == 0) {
                RightControlsVisibility(zoom = true, actions = true)
            } else {
                with(density) {
                    val available = mapBoxHeightPx.toDp() - bottomPanelHeightPx.toDp() -
                        RIGHT_PANEL_GAP - rightColumnTopLimit
                    RightControlsVisibility(
                        zoom = available >= MapVerticalZoomControlHeight + RIGHT_FAB_GAP + fabBlock,
                        actions = available >= fabBlock
                    )
                }
            }
        }
    }

    val roadOrigin by mapViewModel.roadOrigin.collectAsState()
    val roadDestination by mapViewModel.roadDestination.collectAsState()

    var showSearchDialog by remember { mutableStateOf(false) }
    var showRoadRouteDialog by remember { mutableStateOf(false) }
    // 路线规划阶段地图单击即添加路点。
    //
    // 原实现用 isContinuousDrawMode 这个恒为 false 的开关来控制，
    // 导致 MapEventsReceiver.singleTapConfirmedHelper 里的 addWaypoint 分支
    // 永不执行 —— 路点只能靠「添加第 N 点」按钮（取当前中心点）逐个加，
    // 用户点地图没有任何反应。现改为直接由「路线页 + SELECTING 阶段」推导，
    // 与该阶段下 RouteBottomPanel 显示的「添加第 N 点」语义一致。
    val isContinuousDrawMode = activeMapTab == MapTab.ROUTE &&
        routeStage == RouteStage.SELECTING
    var permissionIssueDialogType by remember { mutableStateOf<PermissionIssueType?>(null) }

    val ensurePermissionAndStart: (() -> Unit) -> Unit = { onPermitted ->
        // 统一走 ViewModel：Root 模式会先自动授予模拟权限（app-op + 全局开发者选项）再校验，
        // 避免 Root 用户仍被「需设置模拟位置应用」挡住；免 Root 模式维持原有手动勾选校验。
        coroutineScope.launch {
            val issue = simulationViewModel.resolveInjectionPermission(context)
            if (issue != PermissionIssueType.NONE) {
                permissionIssueDialogType = issue
            } else {
                onPermitted()
            }
        }
    }
    val continuousDrawRef = rememberUpdatedState(isContinuousDrawMode)
    val track = remember { TrackPicker(coroutineScope) }
    val picking = track.active && isContinuousDrawMode && currentMapType == MapSourceType.AUTONAVI_SATELLITE
    val pickingRef = rememberUpdatedState(picking)
    // Try the centre once the satellite tiles settle. Taps and the three-point tool take priority.
    LaunchedEffect(picking, pageActive.value, routeAimingCoord, track.assisted) {
        if (!picking || !pageActive.value || track.assisted || track.preview != null) return@LaunchedEffect
        kotlinx.coroutines.delay(1400)
        val map = mapViewRef ?: return@LaunchedEffect
        if (track.busy || track.assisted || track.preview != null) return@LaunchedEffect
        val mid = map.mapCenter
        val (lat,lon) = CoordinateConverter.gcj02ToWgs84(mid.latitude,mid.longitude)
        track.tap(WayPoint(lat,lon)) { satelliteCrop(map, GeoPoint(mid.latitude, mid.longitude)) }
    }
    androidx.activity.compose.BackHandler(enabled = picking && pageActive.value) { track.close() }
    LaunchedEffect(isContinuousDrawMode, currentMapType, pageActive.value) {
        if (!isContinuousDrawMode || currentMapType != MapSourceType.AUTONAVI_SATELLITE || !pageActive.value) {
            track.close()
        }
    }

    /**
     * 真实物理位置 → 首屏相机 + 初始目标定位点。
     *
     * 只在「用户还没接管地图」且「没有任何模拟在跑」时生效；一旦用户拖动地图、
     * 手动选点或开启模拟，相机视角就归用户，之后的定位回调只更新蓝点，不再抢回视角。
     */
    fun applyRealLocationToInitialView(latitude: Double, longitude: Double) {
        userRealLocation = latitude to longitude
        simulationViewModel.updateRealPhysicalLocation(latitude, longitude)
        if (hasUserTookOverCamera || realLocationApplied) return
        if (isPointMockActive || isJoystickRunning) return
        if (simState.status is com.mockrun.app.domain.model.SimulationStatus.Running ||
            simState.status is com.mockrun.app.domain.model.SimulationStatus.Paused
        ) return
        if (drawnWaypoints.isNotEmpty()) return

        realLocationApplied = true
        locationAimingCoord = latitude to longitude
        routeAimingCoord = latitude to longitude
        val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
        val (targetLat, targetLon) = if (isGcjMap) {
            CoordinateConverter.wgs84ToGcj02(latitude, longitude)
        } else {
            latitude to longitude
        }
        mapViewRef?.controller?.apply {
            if (currentZoom < 15.0) setZoom(16.5)
            animateTo(GeoPoint(targetLat, targetLon))
        }
    }

    fun refreshRealLocation() {
        CoordinateConverter.requestFreshLocation(context) { lat, lon ->
            applyRealLocationToInitialView(lat, lon)
        }
    }

    // 权限未授予时先申请：授权结果回来后立刻重新取一次真实位置。
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            refreshRealLocation()
        }
    }

    // 进入主界面即主动向硬件要一次真实位置（GPS / 网络 / fused）。
    LaunchedEffect(Unit) {
        if (!hasLocationPermission(context)) {
            locationPermissionLauncher.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
        refreshRealLocation()
    }

    // Page-local aiming coordinates. Route waypoints must never overwrite the single-location
    // target merely because the two tabs share one MapView instance.
    val activeCoord = if (activeMapTab == MapTab.LOCATION) {
        locationAimingCoord
    } else {
        routeAimingCoord
    }
    val mapOverlayMode = overlayModeFor(activeMapTab)

    fun setActiveAimingCoord(latitude: Double, longitude: Double) {
        if (activeMapTab == MapTab.LOCATION) {
            locationAimingCoord = latitude to longitude
            if (activeTargetKey == null) {
                simulationViewModel.updateSelectedTarget(latitude, longitude)
            }
        } else {
            routeAimingCoord = latitude to longitude
        }
    }

    var currentAddressText by remember(activeCoord) { mutableStateOf(ADDRESS_PLACEHOLDER) }
    val appContext = context.applicationContext
    LaunchedEffect(activeCoord) {
        kotlinx.coroutines.delay(300)
        currentAddressText = AddressResolver.resolveAddress(context, activeCoord.first, activeCoord.second)
    }

    LaunchedEffect(activeMapTab, mapViewRef) {
        updateCenterJob?.cancel()
        val mapView = mapViewRef ?: return@LaunchedEffect
        val target = if (activeMapTab == MapTab.LOCATION) {
            locationAimingCoord
        } else {
            routeAimingCoord
        }
        val (displayLat, displayLon) = if (currentMapType == MapSourceType.OPEN_STREET_MAP) {
            target
        } else {
            CoordinateConverter.wgs84ToGcj02(target.first, target.second)
        }
        val targetPixel = mapView.projection.toPixels(GeoPoint(displayLat, displayLon), null)
        if (kotlin.math.abs(targetPixel.x - mapView.width / 2) > 1 ||
            kotlin.math.abs(targetPixel.y - mapView.height / 2) > 1) {
            mapView.controller.setCenter(GeoPoint(displayLat, displayLon))
            mapView.invalidate()
        }
    }

    val gpxPickerLauncher = rememberGpxPickerLauncher(mapViewModel) {
        if (routeStage != RouteStage.RUNNING) routeStage = RouteStage.READY
    }

    /** The crosshair is fixed at the map centre, so the aiming coordinate is the centre point. */
    fun recomputeAimingFromMapCenter() {
        // 收藏跳转的动画也会触发 onScroll。动画事件已按 120ms 防抖合并，跳过这一次
        // 回读可避免投影取整覆盖刚算好的精确坐标或随机偏移；真实触摸会清除此标记。
        if (skipNextMapCenterSync) {
            skipNextMapCenterSync = false
            return
        }
        val mapView = mapViewRef ?: return
        if (mapView.width <= 0 || mapView.height <= 0) return
        val centerGeo = runCatching {
            mapView.projection.fromPixels(mapView.width / 2, mapView.height / 2)
        }
            .logFailure("MapScreen", "project map centre to GeoPoint", Diag.Level.DEBUG)
            .getOrNull() ?: return
        val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
        val (wgsLat, wgsLon) = if (isGcjMap) {
            CoordinateConverter.gcj02ToWgs84(centerGeo.latitude, centerGeo.longitude)
        } else {
            centerGeo.latitude to centerGeo.longitude
        }
        setActiveAimingCoord(wgsLat, wgsLon)
    }

    // AndroidView.factory stores its first lambda. These holders keep map gestures bound to the
    // currently selected page instead of the tab that happened to create the MapView.
    val latestSetActiveAimingCoord = rememberUpdatedState<(Double, Double) -> Unit>(
        newValue = { latitude, longitude ->
            setActiveAimingCoord(latitude, longitude)
        }
    )
    val latestRecomputeAiming = rememberUpdatedState<() -> Unit>(
        newValue = { recomputeAimingFromMapCenter() }
    )
    val latestMapType = rememberUpdatedState(currentMapType)

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(pageActive, mapViewRef, lifecycleOwner) {
        val map = mapViewRef ?: return@LaunchedEffect
        var pausedForTab = false
        snapshotFlow { pageActive.value }.collectLatest { active ->
            if (!active) {
                updateCenterJob?.cancel()
                // Keep the outgoing frame intact until its exit finishes.
                delay(200)
                map.onPause()
                pausedForTab = true
            } else if (pausedForTab) {
                pausedForTab = false
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    map.onResume()
                }
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (pageActive.value) mapViewRef?.onResume()
                    coroutineScope.launch { simulationViewModel.refreshRootAvailability() }
                    // 从系统设置里补授定位权限回来时，首屏要立刻跟上真实位置。
                    if (!realLocationApplied && !hasUserTookOverCamera && hasLocationPermission(context)) {
                        refreshRealLocation()
                    }
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> mapViewRef?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    CompositionLocalProvider(LocalGlassBackdrop provides pageBackdrop) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { mapBoxHeightPx = it.height }
    ) {
        // The page content is captured once by AppNavigation's shared Backdrop.
        // Map chrome must stay a sibling of that source, never sample itself.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (pageBackdrop != null) {
                        Modifier.layerBackdrop(pageBackdrop)
                    } else {
                        Modifier
                    }
                )
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(AutoNaviVectorTileSource)
                        setMultiTouchControls(true)
                        isClickable = true
                        isFocusable = true
                        zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                        controller.setZoom(currentZoom)

                        // Center on initial aiming coordinate
                        val initCoord = activeCoord
                        val (initLat, initLon) = if (currentMapType != MapSourceType.OPEN_STREET_MAP) {
                            CoordinateConverter.wgs84ToGcj02(initCoord.first, initCoord.second)
                        } else {
                            initCoord
                        }
                        controller.setCenter(GeoPoint(initLat, initLon))

                        // 真实触摸 = 用户接管相机：之后的真实位置回调只更新蓝点，不再抢回视角。
                        setOnTouchListener { _, event ->
                            if (event?.actionMasked == MotionEvent.ACTION_DOWN) {
                                hasUserTookOverCamera = true
                                skipNextMapCenterSync = false
                                updateCenterJob?.cancel()
                            }
                            false
                        }

                        addMapListener(object : MapListener {
                            override fun onZoom(event: ZoomEvent?): Boolean {
                                event?.zoomLevel?.let { currentZoom = it }
                                return true
                            }
                            override fun onScroll(event: ScrollEvent?): Boolean {
                                updateCenterJob?.cancel()
                                updateCenterJob = coroutineScope.launch {
                                    delay(120)
                                    latestRecomputeAiming.value()
                                }
                                return false
                            }
                        })

                        val receiver = object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                p?.let {
                                    val (wgsLat, wgsLon) = if (latestMapType.value == MapSourceType.OPEN_STREET_MAP) {
                                        it.latitude to it.longitude
                                    } else {
                                        CoordinateConverter.gcj02ToWgs84(it.latitude, it.longitude)
                                    }
                                    if (pickingRef.value) {
                                        track.tap(WayPoint(wgsLat, wgsLon)) {
                                            mapViewRef?.let { map -> satelliteCrop(map, it) }
                                        }
                                    } else if (continuousDrawRef.value) {
                                        mapViewModel.addWaypoint(wgsLat, wgsLon)
                                    } else {
                                        mapViewRef?.controller?.animateTo(it)
                                        latestSetActiveAimingCoord.value(wgsLat, wgsLon)
                                    }
                                }
                                return true
                            }
                            override fun longPressHelper(p: GeoPoint?): Boolean = false
                        }
                        overlays.add(MapEventsOverlay(receiver))
                        mapViewRef = this
                    }
                },
                update = { mapView ->
                    if (!pageActive.value) return@AndroidView
                    val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP

                    // 0. Dynamic Apple Maps Dark Mode / Night Map Filter
                    if (shouldApplyDarkMap && currentMapType != MapSourceType.AUTONAVI_SATELLITE) {
                        mapView.overlayManager.tilesOverlay.setColorFilter(DarkMapColorFilter)
                    } else {
                        mapView.overlayManager.tilesOverlay.setColorFilter(null)
                    }

                    fun displayPoint(latitude: Double, longitude: Double): GeoPoint {
                        return if (isGcjMap) {
                            val (gcjLat, gcjLon) = CoordinateConverter.wgs84ToGcj02(latitude, longitude)
                            GeoPoint(gcjLat, gcjLon)
                        } else {
                            GeoPoint(latitude, longitude)
                        }
                    }

                    val key = if (mapOverlayMode == MapOverlayMode.ROUTE) {
                        listOf(mapOverlayMode, currentMapType, drawnWaypoints, roadOrigin, roadDestination,
                            picking, track.anchors, track.preview, routeStage == RouteStage.SELECTING)
                    } else {
                        listOf(mapOverlayMode, currentMapType, pointMockLocation, selectedTargetLocation,
                            isJoystickRunning, joystickLocation, multiTargetRules, userRealLocation,
                            realPhysicalLocation?.latitude, realPhysicalLocation?.longitude)
                    }
                    val staticChanged = overlayCache.key != key
                    if (staticChanged) {
                        val items = mutableListOf<Overlay>()
                        when (mapOverlayMode) {
                            MapOverlayMode.ROUTE -> {
                                val displayed = if (picking) track.preview?.waypoints ?: track.anchors else drawnWaypoints
                                val showStartOnly = if (picking) track.preview != null
                                    else routeStage != RouteStage.SELECTING && (denseLoop(displayed) ||
                                        (displayed.size >= 7 && displayed.first() == displayed.last()))
                                if (displayed.size >= 2) {
                                    val polyline = Polyline().apply {
                                        setPoints(displayed.map {
                                            displayPoint(it.latitude, it.longitude)
                                        })
                                        outlinePaint.color = android.graphics.Color.parseColor(if (picking) "#FFDC54" else "#34C759")
                                        outlinePaint.strokeWidth = if (picking || showStartOnly) 8f else 12f
                                        if (picking || showStartOnly) {
                                            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                                        }
                                    }
                                    items.add(polyline)
                                }

                                displayed.forEachIndexed { index, waypoint ->
                                    if (showStartOnly && index != 0) return@forEachIndexed
                                    val isTerminal = index == 0 || index == displayed.lastIndex
                                    val waypointMarker = Marker(mapView).apply {
                                        position = displayPoint(waypoint.latitude, waypoint.longitude)
                                        icon = MapPinHelper.getWaypointPin(context, index + 1, isTerminal)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                        title = "航点 ${index + 1}"
                                        snippet = "${"%.5f".format(waypoint.latitude)}, ${"%.5f".format(waypoint.longitude)}"
                                    }
                                    items.add(waypointMarker)
                                }

                                roadOrigin?.takeUnless { picking }?.let { origin ->
                                    val marker = Marker(mapView).apply {
                                        position = displayPoint(origin.latitude, origin.longitude)
                                        icon = MapPinHelper.getOriginPin(context)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                        title = "沿路规划起点"
                                    }
                                    items.add(marker)
                                }
                                roadDestination?.takeUnless { picking }?.let { destination ->
                                    val marker = Marker(mapView).apply {
                                        position = displayPoint(destination.latitude, destination.longitude)
                                        icon = MapPinHelper.getDestinationPin(context)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                        title = "沿路规划终点"
                                    }
                                    items.add(marker)
                                }
                            }

                            MapOverlayMode.SINGLE_LOCATION -> {
                                val activePoint = pointMockLocation
                                if (activePoint != null) {
                                    val marker = Marker(mapView).apply {
                                        position = displayPoint(activePoint.latitude, activePoint.longitude)
                                        icon = MapPinHelper.getActiveMockPin(context)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                        title = "虚拟定位驻留点"
                                    }
                                    items.add(marker)
                                } else {
                                    selectedTargetLocation?.let { target ->
                                        val marker = Marker(mapView).apply {
                                            position = displayPoint(target.latitude, target.longitude)
                                            icon = MapPinHelper.getSelectedPin(context)
                                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                            title = "当前目标虚拟定位点"
                                        }
                                        items.add(marker)
                                    }
                                }

                                if (isJoystickRunning) {
                                    joystickLocation?.let { joystick ->
                                        val marker = Marker(mapView).apply {
                                            position = displayPoint(joystick.latitude, joystick.longitude)
                                            icon = MapPinHelper.getJoystickPin(context)
                                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                            title = "万向摇杆位置"
                                        }
                                        items.add(marker)
                                    }
                                }

                                multiTargetRules.filter { it.isEnabled }.forEach { rule ->
                                    val colorInt = runCatching { android.graphics.Color.parseColor(rule.colorHex) }
                                        .logFailure(
                                            "MapScreen",
                                            "parse rule color (${rule.appName})",
                                            Diag.Level.DEBUG
                                        )
                                        .getOrDefault(android.graphics.Color.parseColor("#007AFF"))
                                    val marker = Marker(mapView).apply {
                                        position = displayPoint(rule.latitude, rule.longitude)
                                        icon = MapPinHelper.getAppPin(context, colorInt)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                        title = "${rule.appName} · 分流定位"
                                        snippet = "坐标: ${"%.5f".format(rule.latitude)}, ${"%.5f".format(rule.longitude)}"
                                        setOnMarkerClickListener { _, _ ->
                                            simulationViewModel.setActiveTargetKey(rule.key)
                                            locationAimingCoord = rule.latitude to rule.longitude
                                            mapView.controller.animateTo(
                                                displayPoint(rule.latitude, rule.longitude)
                                            )
                                            true
                                        }
                                    }
                                    items.add(marker)
                                }

                                val realLoc = userRealLocation
                                    ?: realPhysicalLocation?.let { it.latitude to it.longitude }
                                realLoc?.let { (latitude, longitude) ->
                                    val marker = Marker(mapView).apply {
                                        position = displayPoint(latitude, longitude)
                                        icon = MapPinHelper.getRealLocationPuck(context)
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                        title = "当前真实物理位置"
                                        snippet = "硬件 GPS 坐标: ${"%.5f".format(latitude)}, ${"%.5f".format(longitude)}"
                                        setOnMarkerClickListener { _, _ ->
                                            locationAimingCoord = latitude to longitude
                                            simulationViewModel.updateSelectedTarget(latitude, longitude)
                                            true
                                        }
                                    }
                                    items.add(marker)
                                }
                            }
                        }

                        // Batch changes to osmdroid's copy-on-write overlay list. The map
                        // owns one permanent touch receiver, followed by this tab's markers.
                        val receiver = mapView.overlays.filterIsInstance<MapEventsOverlay>()
                        mapView.overlays.clear()
                        mapView.overlays.addAll(receiver + items)
                        overlayCache.key = key
                        overlayCache.runner = null
                    }
                    val point = simState.currentWayPoint.takeIf { mapOverlayMode == MapOverlayMode.ROUTE && !picking }
                    if (point != null) {
                        val runner = overlayCache.runner ?: Marker(mapView).apply {
                            icon = MapPinHelper.getRunnerPin(context)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            title = "路线巡航实时位置"
                            mapView.overlays.add(this)
                            overlayCache.runner = this
                        }
                        runner.position = displayPoint(point.latitude, point.longitude)
                        runner.rotation = simState.bearing
                    } else if (overlayCache.runner != null) {
                        mapView.overlays.remove(overlayCache.runner)
                        overlayCache.runner = null
                    } else if (!staticChanged) {
                        return@AndroidView
                    }
                    mapView.invalidate()
                },
                onRelease = { mapView ->
                    updateCenterJob?.cancel()
                    mapView.overlays.clear()
                    overlayCache.key = null
                    overlayCache.runner = null
                    mapView.onDetach()
                    if (mapViewRef === mapView) {
                        mapViewRef = null
                    }
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (isSystemDark) 0.035f else 0.025f
                                ),
                                Color.Transparent,
                                MaterialTheme.colorScheme.scrim.copy(
                                    alpha = if (isSystemDark) 0.08f else 0.025f
                                )
                            )
                        )
                    )
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(
                    MaterialTheme.colorScheme.background.copy(
                        alpha = if (isSystemDark) 0.58f else 0.68f
                    )
                )
        )

        // 1. Top Floating Controls Bar & Multi-Target App Capsules
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // 实测顶部控件簇高度（含 statusBarsPadding 的安全区），
                    // 作为「地图可用区」上边界、右列顶边限制线与抽屉高度上限的输入。
                    // 必须挂在 statusBarsPadding() 之前：挂在之后量到的是不含状态栏的内容高。
                    .onSizeChanged { topChromeHeightPx = it.height }
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { primaryHeightPx = it.height }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Address Pill (Clickable to center)
                    val activeRule = multiTargetRules.find { it.key == activeTargetKey }
                    AtlasSurface(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable {
                                val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                                val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(activeCoord.first, activeCoord.second) else activeCoord
                                mapViewRef?.controller?.apply {
                                    setZoom(16.5)
                                    animateTo(GeoPoint(tLat, tLon))
                                }
                            },
                        isLiquidGlass = isLiquidGlass,
                        shape = AppShapes.card,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        elevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            // 主次文：主 = 当前目标，次 = 当前状态 + 地址。
                            // 两行都会被 ellipsis，完整值通过语义描述可达
                            // （读屏与长按无障碍均可取到全文）。
                            val topTitle = if (activeMapTab == MapTab.ROUTE) "路线"
                                else if (activeRule != null) "${activeRule.appName} 独立分流"
                                else "定位 · 全局"
                            val topStateText = when {
                                activeMapTab == MapTab.ROUTE && routeStage == RouteStage.RUNNING -> "巡航中"
                                picking -> "识别操场"
                                activeMapTab == MapTab.ROUTE && routeStage == RouteStage.READY -> "路线就绪"
                                activeMapTab == MapTab.ROUTE -> "选点中"
                                isPointMockActive -> "虚拟定位中"
                                else -> "未开启定位"
                            }
                            val topSub = if (currentAddressText.isBlank()) {
                                topStateText
                            } else {
                                "$topStateText · $currentAddressText"
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .graphicsLayer {
                                        val distance = if (activeMapTab == MapTab.ROUTE) 1f - routeFraction.value else -routeFraction.value
                                        translationX = 12.dp.toPx() * distance
                                        alpha = 1f - 0.6f * kotlin.math.abs(distance)
                                    }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "当前目标：$topTitle。当前状态：$topStateText。当前地址：$currentAddressText"
                                    }
                            ) {
                                Text(
                                    text = topTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = topSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    // Right: Floating Map Tools Pill
                    // 触区：全部图标按钮 36dp -> 48dp（低于 48dp 时拇指难以命中）。
                    // 路线页原本有 4 个入口（沿路规划 / 底图 / 收藏夹 / 导入GPX），
                    // 4×48dp 会把顶部地址条挤没，因此把两个「路线专属」入口
                    // 合并进「更多」菜单 —— 功能一个不少，仍全部可达。
                    var showMoreToolsMenu by remember { mutableStateOf(false) }
                    AtlasSurface(
                        isLiquidGlass = isLiquidGlass,
                        shape = AppShapes.card,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        elevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                .graphicsLayer {
                                    val remaining = if (activeMapTab == MapTab.ROUTE) 1f - routeFraction.value else routeFraction.value
                                    translationX = remaining * 14.dp.toPx()
                                    alpha = 1f - 0.45f * remaining
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Map Layer Selector (唯一的地图API底图切换入口)
                            Box {
                                IconButton(
                                    onClick = { showMapTypeMenu = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Layers, contentDescription = "切换底图API", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(
                                    expanded = showMapTypeMenu,
                                    onDismissRequest = { showMapTypeMenu = false }
                                ) {
                                    MapSourceType.values().forEach { type ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    type.label,
                                                    fontWeight = if (type == currentMapType) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (type == currentMapType) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                currentMapType = type
                                                showMapTypeMenu = false
                                                mapViewRef?.let { map ->
                                                    when (type) {
                                                        MapSourceType.AUTONAVI_AUTO,
                                                        MapSourceType.AUTONAVI_VECTOR,
                                                        MapSourceType.AUTONAVI_DARK -> map.setTileSource(AutoNaviVectorTileSource)
                                                        MapSourceType.AUTONAVI_SATELLITE -> map.setTileSource(AutoNaviSatelliteTileSource)
                                                        MapSourceType.OPEN_STREET_MAP -> map.setTileSource(TileSourceFactory.MAPNIK)
                                                    }
                                                    map.invalidate()
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            // 收藏夹入口（紧邻底图切换按钮）：定位标签看地点收藏，路线标签看航线收藏
                            IconButton(
                                onClick = { showBookmarkSheet = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkBorder,
                                    contentDescription = if (activeMapTab == MapTab.LOCATION) "地点收藏" else "航线收藏",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // 轨迹录制入口（v2.4.1）：录真实 GPS 成路线，**不依赖先规划航点**
                            if (activeMapTab == MapTab.ROUTE) {
                                Row {
                                    IconButton(
                                        onClick = { showTrackScreen = true },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RadioButtonChecked,
                                            contentDescription = "轨迹录制",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // 「更多」菜单：路线页的沿路规划与 GPX 导入合并到这里
                                    Box {
                                        IconButton(
                                            onClick = { showMoreToolsMenu = true },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "更多路线工具",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showMoreToolsMenu,
                                            onDismissRequest = { showMoreToolsMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("路线任务与运行诊断") },
                                                onClick = { showMoreToolsMenu = false; center = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(if (suggested == null) "智能路线" else "智能路线 · 发现附近跑道") },
                                                enabled = simState.status !is com.mockrun.app.domain.model.SimulationStatus.Running &&
                                                    simState.status !is com.mockrun.app.domain.model.SimulationStatus.Paused,
                                                onClick = {
                                                    showMoreToolsMenu = false
                                                    recomputeAimingFromMapCenter()
                                                    areaCenter = WayPoint(routeAimingCoord.first, routeAimingCoord.second)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("运动目标 · ${workout.label()}") },
                                                enabled = simState.status !is com.mockrun.app.domain.model.SimulationStatus.Running &&
                                                    simState.status !is com.mockrun.app.domain.model.SimulationStatus.Paused,
                                                onClick = { showMoreToolsMenu = false; showWorkout = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("沿路规划", color = MaterialTheme.colorScheme.onSurface) },
                                                onClick = {
                                                    showMoreToolsMenu = false
                                                    showRoadRouteDialog = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("导入 GPX 文件", color = MaterialTheme.colorScheme.onSurface) },
                                                onClick = {
                                                    showMoreToolsMenu = false
                                                    gpxPickerLauncher.launch(arrayOf("*/*"))
                                                }
                                            )
                                            if (onRestoreDraft != null) {
                                                DropdownMenuItem(
                                                    text = { Text("恢复上一个路线草稿") },
                                                    onClick = {
                                                        showMoreToolsMenu = false
                                                        onRestoreDraft()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeMapTab == MapTab.LOCATION) {
                    // Location Mode: Per-App Diversion & Global Capsules
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .graphicsLayer {
                                alpha = 1f - routeFraction.value
                                translationY = -12.dp.toPx() * routeFraction.value
                            },
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Item 0: Global Default
                        item {
                            val isSelected = activeTargetKey == null
                            AtlasSurface(
                                isLiquidGlass = isLiquidGlass,
                                shape = AppShapes.pill,
                                containerColor = if (isSelected) {
                                    selectionColors.primaryContainer
                                } else {
                                    selectionColors.unselectedContainer
                                },
                                contentColor = if (isSelected) {
                                    selectionColors.onPrimaryContainer
                                } else {
                                    selectionColors.unselectedContent
                                },
                                elevation = if (isSelected) 8.dp else 3.dp,
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        simulationViewModel.setActiveTargetKey(null)
                                        val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                                        val targetCoord = pointMockLocation?.let { p -> p.latitude to p.longitude }
                                            ?: selectedTargetLocation?.let { s -> s.latitude to s.longitude }
                                            ?: locationAimingCoord
                                        locationAimingCoord = targetCoord
                                        val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(targetCoord.first, targetCoord.second) else targetCoord
                                        mapViewRef?.controller?.animateTo(GeoPoint(tLat, tLon))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "全局通用",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) {
                                            selectionColors.onPrimaryContainer
                                        } else {
                                            selectionColors.unselectedContent
                                        }
                                    )
                                }
                            }
                        }

                        // Item 1..N: Per-App Rules
                        items(
                            items = multiTargetRules,
                            key = { r: MultiTargetRule -> r.key }
                        ) { rule ->
                            val isSelected = activeTargetKey == rule.key
                            val defaultRuleColor = MaterialTheme.colorScheme.primary
                            val ruleColor = remember(rule.colorHex) {
                                runCatching { Color(android.graphics.Color.parseColor(rule.colorHex)) }
                                    .logFailure("MapScreen", "parse rule color chip", Diag.Level.DEBUG)
                                    .getOrDefault(defaultRuleColor)
                            }
                            AtlasSurface(
                                isLiquidGlass = isLiquidGlass,
                                shape = AppShapes.pill,
                                containerColor = if (isSelected) {
                                    selectionColors.secondaryContainer
                                } else {
                                    selectionColors.unselectedContainer
                                },
                                contentColor = if (isSelected) {
                                    selectionColors.onSecondaryContainer
                                } else {
                                    selectionColors.unselectedContent
                                },
                                elevation = if (isSelected) 8.dp else 3.dp,
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        simulationViewModel.setActiveTargetKey(rule.key)
                                        locationAimingCoord = rule.latitude to rule.longitude
                                        val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                                        val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(rule.latitude, rule.longitude) else (rule.latitude to rule.longitude)
                                        mapViewRef?.controller?.animateTo(GeoPoint(tLat, tLon))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(8.dp),
                                        shape = CircleShape,
                                        color = if (rule.isEnabled) ruleColor else MaterialTheme.colorScheme.outline
                                    ) {}
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = buildString {
                                            if (rule.userId != 0) append("${rule.appName} (${rule.userId})") else append(rule.appName)
                                            if (!rule.isEnabled) append(" (暂停)")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            selectionColors.onSecondaryContainer
                                        } else if (rule.isEnabled) {
                                            selectionColors.unselectedContent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        // Item N+1: Add App Capsule
                        item {
                            AtlasSurface(
                                isLiquidGlass = isLiquidGlass,
                                shape = AppShapes.pill,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.primary,
                                elevation = 3.dp,
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { showMapAppPickerSheet = true }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "添加分流",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "添加分流",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2 + 5. 右侧悬浮控件列。缩放条固定高度，空间不足时淡出，绝不压缩轨道。
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .statusBarsPadding()
                    .padding(end = 16.dp)
                    .offset {
                        val panelPx = if (bottomPanelHeightPx > 0) {
                            bottomPanelHeightPx
                        } else {
                            collapsedPanelFallback.roundToPx()
                        }
                        IntOffset(x = 0, y = -(panelPx + RIGHT_PANEL_GAP.roundToPx()))
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RIGHT_FAB_GAP)
            ) {
                AnimatedVisibility(
                    visible = rightControlsVisibility.zoom,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(120))
                ) {
                    MapVerticalZoomControl(
                        currentZoom = currentZoom,
                        minZoom = 3.0,
                        maxZoom = 19.0,
                        onZoomChange = { newZoom ->
                            currentZoom = newZoom
                            mapViewRef?.controller?.setZoom(newZoom)
                        },
                        onZoomIn = {
                            val newZoom = (currentZoom + 1.0).coerceAtMost(19.0)
                            currentZoom = newZoom
                            mapViewRef?.controller?.setZoom(newZoom)
                        },
                        onZoomOut = {
                            val newZoom = (currentZoom - 1.0).coerceAtLeast(3.0)
                            currentZoom = newZoom
                            mapViewRef?.controller?.setZoom(newZoom)
                        }
                    )
                }

                AnimatedVisibility(
                    visible = rightControlsVisibility.actions,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(120))
                ) {
                    MapFloatingActions(
                        context = context,
                        activeMapTab = activeMapTab,
                        drawnWaypoints = drawnWaypoints,
                        currentMapType = currentMapType,
                        mapViewRef = mapViewRef,
                        isPointMockActive = isPointMockActive,
                        isJoystickRunning = isJoystickRunning,
                        simState = simState,
                        simulationViewModel = simulationViewModel,
                        onResetToRealLocation = { real ->
                            userRealLocation = real
                            simulationViewModel.updateRealPhysicalLocation(real.first, real.second)
                            simulationViewModel.updateSelectedTarget(real.first, real.second)
                            locationAimingCoord = real
                        }
                    )
                }
            }

            // 3. Dynamic Status Capsule (iOS Dynamic Island style)
            if (
                activeMapTab == MapTab.LOCATION &&
                isPointMockActive &&
                pointMockLocation != null
            ) {
                AtlasSurface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        // 旧值是写死的 76dp（= 状态栏 + 地址条），正好压在应用分流胶囊行上：
                        // 一旦开启虚拟定位，这条胶囊就把「全局通用 / 添加分流」盖住、点不到。
                        // 改为跟随实测的顶部控件簇底边，永远落在分流行下方。
                        .padding(top = topChromeHeight + 8.dp, start = 12.dp),
                    isLiquidGlass = isLiquidGlass,
                    shape = AppShapes.pill,
                    containerColor = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.90f),
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    elevation = if (isLiquidGlass) 16.dp else 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AppSemanticColors.current.success)
                        )
                        Text(
                            "虚拟定位中: ${"%.4f".format(pointMockLocation!!.latitude)}, ${"%.4f".format(pointMockLocation!!.longitude)}",
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        // 生效通道徽标：明确告诉用户现在靠哪条通道伪造。
                        // LSPosed = 系统服务/SDK 一起被改写；"仅 Provider" = 只有应用层 mock，
                        // 地图与社交类应用很可能仍显示真实位置；"未生效" = 选了 LSPosed 但模块没起来。
                        Surface(
                            shape = AppShapes.chip,
                            color = when (hookChannelStatus.active) {
                                com.mockrun.app.hook.ActiveChannel.LSPOSED -> MaterialTheme.colorScheme.primaryContainer
                                com.mockrun.app.hook.ActiveChannel.PROVIDER_ONLY -> AppSemanticColors.current.warningContainer
                                com.mockrun.app.hook.ActiveChannel.NONE -> MaterialTheme.colorScheme.errorContainer
                            },
                            contentColor = when (hookChannelStatus.active) {
                                com.mockrun.app.hook.ActiveChannel.LSPOSED -> MaterialTheme.colorScheme.onPrimaryContainer
                                com.mockrun.app.hook.ActiveChannel.PROVIDER_ONLY -> AppSemanticColors.current.onWarningContainer
                                com.mockrun.app.hook.ActiveChannel.NONE -> MaterialTheme.colorScheme.onErrorContainer
                            }
                        ) {
                            Text(
                                text = hookChannelStatus.shortLabel,
                                color = if (hookChannelStatus.active == com.mockrun.app.hook.ActiveChannel.LSPOSED) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else if (hookChannelStatus.active == com.mockrun.app.hook.ActiveChannel.PROVIDER_ONLY) {
                                    AppSemanticColors.current.onWarningContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                simulationViewModel.stopPointMock(context)
                                Toast.makeText(context, "已停止虚拟定位", Toast.LENGTH_SHORT).show()
                            },
                            shape = AppShapes.pill,
                            color = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            modifier = Modifier
                                .minTouchTarget(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "停止定位",
                                    color = MaterialTheme.colorScheme.onError,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
}
                    }
                }
            }

            // =================================================================
            // 4. Center Crosshair Aiming Pin (LocationSpoofer Style)
            // =================================================================
            val fadeBand = with(density) { CROSSHAIR_FADE_BAND.roundToPx() }
            AnimatedVisibility(
                visible = activeMapTab == MapTab.LOCATION || (isContinuousDrawMode && !picking),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val currentActiveRule = if (activeMapTab == MapTab.LOCATION) multiTargetRules.find { it.key == activeTargetKey } else null
                val currentAimingColor = currentActiveRule?.let {
                    runCatching { Color(android.graphics.Color.parseColor(it.colorHex)) }
                        .logFailure("MapScreen", "parse aiming-color", Diag.Level.DEBUG)
                        .getOrNull()
                } ?: MaterialTheme.colorScheme.primary

                // The tip is always pinned to the geometric screen centre. Only opacity responds to
                // drawer coverage; the map projection and injected coordinate stay centre-based.
                IosCenterPin(
                    label = if (currentActiveRule != null) "【${currentActiveRule.appName}】分流选点"
                            else if (activeMapTab == MapTab.ROUTE) "路线航点选点"
                            else "目标定位点",
                    pinColor = currentAimingColor,
                    icon = if (currentActiveRule != null) Icons.AutoMirrored.Filled.AltRoute else Icons.Default.Place,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = 0,
                                y = -PIN_TIP_BELOW_BLOCK_CENTER.roundToPx()
                            )
                        }
                        .graphicsLayer {
                            alpha = crosshairAlphaForDrawer(mapBoxHeightPx, bottomPanelHeightPx, fadeBand)
                        }
                )
            }

            // =================================================================
            // 5. 右侧悬浮按钮已并入上方 .map-fabs 控件列（见 2 + 5）
            // =================================================================

            // =================================================================
            // 6. Bottom Panels (LocationControlPanel or RouteBottomPanel)
            // =================================================================
            // Keep each drawer's editor and scroll position alive. Only place the visible
            // drawer at rest. During the transition, interpolate the side controls in sync.
            val locationActive = activeMapTab == MapTab.LOCATION
            LocationControlPanel(
                modifier = Modifier.mapPanelMotion(locationActive, false, routeFraction),
                topChromeHeight = panelTopChromeHeight,
                onPanelHeightChanged = { height ->
                    if (height > 0) locationHeight = height
                },
                isMockActive = isPointMockActive || isJoystickRunning,
                latitude = locationAimingCoord.first,
                longitude = locationAimingCoord.second,
                address = currentAddressText,
                searchQuery = if (locationActive) searchQuery else "",
                searchResults = if (locationActive) searchResults else emptyList(),
                isSearching = locationActive && isSearching,
                searchError = if (locationActive) searchError else null,
                // 两类收藏各自取 MapViewModel 的派生流，不做静默合并：
                // 地点收藏 = waypoints.size <= 1（bookmarkedLocations），
                // 路线收藏 = waypoints.size >= 2（savedTracks）。
                savedLocations = bookmarkedLocations,
                savedTracks = savedTracks,
                activeRule = multiTargetRules.find { it.key == activeTargetKey },
                onSetTargetLocation = { rule ->
                    if (!rule.isEnabled) {
                        simulationViewModel.toggleMultiTargetRule(rule.key, true)
                    }
                    simulationViewModel.updateMultiTargetLocation(rule.key, locationAimingCoord.first, locationAimingCoord.second)
                    Toast.makeText(context, "已设为【${rule.appName}】分流定位点：$currentAddressText", Toast.LENGTH_SHORT).show()
                },
                onToggleTargetRule = { rule, isChecked ->
                    simulationViewModel.toggleMultiTargetRule(rule.key, isChecked)
                    val status = if (isChecked) "已开启" else "已暂停"
                    Toast.makeText(context, "【${rule.appName}】独立分流${status}", Toast.LENGTH_SHORT).show()
                },
                onClearActiveTarget = {
                    simulationViewModel.setActiveTargetKey(null)
                },
                onSearchQueryChange = { mapViewModel.performSearch(it) },
                onSearchResultSelect = { item ->
                    val isGcj = currentMapType != MapSourceType.OPEN_STREET_MAP
                    val (dispLat, dispLon) = if (isGcj) CoordinateConverter.wgs84ToGcj02(item.latitude, item.longitude) else (item.latitude to item.longitude)
                    hasUserTookOverCamera = true
                    mapViewRef?.controller?.apply {
                        setZoom(16.5)
                        animateTo(GeoPoint(dispLat, dispLon))
                    }
                    simulationViewModel.updateSelectedTarget(item.latitude, item.longitude)
                    locationAimingCoord = item.latitude to item.longitude
                    mapViewModel.clearSearch()
                },
                onClearSearch = { mapViewModel.clearSearch() },
                onStartMock = {
                    ensurePermissionAndStart {
                        simulationViewModel.startPointMock(context, locationAimingCoord.first, locationAimingCoord.second)
                        Toast.makeText(context, "虚拟定位已开启！", Toast.LENGTH_SHORT).show()
                    }
                },
                onStopMock = {
                    simulationViewModel.stopPointMock(context)
                    if (isJoystickRunning) {
                        context.stopService(Intent(context, com.mockrun.app.core.location.FloatingJoystickService::class.java))
                    }
                    Toast.makeText(context, "已停止虚拟定位", Toast.LENGTH_SHORT).show()
                },
                onResetRealLocation = {
                    hasUserTookOverCamera = true
                    if (isPointMockActive) simulationViewModel.stopPointMock(context)
                    if (simState.status is com.mockrun.app.domain.model.SimulationStatus.Running) simulationViewModel.stopSimulation(context)
                    CoordinateConverter.clearSavedRealLocation(context)
                    com.mockrun.app.core.location.MockLocationEngine.forceCleanAllTestProviders(context)
                    CoordinateConverter.requestFreshLocation(context) { freshLat, freshLon ->
                        userRealLocation = freshLat to freshLon
                        simulationViewModel.updateRealPhysicalLocation(freshLat, freshLon)
                    }
                    val real = CoordinateConverter.getRealDeviceLocation(context) ?: userRealLocation
                    if (real != null) {
                        userRealLocation = real
                        simulationViewModel.updateRealPhysicalLocation(real.first, real.second)
                        simulationViewModel.updateSelectedTarget(real.first, real.second)
                        locationAimingCoord = real
                        val isGcj = currentMapType != MapSourceType.OPEN_STREET_MAP
                        val (tLat, tLon) = if (isGcj) CoordinateConverter.wgs84ToGcj02(real.first, real.second) else real
                        mapViewRef?.controller?.apply {
                            setZoom(16.5)
                            animateTo(GeoPoint(tLat, tLon))
                        }
                        Toast.makeText(context, "已复位至真机物理位置", Toast.LENGTH_SHORT).show()
                    }
                },
                onSaveLocation = {
                    // 收藏作用于十字准星坐标，与 drawnWaypoints 无关：
                    // 定位标签下从未绘制航线，必须走单点收藏入库，否则静默失败。
                    val (bookmarkLat, bookmarkLon) = locationAimingCoord
                    mapViewModel.saveLocationPoint(
                        latitude = bookmarkLat,
                        longitude = bookmarkLon,
                        resolve = { lat, lon -> AddressResolver.lookupAddress(appContext, lat, lon) }
                    ) { saved ->
                        Toast.makeText(
                            context,
                            if (saved) "已收藏当前位置" else "收藏失败，请重试",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onSelectSavedRoute = { route ->
                    val first = route.waypoints.firstOrNull()
                    if (first != null) {
                        val (selectedLat, selectedLon) = if (route.waypoints.size <= 1) {
                            BookmarkLocationOffset.resolve(
                                latitude = first.latitude,
                                longitude = first.longitude,
                                settings = bookmarkOffsetSettings
                            )
                        } else {
                            first.latitude to first.longitude
                        }
                        hasUserTookOverCamera = true
                        locationAimingCoord = selectedLat to selectedLon
                        simulationViewModel.updateSelectedTarget(selectedLat, selectedLon)
                        val isGcj = currentMapType != MapSourceType.OPEN_STREET_MAP
                        val (dispLat, dispLon) = if (isGcj) {
                            CoordinateConverter.wgs84ToGcj02(selectedLat, selectedLon)
                        } else {
                            selectedLat to selectedLon
                        }
                        mapViewRef?.let { mapView ->
                            skipNextMapCenterSync = true
                            updateCenterJob?.cancel()
                            mapView.controller.animateTo(GeoPoint(dispLat, dispLon))
                        }
                    }
                }
            )
            RouteBottomPanel(
                goal = workout,
                onFindTrack = {
                    val map = mapViewRef
                    if (map != null) {
                        hasUserTookOverCamera = true
                        mapViewModel.clearSearch()
                        val center = map.mapCenter
                        if (currentMapType == MapSourceType.OPEN_STREET_MAP) {
                            val gcj = CoordinateConverter.wgs84ToGcj02(center.latitude, center.longitude)
                            map.controller.setCenter(GeoPoint(gcj.first, gcj.second))
                        }
                        currentMapType = MapSourceType.AUTONAVI_SATELLITE
                        map.setTileSource(AutoNaviSatelliteTileSource)
                        if (map.zoomLevelDouble < 17.0) map.controller.setZoom(18.0)
                        map.invalidate()
                        track.reset()
                    }
                },
                trackControls = if (picking) {
                    {
                        TrackControls(track) { route ->
                            track.close()
                            mapViewModel.selectRoute(route) {
                                draftRouteMode = route.mode
                                routeStage = RouteStage.READY
                            }
                        }
                    }
                } else null,
                modifier = Modifier.mapPanelMotion(!locationActive, true, routeFraction),
                topChromeHeight = panelTopChromeHeight,
                onPanelHeightChanged = { height ->
                    if (height > 0) routeHeight = height
                },
                stage = routeStage,
                waypoints = drawnWaypoints,
                simState = simState,
                selectedSpeed = selectedSpeed,
                searchQuery = if (!locationActive) searchQuery else "",
                searchResults = if (!locationActive) searchResults else emptyList(),
                isSearching = !locationActive && isSearching,
                searchError = if (!locationActive) searchError else null,
                onSearchQueryChange = { mapViewModel.performSearch(it) },
                onSearchResultSelect = { item ->
                    val isGcj = currentMapType != MapSourceType.OPEN_STREET_MAP
                    val (dispLat, dispLon) = if (isGcj) CoordinateConverter.wgs84ToGcj02(item.latitude, item.longitude) else (item.latitude to item.longitude)
                    hasUserTookOverCamera = true
                    mapViewRef?.controller?.apply {
                        setZoom(16.5)
                        animateTo(GeoPoint(dispLat, dispLon))
                    }
                    routeAimingCoord = item.latitude to item.longitude
                    mapViewModel.clearSearch()
                },
                onClearSearch = { mapViewModel.clearSearch() },
                onAddWaypoint = {
                    mapViewModel.addWaypoint(routeAimingCoord.first, routeAimingCoord.second)
                },
                onFinishSelecting = {
                    if (drawnWaypoints.size >= 2) {
                        routeStage = RouteStage.READY
                    }
                },
                onRemoveWaypoint = mapViewModel::removeWaypoint,
                onReverseWaypoints = mapViewModel::reverseWaypoints,
                onUndoWaypoint = {
                    mapViewModel.removeLastWaypoint()
                },
                onClearWaypoints = {
                    mapViewModel.clearWaypoints { routeStage = RouteStage.SELECTING }
                },
                onReselect = {
                    routeStage = RouteStage.SELECTING
                },
                onOpenConfig = {
                    showRouteConfigDialog = true
                },
                onSaveRoute = {
                    showSaveDialog = true
                },
                onStartSimulation = {
                    ensurePermissionAndStart {
                        val base = mapViewModel.selectedRoute.value ?: com.mockrun.app.domain.model.Route(
                            name = "规划路线 (${drawnWaypoints.size}点)",
                            waypoints = drawnWaypoints
                        )
                        val route = base.copy(mode = draftRouteMode)
                        simulationViewModel.startSimulation(context, route, selectedSpeed)

                    }
                },
                onPauseSimulation = {
                    simulationViewModel.pauseSimulation(context)
                },
                onResumeSimulation = {
                    simulationViewModel.resumeSimulation(context)
                },
                onStopSimulation = {
                    simulationViewModel.stopSimulation(context)
                    routeStage = RouteStage.READY
                    Toast.makeText(context, "已停止模拟", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    val routeBusy = simState.status == com.mockrun.app.domain.model.SimulationStatus.Running ||
        simState.status == com.mockrun.app.domain.model.SimulationStatus.Paused
    val interrupted by com.mockrun.app.core.location.RouteHealth.interrupted.collectAsState()
    LaunchedEffect(interrupted, pageActive.value, activeMapTab, routeBusy) {
        if (interrupted && pageActive.value && activeMapTab == MapTab.ROUTE && !routeBusy) {
            com.mockrun.app.core.location.RouteHealth.interrupted.value = false
            center = true
            Toast.makeText(context, "上次运行中断，请选择任务继续", Toast.LENGTH_LONG).show()
        }
    }
    val canSuggest = autoTrack && pageActive.value && activeMapTab == MapTab.ROUTE && !routeBusy && !picking
    LaunchedEffect(canSuggest, routeAimingCoord, areaCenter) {
        if (!canSuggest) { suggested = null; return@LaunchedEffect }
        if (areaCenter != null) return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        val pos = WayPoint(routeAimingCoord.first,routeAimingCoord.second)
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.mockrun.app.core.location.AreaSource.nearby(context, pos)
        }
        if (found != null && suggested == null && drawnWaypoints.isEmpty()) Toast.makeText(context,
            "发现附近跑道，可在更多 → 智能路线中预览", Toast.LENGTH_SHORT).show()
        suggested = found
    }
    areaCenter?.let { focus ->
        if (!routeBusy) AreaDialog(focus, drawnWaypoints, suggested?.takeIf {
            Route.haversineDistance(it.waypoints.first(),focus) < 500
        }, autoTrack, {
            autoTrack = it
            areaPrefs.edit().putBoolean("auto_track",it).apply()
            if (!it) suggested = null
        }, { areaCenter = null }) { route ->
            areaCenter = null
            track.close()
            mapViewModel.selectRoute(route) {
                draftRouteMode = route.mode
                routeStage = RouteStage.READY
                hasUserTookOverCamera = true
                val start = route.waypoints.first()
                val (lat,lon) = if (currentMapType == MapSourceType.OPEN_STREET_MAP)
                    start.latitude to start.longitude else CoordinateConverter.wgs84ToGcj02(start.latitude,start.longitude)
                mapViewRef?.controller?.animateTo(GeoPoint(lat,lon))
            }
        }
    }
    if (showWorkout && !routeBusy) {
        WorkoutDialog(workout, com.mockrun.app.domain.model.Route(name = "目标", waypoints = drawnWaypoints, mode = draftRouteMode),
            selectedSpeed, { showWorkout = false }) {
            workout = it
            it.store(context)
            showWorkout = false
        }
    }
    if (center) {
        val source = if (routeBusy) simState.route else drawnWaypoints.takeIf { it.size >= 2 }?.let {
            selectedRoute ?: com.mockrun.app.domain.model.Route(name = "规划路线", waypoints = it)
        }
        val point = com.mockrun.app.core.location.RouteCheckpoint(
            if (routeBusy) simState.speedKmh else selectedSpeed, if (routeBusy) simState.route?.mode ?: draftRouteMode else draftRouteMode,
            com.mockrun.app.core.location.CadencePrefs.load(context),
            if (routeBusy) simState.distanceTraveledMeters else 0.0,
            if (routeBusy) simState.elapsedTimeMs else 0,
            if (routeBusy) sensorState.stepCount else 0, motionPlan, workout = workout)
        RouteCenter(source?.copy(mode = draftRouteMode), point, routeBusy, isRootAvailable, simState.lapIndex, { task ->
            center = false
            ensurePermissionAndStart {
                mapViewModel.selectRoute(task.route) {
                    draftRouteMode = task.route.mode
                    selectedSpeed = task.checkpoint.speed
                    workout = task.checkpoint.workout
                    workout.store(context)
                    motionPlan = task.checkpoint.plan
                    motionPlan.store(context)
                    routeStage = RouteStage.READY
                    simulationViewModel.startSimulation(context, task.route, task.checkpoint.speed, task)
                }
            }
        }, { center = false })
    }
    if (showRouteConfigDialog) {
        RouteConfigDialog(
            motionPlan = motionPlan,
            onPlanChange = if (routeBusy) null else { value -> motionPlan = value; value.store(context) },
            currentSpeed = selectedSpeed,
            isCadenceEnabled = sensorState.isEnabled,
            isRootAvailable = isRootAvailable,
            onSpeedChange = { speed ->
                selectedSpeed = speed
                // 每次调整都实时落盘，下次冷启动直接恢复。
                SimParamStore.saveSpeedKmh(context, speed)
                if (simState.status is com.mockrun.app.domain.model.SimulationStatus.Running ||
                    simState.status is com.mockrun.app.domain.model.SimulationStatus.Paused
                ) {
                    simulationViewModel.setSpeed(context, speed)
                }
            },
            onCadenceToggle = { enabled ->
                simulationViewModel.setCadenceEnabled(enabled, selectedSpeed)
            },
            onDismiss = { showRouteConfigDialog = false },
            mode = draftRouteMode,
            closingGapMeters = com.mockrun.app.domain.model.Route(
                name = "规划路线", waypoints = drawnWaypoints
            ).closingGapMeters,
            onModeChange = { newMode ->
                draftRouteMode = newMode
                selectedRoute?.let { mapViewModel.updateRouteMode(it, newMode) }
                if (routeBusy) simulationViewModel.setRouteMode(context, newMode)
            },
            cadenceMode = sensorState.cadenceMode,
            customSpm = sensorState.customCadence,
            onCadenceConfigChange = { cm, spm ->
                simulationViewModel.setCadenceMode(cm, spm, selectedSpeed)
            }
        )
    }

    if (showTrackScreen) {
        TrackRecordScreen(
            trackViewModel = trackViewModel,
            mapViewModel = mapViewModel,
            isPanelVisible = { showTrackScreen && pageActive.value && isTrackEntryVisible() },
            onClose = { showTrackScreen = false },
            onRouteCreated = { route ->
                mapViewModel.selectRoute(route) {
                    if (routeStage != RouteStage.RUNNING) routeStage = RouteStage.READY
                    showTrackScreen = false
                }
            }
        )
    }

    if (showSaveDialog) {
        var saving by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!saving) showSaveDialog = false },
            title = {
                Column {
                    GlassDialogWindowEffect(isLiquidGlass)
                    Text("保存路线", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            },
            containerColor = if (isLiquidGlass) {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            tonalElevation = 0.dp,
            text = {
                OutlinedTextField(
                    value = routeNameInput,
                    onValueChange = { routeNameInput = it },
                    enabled = !saving,
                    label = { Text("路线名称") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small
                )
            },
            confirmButton = {
                TextButton(enabled = !saving, onClick = {
                    if (saving) return@TextButton
                    saving = true
                    mapViewModel.saveCurrentRoute(routeNameInput, draftRouteMode) { ok ->
                        saving = false
                        if (ok) {
                            showSaveDialog = false
                            routeNameInput = ""
                        } else {
                            Toast.makeText(context, "路线未保存，请检查路线点和存储空间后重试", Toast.LENGTH_LONG).show()
                        }
                    }
                }) {
                    Text(if (saving) "保存中…" else "保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showSaveDialog = false }) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            shape = AppShapes.sheet
        )
    }

    // 收藏夹：右上角入口打开，内容随当前标签切换（定位=地点收藏，路线=航线收藏）
    if (showBookmarkSheet) {
        val isLocationTab = activeMapTab == MapTab.LOCATION
        LaunchedEffect(isLocationTab) {
            if (isLocationTab) mapViewModel.refreshBookmarkNames { lat, lon ->
                AddressResolver.lookupAddress(appContext, lat, lon)
            }
        }
        BookmarkBottomSheet(
            onRename = mapViewModel::renameRoute,
            kind = if (isLocationTab) BookmarkKind.LOCATION else BookmarkKind.TRACK,
            items = if (isLocationTab) bookmarkedLocations else savedTracks,
            selectedRouteId = selectedRoute?.id,
            randomOffsetSettings = bookmarkOffsetSettings,
            onRandomOffsetSettingsChange = { bookmarkOffsetSettings = it },
            onRandomOffsetSettingsChangeFinished = {
                BookmarkLocationOffset.save(context, bookmarkOffsetSettings)
            },
            onDismissRequest = { showBookmarkSheet = false },
            onSelect = { route ->
                val target = route.waypoints.firstOrNull()
                if (target != null) {
                    fun jumpToRouteOrLocation() {
                        showBookmarkSheet = false
                        hasUserTookOverCamera = true
                        val (selectedLat, selectedLon) = if (isLocationTab) {
                            BookmarkLocationOffset.resolve(
                                latitude = target.latitude,
                                longitude = target.longitude,
                                settings = bookmarkOffsetSettings
                            )
                        } else {
                            target.latitude to target.longitude
                        }
                        val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                        val (tLat, tLon) = if (isGcjMap) {
                            CoordinateConverter.wgs84ToGcj02(selectedLat, selectedLon)
                        } else {
                            selectedLat to selectedLon
                        }
                        mapViewRef?.let { mapView ->
                            skipNextMapCenterSync = true
                            updateCenterJob?.cancel()
                            mapView.controller.apply {
                                setZoom(16.5)
                                animateTo(GeoPoint(tLat, tLon))
                            }
                        }
                        if (isLocationTab) {
                            // 地点收藏只移动准星和定位目标，不改航线草稿。
                            locationAimingCoord = selectedLat to selectedLon
                            simulationViewModel.updateSelectedTarget(selectedLat, selectedLon)
                            Toast.makeText(
                                context,
                                if (bookmarkOffsetSettings.enabled) "已跳转到收藏地点（随机偏移）" else "已跳转到收藏地点",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            routeAimingCoord = selectedLat to selectedLon
                            if (routeStage != RouteStage.RUNNING) routeStage = RouteStage.READY
                            Toast.makeText(context, "已载入航线「${route.name}」", Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (isLocationTab) jumpToRouteOrLocation()
                    else mapViewModel.selectRoute(route, onSelected = ::jumpToRouteOrLocation)
                }
            },
            onDelete = { route -> mapViewModel.deleteRoute(route.id) }
        )
    }

    if (showSearchDialog) {
        SearchLocationDialog(
            mapViewModel = mapViewModel,
            onDismissRequest = { showSearchDialog = false },
            onSelectLocation = { lat, lon, name ->
                hasUserTookOverCamera = true
                val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(lat, lon) else lat to lon
                mapViewRef?.controller?.apply {
                    setZoom(16.5)
                    animateTo(GeoPoint(tLat, tLon))
                }
                setActiveAimingCoord(lat, lon)
                showSearchDialog = false
                Toast.makeText(context, "已定位至：$name", Toast.LENGTH_SHORT).show()
            },
            onSetAsOrigin = { lat, lon ->
                mapViewModel.setRoadOrigin(WayPoint(lat, lon))
                showSearchDialog = false
            },
            onSetAsDestination = { lat, lon ->
                mapViewModel.setRoadDestination(WayPoint(lat, lon))
                showSearchDialog = false
            },
            onDirectMock = { lat, lon ->
                ensurePermissionAndStart {
                    hasUserTookOverCamera = true
                    simulationViewModel.startPointMock(context, lat, lon)
                    val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                    val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(lat, lon) else lat to lon
                    mapViewRef?.controller?.apply {
                        setZoom(16.5)
                        animateTo(GeoPoint(tLat, tLon))
                    }
                    locationAimingCoord = lat to lon
                    simulationViewModel.updateSelectedTarget(lat, lon)
                    showSearchDialog = false
                    Toast.makeText(context, "已开启即时虚拟定位！", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showRoadRouteDialog) {
        RoadRouteDialog(
            mapViewModel = mapViewModel,
            simulationViewModel = simulationViewModel,
            realLocation = userRealLocation,
            selectedTapPoint = routeAimingCoord,
            pointMockLocation = pointMockLocation,
            onDismissRequest = { showRoadRouteDialog = false },
            onNavigateToOrigin = { lat, lon ->
                val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(lat, lon) else lat to lon
                mapViewRef?.controller?.apply {
                    setZoom(16.5)
                    animateTo(GeoPoint(tLat, tLon))
                }
            }
        )
    }

    if (showMapAppPickerSheet) {
        AppPickerBottomSheet(
            onDismissRequest = { showMapAppPickerSheet = false },
            existingRules = multiTargetRules,
            initialLatitude = locationAimingCoord.first,
            initialLongitude = locationAimingCoord.second,
            onAppSelected = { newRule ->
                hasUserTookOverCamera = true
                simulationViewModel.addOrUpdateMultiTargetRule(newRule)
                simulationViewModel.setActiveTargetKey(newRule.key)
                locationAimingCoord = newRule.latitude to newRule.longitude
                val isGcjMap = currentMapType != MapSourceType.OPEN_STREET_MAP
                val (tLat, tLon) = if (isGcjMap) CoordinateConverter.wgs84ToGcj02(newRule.latitude, newRule.longitude) else (newRule.latitude to newRule.longitude)
                mapViewRef?.controller?.animateTo(GeoPoint(tLat, tLon))
                Toast.makeText(context, "已为 ${newRule.appName} 添加独立定位分流", Toast.LENGTH_SHORT).show()
            },
            loadInstalledApps = { simulationViewModel.getInstalledUserApps() }
        )
    }

    permissionIssueDialogType?.let { issue ->
        PermissionGuideDialog(
            issueType = issue,
            onDismissRequest = { permissionIssueDialogType = null }
        )
    }
}

@Composable
private fun Modifier.mapPanelMotion(active: Boolean, route: Boolean, progress: State<Float>): Modifier {
    val visible by remember(route, progress) {
        derivedStateOf { if (route) progress.value > 0f else progress.value < 1f }
    }
    return zIndex(if (active) 1f else 0f)
        .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
        .layout { measurable, constraints ->
            val child = measurable.measure(constraints)
            val travel = 20.dp.toPx()
            layout(child.width, child.height) {
                if (active || visible) {
                    child.placeWithLayer(0, 0) {
                        val visibility = if (route) progress.value else 1f - progress.value
                        translationX = (if (route) travel else -travel) * (1f - visibility)
                        alpha = visibility
                    }
                }
            }
        }
}

@Composable
private fun rememberTabVisibility(): State<Boolean> =
    rememberUpdatedState(com.mockrun.app.ui.navigation.LocalTabActive.current)

private class MapOverlayCache {
    var key: List<Any?>? = null
    var runner: Marker? = null
}
