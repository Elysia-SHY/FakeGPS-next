package com.mockrun.app.core.data.db

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.mockrun.app.core.data.repository.TrackRepository
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal inline fun <T> RouteDatabase.useDatabase(block: (RouteDatabase) -> T): T =
    try {
        block(this)
    } finally {
        close()
    }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TrackLargeReadTest {
    private val gson = Gson()

    private fun builder() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), RouteDatabase::class.java
    )

    private fun track(payload: String) = TrackEntity(
        name = "离线长轨迹", pointsJson = payload, distanceMeters = 120.0,
        durationMs = 3000L, avgSpeedKmh = 8.0f, avgCadenceSpm = 100,
        stepCount = 4, pointCount = 2, startedAt = 1000L, endedAt = 4000L,
        isClosed = false, hasAltitude = true, isFavorite = true
    )

    private fun largePayload(): String {
        // A legacy/extended TrackPoint property is ignored by Gson; its contents
        // straddle chunks with both BMP and supplementary code points.
        val label = "沿河🌊".repeat(275_000)
        return """[{"lat":12.25,"lon":34.5,"alt":2.5,"note":"$label"},{"lat":12.75,"lon":35.25,"alt":3.5}]"""
    }

    @Test fun inlineReadsAndMissingRowsRemainCompatible() = runBlocking {
        builder().build().useDatabase { db ->
            val dao = db.trackDao()
            val source = track(gson.toJson(listOf(TrackPoint(1.0, 2.0), TrackPoint(3.0, 4.0))))
            val id = dao.insertTrack(source)
            assertEquals(source.copy(id = id), dao.getTrackById(id))
            assertNull(dao.getTrackById(id + 1))
        }
    }

    @Test fun readsLargeMultibyteTrackAcrossCursorWindowsAndConvertsIt() = runBlocking {
        builder().build().useDatabase { db ->
            val dao = db.trackDao()
            val original = track(largePayload())
            val id = dao.insertTrack(original)
            assertTrue(dao.readTrackHead(id)!!.payloadBytes > 2 * 1024 * 1024)
            assertEquals("", dao.readTrackHead(id)!!.track.pointsJson)
            assertEquals(original.copy(id = id), dao.getTrackById(id))
            val repository = TrackRepository(dao, gson)
            val converted = requireNotNull(repository.toRoute(requireNotNull(repository.getTrack(id))))
            assertEquals(RouteMode.PING_PONG, converted.mode)
            assertEquals(listOf(12.25, 12.75), converted.waypoints.map { it.latitude })
            assertEquals(id, converted.sourceTrackId)
        }
    }

    @Test fun malformedTrackFailsClearlyAndRemainsStoredWithoutAReplacement() = runBlocking {
        builder().build().useDatabase { db ->
            val dao = db.trackDao()
            val broken = track("[null]")
            val id = dao.insertTrack(broken)
            val repository = TrackRepository(dao, gson)
            val failure = runCatching { repository.getTrack(id) }.exceptionOrNull()
            assertTrue(failure is TrackPayloadReadException)
            assertEquals(TRACK_INCOMPLETE_MESSAGE, failure?.message)
            assertEquals(broken.copy(id = id), dao.getTrackById(id))
        }
    }

    @Test fun deletionRequestedBetweenChunksDoesNotProduceAPartialTrack() = runBlocking {
        val readingChunk = CountDownLatch(1)
        val deletionRequested = CountDownLatch(1)
        val waitOnFirstChunk = AtomicBoolean(true)
        builder()
            .setQueryCallback({ sql, _ ->
                if (sql.contains("substr(pointsJson", ignoreCase = true) && waitOnFirstChunk.compareAndSet(true, false)) {
                    readingChunk.countDown()
                    check(deletionRequested.await(5, TimeUnit.SECONDS)) { "Competing delete didn't start" }
                }
            }, Executor { it.run() })
            .build().useDatabase { db ->
                val dao = db.trackDao()
                val original = track(largePayload())
                val id = dao.insertTrack(original)
                val deleting = async(Dispatchers.IO) {
                    assertTrue(readingChunk.await(5, TimeUnit.SECONDS))
                    deletionRequested.countDown()
                    dao.deleteTrackById(id)
                }
                val read = withTimeout(10_000) { withContext(Dispatchers.Default) { dao.getTrackById(id) } }
                assertEquals(original.copy(id = id), read)
                withTimeout(5_000) { deleting.await() }
                assertNull(dao.getTrackById(id))
            }
    }
}
