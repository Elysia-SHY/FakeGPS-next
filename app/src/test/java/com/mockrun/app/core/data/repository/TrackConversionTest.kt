package com.mockrun.app.core.data.repository

import com.google.gson.Gson
import com.mockrun.app.core.data.db.TrackDao
import com.mockrun.app.core.data.db.TrackEntity
import com.mockrun.app.core.data.db.TrackReadHead
import com.mockrun.app.core.data.db.TrackSummary
import com.mockrun.app.domain.model.RecordedTrack
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.TrackPoint
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.*
import org.junit.Test

class TrackConversionTest {
    private val repository = TrackRepository(object : TrackDao {
        override suspend fun backupIds(limit: Int): List<Long> = error("not used")
        override suspend fun clearForRestore(): Unit = error("not used")
        override fun observeSummaries() = emptyFlow<List<TrackSummary>>()
        override suspend fun readTrackHead(id: Long): TrackReadHead? = error("Unexpected read")
        override suspend fun readTrackChunk(id: Long, start: Int, count: Int): String? = error("Unexpected chunk")
        override suspend fun insertTrack(track: TrackEntity): Long = error("Unexpected insert")
        override suspend fun updateTrack(track: TrackEntity) = error("Unexpected update")
        override suspend fun setFavorite(id: Long, favorite: Boolean) = error("Unexpected favorite")
        override suspend fun deleteTrackById(id: Long) = error("Unexpected delete")
    }, Gson())

    @Test fun countsOnlyEachConsecutiveSegmentOnceAndKeepsTheShortTail() {
        // ~2 m per sample. The old algorithm added 2 + 4 + 6 instead of 2 + 2 + 2.
        val points = List(6) { TrackPoint(0.0, it * 0.000018) }
        val route = requireNotNull(repository.toRoute(RecordedTrack(42, "慢走", points)))
        assertEquals(listOf(0, 4, 5).map { points[it].lon }, route.waypoints.map { it.longitude })
        assertEquals(42L, route.sourceTrackId)
        assertEquals(RouteMode.PING_PONG, route.mode)
    }

    @Test fun longTrackBudgetIncludesBothOriginalEndpointsAndOptionalClosingEdge() {
        val points = List(4_100) { TrackPoint(0.0, it * 0.0001, alt = it.toDouble()) }
        for (closed in listOf(false, true)) {
            val track = RecordedTrack(name = "长途", points = points, isClosed = closed)
            val route = requireNotNull(repository.toRoute(track))
            val path = route.waypoints
            assertEquals(2_000, path.size)
            assertEquals(0.0, path.first().longitude, 0.0)
            val tail = path[if (closed) path.lastIndex - 1 else path.lastIndex]
            assertEquals(points.last().lon, tail.longitude, 0.0)
            assertEquals(points.last().alt, tail.altitude, 0.0)
            if (closed) {
                assertEquals(RouteMode.LOOP, route.mode)
                assertEquals(path.first(), path.last())
            }
        }
    }

    @Test fun rejectsInsufficientSamplesOrInvalidSpacing() {
        val track = RecordedTrack(name = "A", points = listOf(TrackPoint(0.0, 1.0), TrackPoint(0.0, 2.0)))
        assertNull(repository.toRoute(track.copy(points = track.points.take(1))))
        for (step in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0)) {
            assertNull(repository.toRoute(track, resampleMeters = step))
        }
    }
}
