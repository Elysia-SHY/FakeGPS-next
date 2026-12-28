package com.mockrun.app.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mockrun.app.core.data.parser.GpxParser
import com.mockrun.app.core.data.parser.GpxWriter
import com.mockrun.app.core.data.LastMockSelectionStore
import com.mockrun.app.core.data.repository.RouteRepository
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import com.mockrun.app.util.Diag
import com.mockrun.app.util.DiagnosticJournal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

import com.mockrun.app.core.location.LocationSearchService
import com.mockrun.app.core.location.BookmarkNames
import com.mockrun.app.core.location.MapResponseTooLarge
import com.mockrun.app.core.location.MapSearchUnavailable
import com.mockrun.app.core.location.SearchResultItem
import com.mockrun.app.core.location.RoadRoutingHelper
import com.mockrun.app.core.location.RoadRouteResult
import com.mockrun.app.core.location.RoadMode

@HiltViewModel
class MapViewModel @Inject constructor(
    private val routeRepository: RouteRepository,
    private val gpxParser: GpxParser,
    private val lastMockSelectionStore: LastMockSelectionStore
) : ViewModel() {

    private val _drawnWaypoints = MutableStateFlow<List<WayPoint>>(emptyList())
    val drawnWaypoints: StateFlow<List<WayPoint>> = _drawnWaypoints.asStateFlow()

    private val _selectedRoute = MutableStateFlow<Route?>(null)
    val selectedRoute: StateFlow<Route?> = _selectedRoute.asStateFlow()

    init {
        // 路线航点 / 起终点 / 已规划路线**不跨会话恢复**：冷启动一律清空，
        // 只有「模拟参数设置页」的参数会持久化（见 SimParamStore / CadencePrefs）。
        // 这里同时把磁盘上可能残留的历史路线抹掉，避免旧版本写入的数据再次被读回。
        lastMockSelectionStore.saveRoute(null)
        _drawnWaypoints.value = emptyList()
        _selectedRoute.value = null
    }

    val savedRoutes: StateFlow<List<Route>> = routeRepository.routes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- 收藏夹的两类派生视图 ----
    // 收藏地点由 saveLocationPoint() 以单点 Route 入库，而航线（手绘、GPX 导入、
    // 沿路规划）以及路线库的保存入口都要求至少 2 个航点，所以用航点数即可稳定
    // 区分「地点收藏」与「航线收藏」，无需给 RouteEntity 增加类型列与迁移。
    /** 地点收藏：定位标签的收藏夹内容。 */
    val bookmarkedLocations: StateFlow<List<Route>> = savedRoutes
        .map { routes -> routes.filter { it.waypoints.size == 1 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 航线收藏：路线标签（路线模拟）的收藏夹内容。 */
    val savedTracks: StateFlow<List<Route>> = savedRoutes
        .map { routes -> routes.filter { it.waypoints.size >= 2 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- Location Search State ----
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResultItem>>(emptyList())
    val searchResults: StateFlow<List<SearchResultItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val searchRequestGate = SearchRequestGate()
    private var searchJob: Job? = null

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun performSearch(query: String) = requestLocationSearch(query, LocationSearchService::search)

    internal fun requestLocationSearch(query: String, load: suspend (String) -> List<SearchResultItem>) {
        _searchQuery.value = query
        val requestToken = searchRequestGate.next()
        searchJob?.cancel()
        _searchError.value = null
        _searchResults.value = emptyList()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _isSearching.value = false
            return
        }
        _isSearching.value = true
        searchJob = viewModelScope.launch {
            try {
                delay(250)
                val items = load(trimmed)
                if (searchRequestGate.isLatest(requestToken)) {
                    _searchResults.value = items
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (tooLarge: MapResponseTooLarge) {
                if (searchRequestGate.isLatest(requestToken)) _searchError.value = "搜索结果太大，请缩小搜索范围"
            } catch (unavailable: MapSearchUnavailable) {
                if (searchRequestGate.isLatest(requestToken)) _searchError.value = "地点搜索暂不可用，请检查网络后重试"
            } finally {
                if (searchRequestGate.isLatest(requestToken)) {
                    _isSearching.value = false
                }
            }
        }
    }

    fun clearSearch() {
        searchRequestGate.invalidate()
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _searchError.value = null
        _isSearching.value = false
    }

    internal class SearchRequestGate {
        private var generation = 0L

        fun next(): Long = ++generation

        fun invalidate() {
            generation++
        }

        fun isLatest(token: Long): Boolean = token == generation
    }

    // ---- Two-Point Road Routing State ----
    private val _roadOrigin = MutableStateFlow<WayPoint?>(null)
    val roadOrigin: StateFlow<WayPoint?> = _roadOrigin.asStateFlow()

    private val _roadDestination = MutableStateFlow<WayPoint?>(null)
    val roadDestination: StateFlow<WayPoint?> = _roadDestination.asStateFlow()

    private val _roadMode = MutableStateFlow(RoadMode.DRIVING)
    val roadMode: StateFlow<RoadMode> = _roadMode.asStateFlow()

    private val _isCalculatingRoute = MutableStateFlow(false)
    val isCalculatingRoute: StateFlow<Boolean> = _isCalculatingRoute.asStateFlow()

    private val _calculatedRoadResult = MutableStateFlow<RoadRouteResult?>(null)
    val calculatedRoadResult: StateFlow<RoadRouteResult?> = _calculatedRoadResult.asStateFlow()

    // Requests can return after a manual edit, selection, import, or clear. A canceled
    // blocking network read need not immediately stop, so also invalidate its token.
    private val draftGate = SearchRequestGate()
    private var draftVersion = 0L
    private var roadJob: Job? = null
    private var importJob: Job? = null
    private var saveJob: Job? = null

    data class DraftReplacement(val label: String, val requestId: Long, val isRestore: Boolean)
    data class GpxSegmentPreview(val index: Int, val name: String, val pointCount: Int)
    data class GpxImportPreview(
        val requestId: Long,
        val segments: List<GpxSegmentPreview>,
        val standaloneWaypointCount: Int
    )

    private data class DraftSnapshot(
        val points: List<WayPoint>,
        val route: Route?,
        val origin: WayPoint?,
        val destination: WayPoint?,
        val roadMode: RoadMode,
        val roadResult: RoadRouteResult?
    )
    private data class GpxSelection(
        val request: Long,
        val options: List<Route>,
        val onFailure: (String) -> Unit,
        val onParsed: ((Int) -> Unit)?
    )

    private val _pendingDraftReplacement = MutableStateFlow<DraftReplacement?>(null)
    val pendingDraftReplacement: StateFlow<DraftReplacement?> = _pendingDraftReplacement.asStateFlow()
    private var applyDraftReplacement: (() -> Unit)? = null
    private var previousDraft: DraftSnapshot? = null
    private val _canRestoreDraft = MutableStateFlow(false)
    val canRestoreDraft: StateFlow<Boolean> = _canRestoreDraft.asStateFlow()
    private var pendingGpxSelection: GpxSelection? = null
    private val _gpxImportPreview = MutableStateFlow<GpxImportPreview?>(null)
    val gpxImportPreview: StateFlow<GpxImportPreview?> = _gpxImportPreview.asStateFlow()

    /** External conversions may select their result only if the draft is unchanged. */
    fun captureDraftToken(): Long = draftVersion
    fun isDraftCurrent(token: Long): Boolean = draftVersion == token

    private fun invalidateDraftRequests(clearRoadResult: Boolean = true) {
        draftVersion++
        draftGate.invalidate()
        roadJob?.cancel()
        importJob?.cancel()
        clearGpxSelection()
        cancelDraftReplacement()
        if (clearRoadResult) _calculatedRoadResult.value = null
        _isCalculatingRoute.value = false
    }

    private fun currentDraft() = DraftSnapshot(
        _drawnWaypoints.value, _selectedRoute.value, _roadOrigin.value, _roadDestination.value,
        _roadMode.value, _calculatedRoadResult.value
    )

    private fun protectDraft(label: String, isRestore: Boolean = false, proceed: (DraftSnapshot?) -> Unit) {
        val before = currentDraft()
        val unsaved = before.points.isNotEmpty() && (before.route?.id ?: 0L) <= 0L
        if (!unsaved) {
            proceed(null)
            return
        }
        val token = captureDraftToken()
        applyDraftReplacement = {
            if (isDraftCurrent(token)) proceed(before)
        }
        _pendingDraftReplacement.value = DraftReplacement(label, token, isRestore)
    }

    fun confirmDraftReplacement(requestId: Long? = null) {
        if (requestId != null && _pendingDraftReplacement.value?.requestId != requestId) return
        val action = applyDraftReplacement
        cancelDraftReplacement()
        action?.invoke()
    }

    fun cancelDraftReplacement(requestId: Long? = null) {
        if (requestId != null && _pendingDraftReplacement.value?.requestId != requestId) return
        applyDraftReplacement = null
        _pendingDraftReplacement.value = null
    }

    private fun rememberReplacedDraft(snapshot: DraftSnapshot?) {
        if (snapshot != null) {
            previousDraft = snapshot
            _canRestoreDraft.value = true
        }
    }

    fun restorePreviousDraft(onRestored: () -> Unit = {}) {
        val restore = previousDraft ?: return
        invalidateDraftRequests(clearRoadResult = false)
        protectDraft("恢复上一份草稿", isRestore = true) {
            previousDraft = null
            _canRestoreDraft.value = false
            _roadOrigin.value = restore.origin
            _roadDestination.value = restore.destination
            _roadMode.value = restore.roadMode
            setDraft(restore.route, restore.points, restore.roadResult)
            onRestored()
        }
    }

    private fun setDraft(route: Route?, points: List<WayPoint>, roadResult: RoadRouteResult? = null) {
        draftVersion++
        _selectedRoute.value = route
        _drawnWaypoints.value = points
        _calculatedRoadResult.value = roadResult
    }

    fun setRoadOrigin(wayPoint: WayPoint?) {
        if (wayPoint != _roadOrigin.value) invalidateDraftRequests()
        _roadOrigin.value = wayPoint
    }

    fun setRoadDestination(wayPoint: WayPoint?) {
        if (wayPoint != _roadDestination.value) invalidateDraftRequests()
        _roadDestination.value = wayPoint
    }

    fun setRoadMode(mode: RoadMode) {
        if (mode != _roadMode.value) invalidateDraftRequests()
        _roadMode.value = mode
    }

    fun calculateRoadRoute(
        onFailure: (String) -> Unit = {},
        onSuccess: (RoadRouteResult) -> Unit = {}
    ) {
        val orig = _roadOrigin.value ?: return
        val dest = _roadDestination.value ?: return
        val mode = _roadMode.value
        requestRoadRoute(onFailure, onSuccess) {
            RoadRoutingHelper.calculateRoute(
                originLat = orig.latitude,
                originLon = orig.longitude,
                destLat = dest.latitude,
                destLon = dest.longitude,
                mode = mode
            )
        }
    }

    internal fun requestRoadRoute(
        onFailure: (String) -> Unit,
        onSuccess: (RoadRouteResult) -> Unit,
        load: suspend () -> RoadRouteResult?
    ) {
        invalidateDraftRequests(clearRoadResult = false)
        val request = draftGate.next()
        _isCalculatingRoute.value = true
        roadJob = viewModelScope.launch {
            val result = try {
                load()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (tooLarge: MapResponseTooLarge) {
                if (draftGate.isLatest(request)) onFailure("规划结果太大，请缩短起终点距离后重试")
                return@launch
            } catch (e: Exception) {
                Diag.w(TAG, "plan road route: ${e.javaClass.simpleName}")
                null
            } finally {
                if (draftGate.isLatest(request)) _isCalculatingRoute.value = false
            }
            if (!draftGate.isLatest(request)) return@launch
            if (result == null || result.waypoints.size < 2) {
                onFailure("未能规划路线，请检查网络和起终点后重试")
                return@launch
            }
            val route = Route(
                name = "沿路规划 (${result.mode.label} ${result.distanceKm.format(1)}km)",
                waypoints = result.waypoints
            )
            protectDraft("载入沿路规划结果") { previous ->
                rememberReplacedDraft(previous)
                setDraft(route, result.waypoints, result)
                onSuccess(result)
            }
        }
    }

    fun clearRoadRoute() {
        invalidateDraftRequests()
        _roadOrigin.value = null
        _roadDestination.value = null
    }

    private fun Double.format(decimals: Int): String = "%.${decimals}f".format(this)

    fun addWaypoint(latitude: Double, longitude: Double) {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        val newPoint = WayPoint(latitude, longitude)
        _drawnWaypoints.update { it + newPoint }
        updateSelectedRouteFromDrawn()
    }

    fun removeLastWaypoint() {
        if (_drawnWaypoints.value.isEmpty()) return
        _drawnWaypoints.update { it.dropLast(1) }
        updateSelectedRouteFromDrawn()
    }

    fun removeWaypoint(index: Int) {
        if (index !in _drawnWaypoints.value.indices) return
        _drawnWaypoints.update { points -> points.filterIndexed { i, _ -> i != index } }
        updateSelectedRouteFromDrawn()
    }

    fun reverseWaypoints() {
        if (_drawnWaypoints.value.size < 2) return
        _drawnWaypoints.update { it.reversed() }
        updateSelectedRouteFromDrawn()
    }

    fun clearWaypoints(onCleared: () -> Unit = {}) {
        invalidateDraftRequests(clearRoadResult = false)
        protectDraft("清空当前路线") { previous ->
            rememberReplacedDraft(previous)
            setDraft(null, emptyList())
            onCleared()
        }
    }

    private fun clearDeletedRoute() {
        invalidateDraftRequests()
        setDraft(null, emptyList())
    }

    fun selectRoute(route: Route, onSelected: () -> Unit = {}) {
        if (route.waypoints.size < 2) return
        if (_selectedRoute.value == route && _drawnWaypoints.value == route.waypoints) {
            onSelected()
            return
        }
        invalidateDraftRequests(clearRoadResult = false)
        protectDraft("载入「${route.name}」") { previous ->
            rememberReplacedDraft(previous)
            setDraft(route, route.waypoints)
            onSelected()
        }
    }

    fun saveCurrentRoute(
        name: String,
        mode: RouteMode = _selectedRoute.value?.mode ?: RouteMode.ONE_WAY,
        onResult: (Boolean) -> Unit = {}
    ) {
        val points = _drawnWaypoints.value
        if (points.size < 2 || saveJob?.isActive == true) {
            onResult(false)
            return
        }
        val selected = _selectedRoute.value
        saveJob = viewModelScope.launch {
            val route = Route(name = name.ifBlank { "未命名路线" }, waypoints = points, mode = mode,
                sourceTrackId = selected?.sourceTrackId)
            val id = runDataOperation("save route") { routeRepository.saveRoute(route) }
            val saved = id != null && id > 0L
            // Saving a snapshot must not revert a draft edited while Room was writing.
            if (id != null && saved && _selectedRoute.value === selected && _drawnWaypoints.value === points) {
                draftVersion++
                cancelDraftReplacement()
                _selectedRoute.value = route.copy(id = id)
            }
            onResult(saved)
        }
    }

    /**
     * 收藏地图上的单个地点。
     *
     * 首页（定位标签）的「收藏此点」作用于十字准星上的当前坐标，此时用户从未绘制过
     * 航线，[_drawnWaypoints] 恒为空。复用 [saveCurrentRoute] 会在其 `size < 2`
     * 守卫处静默返回，导致收藏动作既不落库也不报错。收藏语义本就是单点，
     * 因此这里直接以单点构造 Route 入库，并回传真实结果供 UI 展示。
     *
     * @param onResult 在主线程回调是否入库成功；返回 false 表示坐标非法或写库失败。
     */
    fun saveLocationPoint(
        latitude: Double,
        longitude: Double,
        resolve: suspend (Double, Double) -> String?,
        onResult: (Boolean) -> Unit = {}
    ) {
        if (latitude.isNaN() || longitude.isNaN() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            Diag.w(TAG, "saveLocationPoint rejected invalid coords")
            onResult(false)
            return
        }
        viewModelScope.launch {
            val route = Route(
                name = BookmarkNames.pending(latitude, longitude),
                waypoints = listOf(WayPoint(latitude, longitude))
            )
            val savedId = runDataOperation("persist bookmark") { routeRepository.saveRoute(route) }
            onResult(savedId != null && savedId > 0L)
            if (savedId != null && savedId > 0L) fillAddress(route.copy(id = savedId), resolve)
        }
    }

    // One snapshot per opening. Room notifications from our own writes must not restart the batch.
    suspend fun refreshBookmarkNames(resolve: suspend (Double, Double) -> String?) {
        val pending = runDataOperation("read bookmarks") {
            withContext(Dispatchers.Default) { routeRepository.routes.first().filter(BookmarkNames::needsAddress) }
        } ?: return
        for (route in pending) {
            if (runDataOperation("read bookmark") { routeRepository.getRoute(route.id) } == route) {
                fillAddress(route, resolve)
            }
        }
    }

    private suspend fun fillAddress(route: Route, resolve: suspend (Double, Double) -> String?) {
        val point = route.waypoints.single()
        val address = runDataOperation("收藏地址解析") {
            BookmarkNames.address(resolve(point.latitude, point.longitude))
        }
        DiagnosticJournal.mark(TAG, "收藏地址解析", if (address == null) "FAILED" else "OK")
        if (address == null) return
        val changed = runDataOperation("收藏地名补全") {
            routeRepository.fillBookmarkName(route, BookmarkNames.resolved(address))
        }
        DiagnosticJournal.mark(TAG, "收藏地名补全", when (changed) {
            true -> "OK"
            false -> "CANCELLED"
            null -> "FAILED"
        })
    }

    fun renameRoute(route: Route, newName: String) {
        if (route.id <= 0L || newName.isBlank()) return
        viewModelScope.launch {
            if (runDataOperation("rename route") { routeRepository.renameRoute(route.id, newName) } == true) {
                _selectedRoute.update { if (it?.id == route.id) it.copy(name = newName) else it }
            }
        }
    }

    /** 切换路线运行方式（单程 / 折返 / 环形）。 */
    fun updateRouteMode(route: Route, mode: RouteMode) {
        if (route.id == 0L) {
            if (_selectedRoute.value === route && route.mode != mode) {
                draftVersion++
                cancelDraftReplacement()
                _selectedRoute.value = route.copy(mode = mode)
            }
            return
        }
        viewModelScope.launch {
            if (runDataOperation("change route mode") { routeRepository.setRouteMode(route.id, mode) } == true) {
                _selectedRoute.update { if (it?.id == route.id) it.copy(mode = mode) else it }
            }
        }
    }

    fun deleteRoute(id: Long) {
        viewModelScope.launch {
            runDataOperation("delete route") { routeRepository.deleteRoute(id) } ?: return@launch
            if (_selectedRoute.value?.id == id) {
                clearDeletedRoute()
            }
        }
    }

    /** Parse on IO and publish only after a successful insert. Keep the old draft on failure. */
    fun importGpx(
        context: Context,
        uri: Uri,
        defaultName: String = "导入路线",
        onFailure: ((String) -> Unit)? = null,
        onParsed: ((Int) -> Unit)? = null
    ) {
        DiagnosticJournal.mark(TAG, "GPX 导入开始", "REQUESTED")
        val resolver = context.applicationContext.contentResolver
        invalidateDraftRequests(clearRoadResult = false)
        val request = draftGate.next()
        fun fail(message: String, count: Int = 0) {
            if (!draftGate.isLatest(request)) return
            DiagnosticJournal.mark(TAG, "GPX 导入完成", "FAILED", count)
            if (onFailure != null) onFailure(message) else onParsed?.invoke(count)
        }
        importJob = viewModelScope.launch {
            val document = try {
                withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use(gpxParser::readDocument)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: GpxParser.InvalidGpx) {
                fail(invalid.message ?: "GPX 数据无效")
                return@launch
            } catch (e: Exception) {
                Diag.w(TAG, "GPX read failed: ${e.javaClass.simpleName}")
                null
            }
            if (!draftGate.isLatest(request)) return@launch
            if (document == null) {
                fail("无法读取 GPX，请检查文件格式和读取权限")
                return@launch
            }
            if (document.segments.none { it.points.size >= 2 }) {
                val count = document.segments.singleOrNull()?.points?.size ?: 0
                fail(if (document.segments.isEmpty() && document.standaloneWaypoints.isNotEmpty()) {
                    "GPX 只包含独立地点，没有可导入的路线"
                } else {
                    "GPX 没有至少包含 2 个航点的单独路线或轨迹段"
                }, count)
                return@launch
            }
            val options = document.segments.mapIndexed { index, segment ->
                val fallback = document.name ?: defaultName
                val label = if (segment.kind == GpxParser.SegmentKind.TRACK) "轨迹" else "路线"
                val base = segment.name ?: if (document.segments.size == 1 || segment.partNumber != null) {
                    fallback
                } else "$fallback · $label ${index + 1}"
                val name = segment.partNumber?.let { "$base · 轨迹段 $it" } ?: base
                Route(name = name, waypoints = segment.points)
            }
            val selection = GpxSelection(request, options, { fail(it) }, onParsed)
            if (options.size == 1 && document.standaloneWaypoints.isEmpty()) {
                saveGpxSelection(selection, 0)
            } else {
                pendingGpxSelection = selection
                _gpxImportPreview.value = GpxImportPreview(
                    request,
                    options.mapIndexed { index, route -> GpxSegmentPreview(index, route.name, route.waypoints.size) },
                    document.standaloneWaypoints.size
                )
            }
        }
    }

    fun acceptGpxSegment(index: Int, requestId: Long? = null) {
        val selection = pendingGpxSelection ?: return
        if (requestId != null && selection.request != requestId) return
        val route = selection.options.getOrNull(index) ?: return
        if (!draftGate.isLatest(selection.request) || route.waypoints.size < 2) return
        clearGpxSelection()
        saveGpxSelection(selection, index)
    }

    fun cancelGpxImport(requestId: Long? = null) {
        if (requestId != null && _gpxImportPreview.value?.requestId != requestId) return
        if (pendingGpxSelection != null) invalidateDraftRequests(clearRoadResult = false)
    }

    private fun clearGpxSelection() {
        pendingGpxSelection = null
        _gpxImportPreview.value = null
    }

    private fun saveGpxSelection(selection: GpxSelection, index: Int) {
        val route = selection.options[index]
        protectDraft("导入「${route.name}」") { previous ->
            importJob = viewModelScope.launch { persistGpxSelection(selection, route, previous) }
        }
    }

    private suspend fun persistGpxSelection(
        selection: GpxSelection, route: Route, previous: DraftSnapshot?
    ) {
        if (!draftGate.isLatest(selection.request)) return
        val id = try {
            routeRepository.saveRoute(route)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: RouteRepository.RouteTooLargeException) {
            selection.onFailure(e.message ?: "路线数据过大，请分段导入")
            return
        } catch (e: Exception) {
            Diag.w(TAG, "GPX save failed", e)
            -1L
        }
        if (!draftGate.isLatest(selection.request)) return
        if (id <= 0L) {
            selection.onFailure("GPX 保存失败，请检查存储空间后重试")
            return
        }
        rememberReplacedDraft(previous)
        setDraft(route.copy(id = id), route.waypoints)
        DiagnosticJournal.mark(TAG, "GPX 导入完成", "OK", route.waypoints.size)
        selection.onParsed?.invoke(route.waypoints.size)
    }

    fun exportRouteToGpx(route: Route): String = GpxWriter.asString(route)

    suspend fun exportRouteFile(cacheDir: File, route: Route): File =
        withContext(Dispatchers.IO) { GpxWriter.toCache(cacheDir, route) }

    private suspend fun <T> runDataOperation(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Diag.w(TAG, operation, e)
        null
    }

    private fun updateSelectedRouteFromDrawn() {
        invalidateDraftRequests()
        val points = _drawnWaypoints.value
        if (points.size >= 2) {
            _selectedRoute.value = Route(
                name = "自定义绘制路线",
                waypoints = points,
                mode = _selectedRoute.value?.mode ?: RouteMode.ONE_WAY
            )
        } else {
            _selectedRoute.value = null
        }
    }

    private companion object {
        private const val TAG = "MapViewModel"
    }
}
