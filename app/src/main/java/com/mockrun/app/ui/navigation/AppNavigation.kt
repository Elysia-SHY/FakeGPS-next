package com.mockrun.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mockrun.app.ui.components.AndroidFloatingBottomBar
import com.mockrun.app.ui.components.AppUpdateDialog
import com.mockrun.app.ui.components.FloatingTabItem
import com.mockrun.app.feature.settings.SettingsScreen
import com.mockrun.app.feature.mock.LocationMockScreen
import com.mockrun.app.feature.map.MapScreen
import com.mockrun.app.feature.map.MapTab
import com.mockrun.app.feature.route.RouteLibraryScreen
import com.mockrun.app.feature.route.DraftReplacementDialog
import com.mockrun.app.feature.route.GpxSegmentChoice
import com.mockrun.app.feature.route.GpxSegmentPicker
import com.mockrun.app.core.designsystem.useLiquidGlass
import com.mockrun.app.core.designsystem.ScreenInsets
import com.mockrun.app.core.designsystem.AppBackground
import com.mockrun.app.core.designsystem.BackgroundThemeManager
import com.mockrun.app.core.designsystem.LocalGlassBackdrop
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import com.mockrun.app.ui.viewmodel.MapViewModel
import com.mockrun.app.ui.viewmodel.SimulationViewModel
import com.mockrun.app.core.data.repository.VersionSyncManager
import com.mockrun.app.core.data.repository.VersionSyncStatus
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Location : Screen("location", "定位", Icons.Default.Place)
    object Route : Screen("route", "路线", Icons.Default.Route)
    object Features : Screen("features", "功能", Icons.Default.Tune)
    object About : Screen("about", "设置", Icons.Default.Settings)
    object Library : Screen("library", "路线库", Icons.Default.Menu)

    // Backward-compatibility aliases
    object Map : Screen("location", "定位", Icons.Default.Place)
    object LocationMock : Screen("features", "功能", Icons.Default.Tune)
    object RouteSimulation : Screen("route", "路线", Icons.Default.Route)
}

@Composable
fun AppNavigation(
    mapViewModel: MapViewModel = hiltViewModel(),
    simulationViewModel: SimulationViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600

    val liquidGlassEnabled = useLiquidGlass()
    // Sample the map or wallpaper directly. Capturing the entire decorated page
    // here would replay both transitioning panes (including their blur passes).
    val mapBackdrop = if (liquidGlassEnabled) rememberLayerBackdrop() else null
    val atlasBackdrop = if (liquidGlassEnabled) rememberLayerBackdrop() else null

    val bottomBarPadding = ScreenInsets.bottomInset(extra = 6.dp)

    val navigationTabs = remember {
        listOf(
            FloatingTabItem(Screen.Location.route, Screen.Location.title, Screen.Location.icon),
            FloatingTabItem(Screen.Route.route, Screen.Route.title, Screen.Route.icon),
            FloatingTabItem(Screen.Features.route, Screen.Features.title, Screen.Features.icon),
            FloatingTabItem(Screen.About.route, Screen.About.title, Screen.About.icon)
        )
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var lastMapIndex by rememberSaveable { mutableIntStateOf(0) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var dockFocused by remember { mutableStateOf(false) }
    var showLibrarySubScreen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedTabIndex, showLibrarySubScreen) {
        // Leave hardware focus on the tab strip when a key selects a new tab.
        if (showLibrarySubScreen || !dockFocused) focus.clearFocus(force = true)
        if (showLibrarySubScreen) dockFocused = false
    }
    val importPreview by mapViewModel.gpxImportPreview.collectAsState()
    val replacement by mapViewModel.pendingDraftReplacement.collectAsState()
    val canRestoreDraft by mapViewModel.canRestoreDraft.collectAsState()
    val draftSnackbar = remember { SnackbarHostState() }
    fun restoreDraft() {
        mapViewModel.restorePreviousDraft {
            showLibrarySubScreen = false
            lastMapIndex = 1
            selectedTabIndex = 1
        }
    }
    LaunchedEffect(canRestoreDraft, replacement, importPreview) {
        if (canRestoreDraft && replacement == null && importPreview == null) {
            val selected = draftSnackbar.showSnackbar(
                message = "原路线草稿可恢复一次",
                actionLabel = "恢复草稿",
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (selected == SnackbarResult.ActionPerformed) restoreDraft()
        }
    }

    val updateStatus by VersionSyncManager.status
    val showUpdatePrompt by VersionSyncManager.showUpdatePrompt

    LaunchedEffect(Unit) {
        BackgroundThemeManager.initialize(context)
        VersionSyncManager.checkForUpdates(force = false)
    }

    // Android back handler
    BackHandler(enabled = showLibrarySubScreen || selectedTabIndex != 0) {
        if (showLibrarySubScreen) {
            showLibrarySubScreen = false
        } else {
            lastMapIndex = 0
            selectedTabIndex = 0
        }
    }

    CompositionLocalProvider(
        LocalLiquidGlassEnabled provides liquidGlassEnabled,
        LocalGlassBackdrop provides mapBackdrop
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            // Share a single decoded wallpaper across Features and Settings.
            if (atlasBackdrop != null) {
                Box(Modifier.fillMaxSize().layerBackdrop(atlasBackdrop)) { AppBackground() }
            }
            val destination = if (selectedTabIndex < 2) 0 else selectedTabIndex
            TabPane(0, destination) {
                MapScreen(
                    mapViewModel = mapViewModel,
                    simulationViewModel = simulationViewModel,
                    sharedMapBackdrop = mapBackdrop,
                    initialTab = if (lastMapIndex == 0) MapTab.LOCATION else MapTab.ROUTE,
                    isTablet = isTablet,
                    bottomBarPadding = bottomBarPadding,
                    onNavigateToLibrary = { showLibrarySubScreen = true },
                    isTrackEntryVisible = { selectedTabIndex == 1 && !showLibrarySubScreen },
                    onRestoreDraft = if (canRestoreDraft) ::restoreDraft else null
                )
            }
            TabPane(2, destination) {
                LocationMockScreen(
                    simulationViewModel = simulationViewModel,
                    onNavigateToMap = { lastMapIndex = 0; selectedTabIndex = 0 },
                    sharedGlassBackdrop = atlasBackdrop
                )
            }
            TabPane(3, destination) {
                SettingsScreen(
                    onNavigateToLibrary = { showLibrarySubScreen = true },
                    sharedGlassBackdrop = atlasBackdrop
                )
            }
        }

            // Sub-screen overlay: Route Library
            AnimatedVisibility(
                visible = showLibrarySubScreen,
                enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeIn(animationSpec = tween(280)),
                exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeOut(animationSpec = tween(280))
            ) {
                RouteLibraryScreen(
                    mapViewModel = mapViewModel,
                    onRouteSelected = {
                        showLibrarySubScreen = false
                        lastMapIndex = 1
                        selectedTabIndex = 1
                    },
                    isLibraryVisible = { showLibrarySubScreen }
                )
            }

            // Floating Bottom Bar (Synchronized with tabPosition in real-time)
            //
            if (!showLibrarySubScreen) {
                AndroidFloatingBottomBar(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    tabs = navigationTabs,
                    backdrop = if (selectedTabIndex < 2) mapBackdrop else atlasBackdrop,
                    currentPosition = selectedTabIndex.toFloat(),
                    onDockFocusChanged = { dockFocused = it },
                    onTabSelected = { targetIndex ->
                        if (targetIndex <= 1) lastMapIndex = targetIndex
                        selectedTabIndex = targetIndex
                    }
                )
            }

            if (canRestoreDraft && replacement == null && importPreview == null) {
                SnackbarHost(
                    hostState = draftSnackbar,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = ScreenInsets.bottomInset(includeBottomBar = !showLibrarySubScreen))
                )
            }

            val pending = replacement
            val imported = importPreview
            if (pending != null) {
                DraftReplacementDialog(
                    operation = pending.label,
                    isRestore = pending.isRestore,
                    onConfirm = { mapViewModel.confirmDraftReplacement(pending.requestId) },
                    onCancel = { mapViewModel.cancelDraftReplacement(pending.requestId) }
                )
            } else if (imported != null) {
                GpxSegmentPicker(
                    requestId = imported.requestId,
                    segments = remember(imported) {
                        imported.segments.map { GpxSegmentChoice(it.index, it.name, it.pointCount) }
                    },
                    standaloneWaypointCount = imported.standaloneWaypointCount,
                    onSelect = { mapViewModel.acceptGpxSegment(it, imported.requestId) },
                    onCancel = { mapViewModel.cancelGpxImport(imported.requestId) }
                )
            }

            // In-app Update Prompt Dialog
            //
            // 必须先取一次快照再判定 —— updateStatus 是 `by` 委托的 State，
            // 由 VersionSyncManager.checkForUpdates() 在 IO 协程上写入。
            // 直接写 `if (updateStatus is HasUpdate) { ... updateStatus as HasUpdate }`
            // 是两次独立读取：判定通过后、强转之前若状态被改写（例如用户点了
            // 「检查更新」触发新一轮 checkForUpdates，状态回到 Checking），
            // 强转即抛 ClassCastException，崩在导航层的组合期 —— 整个界面挂掉。
            //
            // 这个问题一直存在，只是原先走 GitHub API，国内超时后状态停在
            // Error 分支，很难命中；改为自有服务器后响应从 10 秒降到毫秒级，
            // Idle -> Checking -> HasUpdate 快速连续翻转，才稳定触发。
            val statusSnapshot = updateStatus
            if (showUpdatePrompt && statusSnapshot is VersionSyncStatus.HasUpdate) {
                AppUpdateDialog(
                    info = statusSnapshot.info,
                    onDismiss = { VersionSyncManager.dismissUpdatePrompt() }
                )
            }
    }
    }
}
