package com.mockrun.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.mockrun.app.core.data.LastMockSelectionStore
import com.mockrun.app.core.data.db.RouteDao
import com.mockrun.app.core.data.db.RouteDatabase
import com.mockrun.app.core.data.db.RouteEntity
import com.mockrun.app.core.data.parser.GpxParser
import com.mockrun.app.core.data.repository.RouteRepository
import com.mockrun.app.core.location.RoadMode
import com.mockrun.app.core.location.AddressResolver
import com.mockrun.app.core.location.BookmarkNames
import com.mockrun.app.core.location.RoadRouteResult
import com.mockrun.app.core.location.MapResponseTooLarge
import com.mockrun.app.core.location.MapSearchUnavailable
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MapDraftTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var context: Context
    private lateinit var db: RouteDatabase
    private val original = Route(name = "原草稿", waypoints = listOf(
        WayPoint(11.0, 12.0), WayPoint(13.0, 14.0)
    ), sourceTrackId = 11L)

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RouteDatabase::class.java).build()
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun model(dao: RouteDao = db.routeDao()) = MapViewModel(
        RouteRepository(dao, Gson()), GpxParser(), LastMockSelectionStore(context)
    ).apply { selectRoute(original) }

    private val legacy = Route(name = "收藏地点: 31.1235, 121.6543",
        waypoints = listOf(WayPoint(31.123456, 121.654321)))

    @Test fun onlyMatchingSinglePointCoordinatesAreEligible() {
        for (name in listOf(legacy.name, "31.123456,121.654321", "收藏地点：31.123456，121.654321",
            "收藏地点: 31,1235, 121,6543")) {
            assertTrue(name, BookmarkNames.needsAddress(legacy.copy(name = name)))
        }
        for (name in listOf("我家", "收藏地点: 图书馆", "31.1235, 121.6544", "旅行 31.1235, 121.6543")) {
            assertFalse(name, BookmarkNames.needsAddress(legacy.copy(name = name)))
        }
        assertFalse(BookmarkNames.needsAddress(original.copy(name = legacy.name)))
    }

    @Test fun failedLookupsRetryAndNearbyPointsDoNotShareNames() = runBlocking {
        suspend fun lookup(result: String?) = AddressResolver.cachedLookup(-32.123456, 115.654321) { result }
        assertNull(lookup(null))
        assertNull(lookup("-32.1235, 115.6543"))
        assertEquals("甲", lookup("甲"))
        assertEquals("甲", lookup("不应覆盖"))
        assertEquals("乙", AddressResolver.cachedLookup(-32.123457, 115.654321) { "乙" })
    }

    @Test fun legacyRetryPreservesMetadataAndIgnoresCustomAndTracks() = runBlocking {
        val repo = RouteRepository(db.routeDao(), Gson())
        val vm = model()
        val id = repo.saveRoute(legacy)
        val custom = repo.saveRoute(legacy.copy(name = "我家"))
        val track = repo.saveRoute(original)
        vm.refreshBookmarkNames { _, _ -> null }
        val row = db.routeDao().getRouteById(id)!!
        assertEquals(legacy.name, row.name)
        var calls = 0
        vm.refreshBookmarkNames { lat, lon ->
            calls++
            assertEquals(legacy.waypoints.single(), WayPoint(lat, lon))
            "图书馆"
        }
        vm.refreshBookmarkNames { _, _ -> error("already resolved") }
        assertEquals(1, calls)
        assertEquals(row.copy(name = "收藏地点: 图书馆"), db.routeDao().getRouteById(id))
        assertEquals("我家", repo.getRoute(custom)?.name)
        assertEquals(original.copy(id = track), repo.getRoute(track))
    }

    @Test fun lateNamesCannotUndoRenameDeleteOrReplacement() = runBlocking {
        val repo = RouteRepository(db.routeDao(), Gson())
        val vm = model()
        val id = repo.saveRoute(legacy)
        vm.refreshBookmarkNames { _, _ -> repo.renameRoute(id, "自定义"); "错误" }
        assertEquals("自定义", repo.getRoute(id)?.name)
        repo.renameRoute(id, legacy.name)
        val moved = legacy.copy(id = id, waypoints = listOf(WayPoint(31.123457, 121.654321)))
        vm.refreshBookmarkNames { _, _ -> repo.updateRoute(moved); "错误" }
        assertEquals(moved, repo.getRoute(id))
        vm.refreshBookmarkNames { _, _ -> repo.deleteRoute(id); "错误" }
        assertNull(repo.getRoute(id))
    }

    @Test fun newPointPersistsBeforeLookupAndUsesItsOwnCoordinates() = runBlocking {
        val vm = model()
        val saved = CompletableDeferred<Boolean>()
        val release = CompletableDeferred<Unit>()
        val repo = RouteRepository(db.routeDao(), Gson())
        vm.saveLocationPoint(-23.456789, 120.012345, { lat, lon ->
            release.await()
            if (lat == -23.456789 && lon == 120.012345) "新地点" else "错误"
        }) { saved.complete(it) }
        assertTrue(withTimeout(5000) { saved.await() })
        val before = repo.routes.first().single()
        assertTrue(BookmarkNames.needsAddress(before))
        release.complete(Unit)
        val after = withTimeout(5000) { repo.routes.first { it.single().name != before.name }.single() }
        assertEquals(before.copy(name = "收藏地点: 新地点"), after)
    }

    @Test fun latePlanningResultAfterManualEditDoesNotReplaceDraftOrNotifyUser() {
        val vm = model()
        lateinit var pending: Continuation<RoadRouteResult?>
        var notified = false
        vm.requestRoadRoute({ notified = true }, { notified = true }) {
            suspendCoroutine { pending = it }
        }
        assertTrue(vm.isCalculatingRoute.value)
        val beforeEdit = vm.captureDraftToken()
        vm.reverseWaypoints()
        pending.resume(RoadRouteResult(1.0, 5.0, original.waypoints, RoadMode.DRIVING))
        assertEquals(original.waypoints.reversed(), vm.drawnWaypoints.value)
        assertFalse(vm.isCalculatingRoute.value)
        assertNull(vm.calculatedRoadResult.value)
        assertFalse(vm.isDraftCurrent(beforeEdit))
        assertFalse(notified)
    }

    @Test fun oldRequestCannotDismissANewerLoadingStateAndOfflineFailureKeepsDraft() {
        val vm = model()
        lateinit var old: Continuation<RoadRouteResult?>
        lateinit var latest: Continuation<RoadRouteResult?>
        var failures = 0
        vm.requestRoadRoute({ failures++ }, {}) { suspendCoroutine { old = it } }
        vm.requestRoadRoute({ failures++ }, {}) { suspendCoroutine { latest = it } }
        old.resume(null)
        assertTrue(vm.isCalculatingRoute.value)
        assertEquals(0, failures)
        latest.resume(null)
        assertFalse(vm.isCalculatingRoute.value)
        assertEquals(1, failures)
        assertEquals(original, vm.selectedRoute.value)
    }

    @Test fun tooLargePlanningResponseIsExplainedAndDoesNotReplaceDraft() {
        val vm = model()
        var failure = ""
        vm.requestRoadRoute({ failure = it }, { error("Request should not succeed") }) {
            throw MapResponseTooLarge()
        }
        assertTrue(failure.contains("规划结果太大"))
        assertFalse(vm.isCalculatingRoute.value)
        assertNull(vm.pendingDraftReplacement.value)
        assertEquals(original, vm.selectedRoute.value)
    }

    @Test fun searchFailureIsDistinctFromEmptyResultsAndClearsWhenAQueryChanges() = runBlocking {
        val vm = model()
        vm.requestLocationSearch("测试地点") { throw MapSearchUnavailable() }
        val error = withTimeout(5000) { vm.searchError.filterNotNull().first() }
        assertTrue(error.contains("暂不可用"))
        assertTrue(vm.searchResults.value.isEmpty())
        vm.requestLocationSearch("无匹配的地点") { emptyList() }
        assertNull(vm.searchError.value)
        withTimeout(5000) { vm.isSearching.first { !it } }
        assertNull(vm.searchError.value)
        assertTrue(vm.searchResults.value.isEmpty())
        vm.requestLocationSearch("超限地点") { throw MapResponseTooLarge() }
        val tooLarge = withTimeout(5000) { vm.searchError.filterNotNull().first() }
        assertTrue(tooLarge.contains("太大"))
        vm.clearSearch()
        assertNull(vm.searchError.value)
    }

    @Test fun invalidOrFailedImportNeverPublishesASuccessfulDraft() = runBlocking {
        var insertCount = 0
        val vm = model(object : RouteDao by db.routeDao() {
            override suspend fun insertRoute(route: RouteEntity): Long {
                insertCount++
                return -1L
            }
        })
        val file = temp.newFile("draft.gpx")
        for (extra in listOf("", """<rtept lat="3" lon="4"/>""")) {
            file.writeText("""<gpx><rte><rtept lat="1" lon="2"/>$extra</rte></gpx>""")
            val outcome = CompletableDeferred<String>()
            vm.importGpx(context, Uri.fromFile(file), onFailure = { outcome.complete(it) }) {
                outcome.complete("SUCCESS")
            }
            if (extra.isNotEmpty()) {
                val confirmation = withTimeout(5000) { vm.pendingDraftReplacement.filterNotNull().first() }
                assertEquals(original, vm.selectedRoute.value)
                vm.confirmDraftReplacement(confirmation.requestId)
            }
            assertNotEquals("SUCCESS", withTimeout(5000) { outcome.await() })
            assertEquals(original, vm.selectedRoute.value)
            assertEquals(original.waypoints, vm.drawnWaypoints.value)
        }
        assertEquals(1, insertCount)
    }

    @Test fun choosingOneSegmentSkipsIndependentWaypointsAndRestoresPreviousDraftOnlyOnce() = runBlocking {
        val vm = model()
        val dao = db.routeDao()
        val file = temp.newFile("multiple.gpx")
        file.writeText("""
            <gpx>
              <wpt lat="0" lon="0"/>
              <rte><name>不够两个点</name><rtept lat="2" lon="1"/></rte>
              <trk><name>要导入</name><trkseg>
                <trkpt lat="3" lon="1"/><trkpt lat="3" lon="2"/>
              </trkseg></trk>
            </gpx>
        """.trimIndent())
        val outcome = CompletableDeferred<Int>()
        vm.importGpx(context, Uri.fromFile(file), onFailure = { outcome.complete(-1) }) {
            outcome.complete(it)
        }
        val options = withTimeout(5000) { vm.gpxImportPreview.filterNotNull().first() }
        assertEquals(1, options.standaloneWaypointCount)
        assertEquals(listOf(1, 2), options.segments.map { it.pointCount })
        vm.acceptGpxSegment(1, options.requestId + 1)
        vm.acceptGpxSegment(0, options.requestId)
        assertEquals(options, vm.gpxImportPreview.value)
        assertTrue(dao.getAllRoutes().first().isEmpty())

        vm.acceptGpxSegment(1, options.requestId)
        val confirmation = requireNotNull(vm.pendingDraftReplacement.value)
        vm.confirmDraftReplacement(confirmation.requestId + 1)
        assertEquals(original, vm.selectedRoute.value)
        assertTrue(dao.getAllRoutes().first().isEmpty())
        vm.confirmDraftReplacement(confirmation.requestId)
        assertEquals(2, withTimeout(5000) { outcome.await() })
        assertEquals(listOf(WayPoint(3.0, 1.0), WayPoint(3.0, 2.0)), vm.drawnWaypoints.value)
        assertEquals("要导入", vm.selectedRoute.value?.name)
        assertEquals(1, dao.getAllRoutes().first().size)
        assertTrue(vm.canRestoreDraft.value)
        vm.restorePreviousDraft()
        assertEquals(original, vm.selectedRoute.value)
        assertFalse(vm.canRestoreDraft.value)
        assertEquals(1, dao.getAllRoutes().first().size)
    }

    @Test fun cancellingReplacementOrRecoveryKeepsTheLatestUnsavedChanges() {
        val vm = model()
        val saved = original.copy(id = 39L, name = "收藏路线", waypoints = original.waypoints.reversed())
        var selected = false
        vm.selectRoute(saved) { selected = true }
        vm.cancelDraftReplacement()
        assertFalse(selected)
        assertEquals(original, vm.selectedRoute.value)
        assertFalse(vm.canRestoreDraft.value)
        vm.selectRoute(saved) { selected = true }
        vm.confirmDraftReplacement()
        assertTrue(selected)
        assertEquals(saved, vm.selectedRoute.value)
        vm.addWaypoint(30.0, 31.0)
        val latestEdit = vm.drawnWaypoints.value
        vm.restorePreviousDraft()
        assertTrue(requireNotNull(vm.pendingDraftReplacement.value).isRestore)
        vm.cancelDraftReplacement()
        assertEquals(latestEdit, vm.drawnWaypoints.value)
        assertTrue(vm.canRestoreDraft.value)
        vm.restorePreviousDraft()
        vm.confirmDraftReplacement()
        assertEquals(original, vm.selectedRoute.value)
        assertFalse(vm.canRestoreDraft.value)
    }

    @Test fun aClearRequiresConfirmationAndCanBeUndoneEvenForOneUnsavedWaypoint() {
        val vm = model()
        vm.removeLastWaypoint()
        val one = vm.drawnWaypoints.value
        var cleared = false
        vm.clearWaypoints { cleared = true }
        assertEquals(one, vm.drawnWaypoints.value)
        assertFalse(cleared)
        vm.confirmDraftReplacement()
        assertTrue(cleared)
        assertTrue(vm.drawnWaypoints.value.isEmpty())
        vm.restorePreviousDraft()
        assertEquals(one, vm.drawnWaypoints.value)
        assertNull(vm.selectedRoute.value)
        assertFalse(vm.canRestoreDraft.value)
    }

    @Test fun anInFlightSavePersistsItsSnapshotWithoutUndoingLaterEdits() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val resumeSave = CompletableDeferred<Unit>()
        val dao = db.routeDao()
        val vm = model(object : RouteDao by dao {
            override suspend fun insertRoute(route: RouteEntity): Long {
                entered.complete(Unit)
                resumeSave.await()
                return dao.insertRoute(route)
            }
        })
        val result = CompletableDeferred<Boolean>()
        vm.saveCurrentRoute("保存快照") { result.complete(it) }
        withTimeout(5000) { entered.await() }
        vm.addWaypoint(15.0, 16.0)
        resumeSave.complete(Unit)
        assertTrue(withTimeout(5000) { result.await() })
        assertEquals(3, vm.drawnWaypoints.value.size)
        assertEquals(0L, vm.selectedRoute.value?.id)
        val saved = requireNotNull(RouteRepository(dao, Gson()).getRoute(1))
        assertEquals(original.waypoints, saved.waypoints)
        assertEquals(11L, saved.sourceTrackId)
    }

    @Test fun updatingOneMetadataFieldNeverOverwritesTheOtherOrTheGeometry() = runBlocking {
        val repo = RouteRepository(db.routeDao(), Gson())
        val id = repo.saveRoute(original)
        assertTrue(repo.renameRoute(id, "新名字"))
        assertTrue(repo.setRouteMode(id, RouteMode.LOOP))
        assertEquals(original.copy(id = id, name = "新名字", mode = RouteMode.LOOP), repo.getRoute(id))
        repo.deleteRoute(id)
        assertFalse(repo.renameRoute(id, "不能恢复已删除的路线"))
    }
}
