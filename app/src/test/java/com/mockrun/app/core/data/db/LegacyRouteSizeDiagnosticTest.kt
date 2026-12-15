package com.mockrun.app.core.data.db

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteBlobTooBigException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class LegacyRouteSizeDiagnosticTest {
    @Test fun checkWhetherOneLargeExistingRouteCanPreventReadingOtherSavedRoutes() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        Room.inMemoryDatabaseBuilder(context, RouteDatabase::class.java).build().useDatabase { db ->
            val dao = db.routeDao()
            val gson = Gson()
            val normal = gson.toJson(listOf(WayPoint(1.0, 1.0), WayPoint(2.0, 2.0)))
            val large = gson.toJson(List(75_000) { WayPoint(1.0, 1.0 + it / 100_000.0) })
            assertTrue(large.toByteArray().size > 2 * 1024 * 1024)
            dao.insertRoute(RouteEntity(name = "普通路线", waypointsJson = normal, createdAt = 1))
            // Insert directly to model an existing row from before the write cap.
            dao.insertRoute(RouteEntity(name = "旧版长路线", waypointsJson = large, createdAt = 2))
            val read = runCatching { withTimeout(5000) { dao.getAllRoutes().first() } }
            if (read.isSuccess) {
                assertEquals(listOf("旧版长路线", "普通路线"), read.getOrThrow().map { it.name })
                assumeTrue("This SQLite runtime can fit the fixture; the CursorWindow limit was not reproduced", false)
            }
            val error = requireNotNull(read.exceptionOrNull())
            assertTrue(error is SQLiteBlobTooBigException || error.message.orEmpty().contains("CursorWindow", true))
            println("Legacy route diagnostic: oversized row prevented the full route list from loading.")
        }
    }
}
