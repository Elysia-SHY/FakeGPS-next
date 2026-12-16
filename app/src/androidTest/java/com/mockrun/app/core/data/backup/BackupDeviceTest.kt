package com.mockrun.app.core.data.backup

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Build
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mockrun.app.core.data.db.RouteDatabase
import com.mockrun.app.core.data.db.RouteEntity
import com.mockrun.app.core.data.db.TrackEntity
import com.mockrun.app.core.designsystem.BackgroundThemeManager
import com.mockrun.app.core.location.SimulationStateRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Never targets the installed production package, its preferences or its database. */
@RunWith(AndroidJUnit4::class)
class BackupDeviceTest {
    private val id = "backup-test-" + UUID.randomUUID()
    private val testPrefs = mutableSetOf<String>()
    private lateinit var base: Context
    private lateinit var sandbox: Context
    private lateinit var root: File
    private lateinit var db: RouteDatabase
    private lateinit var repo: BackupRepository
    private lateinit var archive: File
    private val document = object : BackupDocument {
        override fun openRead() = archive.inputStream()
        override fun openWrite() = archive.outputStream()
    }
    private val picture get() = BackgroundThemeManager.getWallpaperFile(sandbox)
    private val settings = mapOf<Int, Any>(
        1 to true, 2 to true, 3 to false, 4 to 0xff8067b7.toInt(), 5 to true,
        6 to true, 7 to 3, 8 to 23, 9 to 15.5f, 10 to "LOOP",
        12 to "CUSTOM", 13 to 156, 14 to 145,
        15 to 10.125.toBits(), 16 to 20.25.toBits()
    )
    private val record = TrackEntity(
        41, "模拟记录 · Test 41",
        """[{"lat":10.125,"lon":20.25,"alt":12.0,"speedMps":1.5,"bearing":2.0,"accuracyM":4.0,"tMs":1600000000000,"cadenceSpm":150,"steps":0},{"lat":10.126,"lon":20.251,"alt":13.0,"speedMps":1.7,"bearing":1.0,"accuracyM":4.0,"tMs":1600000100000,"cadenceSpm":155,"steps":200}]""",
        156.25, 100000L, 5.625f, 153, 200, 2, 1600000000000L, 1600000100000L,
        false, true, true
    )
    private val place = RouteEntity(
        11, "样例地点 · Point 11",
        """[{"latitude":10.125,"longitude":20.25,"altitude":0.0,"name":"试验点"}]""",
        1600000000500L
    )
    private val route = RouteEntity(
        12, "样例 GPX · Route 12",
        """[{"latitude":10.125,"longitude":20.25,"altitude":12.0,"name":"开始 🌿"},{"latitude":10.126,"longitude":20.251,"altitude":13.0,"name":"结束"}]""",
        1600000001000L, "ONE_WAY"
    )
    private val converted = route.copy(id = 13, name = "轨迹转路线 · Route 13", mode = "PING_PONG", sourceTrackId = 41)

    @Before fun create() {
        base = InstrumentationRegistry.getInstrumentation().targetContext
        val emulator = base.packageName == "com.mockrun.app.uitest" &&
            (Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish")
        val dedicatedFixture = base.packageName == "com.mockrun.app.qa272" &&
            InstrumentationRegistry.getArguments().getString("isolatedBackupFixture") == "true"
        assumeTrue(emulator || dedicatedFixture)
        root = File(base.cacheDir, id).apply { check(mkdir()) }
        archive = File(root, "fixture.fgbackup")
        sandbox = object : ContextWrapper(base) {
            override fun getFilesDir() = File(root, "assets").apply { mkdirs() }
            override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val scoped = "$id-$name"
                testPrefs.add(scoped)
                return base.getSharedPreferences(scoped, mode)
            }
        }
        open()
    }

    private fun open() {
        db = Room.databaseBuilder(base, RouteDatabase::class.java, "$id.db").build()
        repo = BackupRepository(sandbox, db, SimulationStateRepository())
    }

    @After fun dispose() {
        if (!::root.isInitialized) return
        if (::db.isInitialized) db.close()
        check(root.canonicalFile.parentFile == base.cacheDir.canonicalFile && root.name == id)
        root.deleteRecursively()
        base.deleteDatabase("$id.db")
        testPrefs.forEach { base.deleteSharedPreferences(it) }
    }

    private suspend fun seed() {
        db.trackDao().insertTrack(record)
        listOf(place, route, converted).forEach { db.routeDao().insertRoute(it) }
        PortableSettings.install(sandbox, settings)
        val bitmap = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff98bfc5.toInt())
        picture.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test fun exportPreviewReplaceAndReopen() = runBlocking {
        seed()
        val bytes = picture.readBytes()
        val ignored = sandbox.getSharedPreferences("last_mock_selection", Context.MODE_PRIVATE)
        check(ignored.edit().putString("target_key", "NON_TRANSFERABLE_TEST_IDENTIFIER").commit())
        val cadence = sandbox.getSharedPreferences("fake_gps_cadence_prefs", Context.MODE_PRIVATE)
        check(cadence.edit().putBoolean("cadence_enabled", true).commit())
        val exported = repo.export(document)
        assertFalse(archive.readBytes().decodeToString().contains("NON_TRANSFERABLE_TEST_IDENTIFIER"))
        assertEquals(1, exported.bookmarks)
        assertEquals(2, exported.routes)
        assertEquals(1, exported.tracks)
        assertEquals(1, exported.favorites)
        assertEquals(15, exported.preferences)
        assertTrue(exported.wallpaper)
        if (base.packageName == "com.mockrun.app.uitest" &&
            InstrumentationRegistry.getArguments().getString("fixture") == "true") {
            val output = File(requireNotNull(base.getExternalFilesDir(null)), "$id.fgbackup")
            archive.copyTo(output)
            android.util.Log.i("BackupDeviceTest", "Synthetic fixture ${output.name}")
        }
        db.routeDao().clearForRestore()
        db.trackDao().clearForRestore()
        PortableSettings.install(sandbox, emptyMap())
        check(ignored.edit().putString("target_key", "KEEP_LOCAL_BINDING").commit())
        check(cadence.edit().putBoolean("cadence_enabled", false).commit())
        check(picture.delete())
        val preview = repo.preview(document)
        assertEquals(0, preview.localRoutes)
        assertEquals(0, preview.localTracks)
        assertEquals(exported, preview.summary)
        assertEquals(RestoreResult(4, 0, true), repo.restore(document, preview, RestoreMode.REPLACE_ALL))
        db.close()
        open()
        assertEquals(listOf(11L, 12L, 13L), db.routeDao().backupIds(10))
        listOf(place, route, converted).forEach { assertEquals(it, db.routeDao().getRouteById(it.id)) }
        assertEquals(record, db.trackDao().getTrackById(41))
        assertEquals(settings, PortableSettings.snapshot(sandbox))
        assertEquals("KEEP_LOCAL_BINDING", ignored.getString("target_key", null))
        assertFalse(cadence.getBoolean("cadence_enabled", true))
        assertArrayEquals(bytes, picture.readBytes())
        assertFalse(BackupRepository.needsStartupCleanup(sandbox))
        assertEquals(RestoreResult(0, 4, false), repo.restore(document, repo.preview(document), RestoreMode.MERGE_LIBRARY))
    }

    @Test fun mergeCollisionOrphanAndRepeatNeverReplaceLocalRows() = runBlocking {
        seed()
        val orphan = route.copy(id = 14, name = "已删除来源", sourceTrackId = 88)
        db.routeDao().insertRoute(orphan)
        repo.export(document)
        db.routeDao().clearForRestore()
        db.trackDao().clearForRestore()
        db.trackDao().insertTrack(record.copy(name = "local 41"))
        db.trackDao().insertTrack(record.copy(id = 88, name = "unrelated 88"))
        db.routeDao().insertRoute(route.copy(name = "local 12"))
        PortableSettings.install(sandbox, mapOf(1 to false))
        picture.writeBytes(byteArrayOf(42))
        assertEquals(RestoreResult(5, 0, false), repo.restore(document, repo.preview(document), RestoreMode.MERGE_LIBRARY))
        assertEquals(RestoreResult(0, 5, false), repo.restore(document, repo.preview(document), RestoreMode.MERGE_LIBRARY))
        assertEquals(3, db.trackDao().backupIds(10).size)
        val rows = db.routeDao().backupIds(10).map { requireNotNull(db.routeDao().getRouteById(it)) }
        assertEquals(5, rows.size)
        val mapped = rows.single { it.name == converted.name }
        assertNotEquals(41L, mapped.sourceTrackId)
        val linked = requireNotNull(db.trackDao().getTrackById(requireNotNull(mapped.sourceTrackId)))
        assertEquals(record.copy(id = linked.id), linked)
        assertNull(rows.single { it.name == orphan.name }.sourceTrackId)
        assertEquals("local 41", db.trackDao().getTrackById(41)?.name)
        assertEquals("local 12", db.routeDao().getRouteById(12)?.name)
        assertEquals(mapOf(1 to false), PortableSettings.snapshot(sandbox))
        assertArrayEquals(byteArrayOf(42), picture.readBytes())
    }

    @Test fun largeTrackBeyondCursorWindowSurvivesRoundTrip() = runBlocking {
        val label = "沿河🌊".repeat(275_000)
        val large = record.copy(pointsJson =
            """[{"lat":12.25,"lon":34.5,"alt":2.5,"note":"$label"},{"lat":12.75,"lon":35.25,"alt":3.5}]""")
        db.trackDao().insertTrack(large)
        repo.export(document)
        assertTrue(archive.length() > 2L * 1024 * 1024)
        db.trackDao().clearForRestore()
        repo.restore(document, repo.preview(document), RestoreMode.REPLACE_ALL)
        assertEquals(large, db.trackDao().getTrackById(41))
    }

    @Test fun invalidRowsAndPendingSavesNeverCreateSuccess() = runBlocking {
        val bad = place.copy(waypointsJson = """[{"latitude":91.0,"longitude":20.25}]""")
        db.routeDao().insertRoute(bad)
        assertTrue(runCatching { repo.export(document) }.isFailure)
        assertFalse(archive.exists())
        db.routeDao().insertRoute(place)
        com.mockrun.app.core.location.TrackRecordState.beginSave()
        try {
            assertTrue(runCatching { repo.export(document) }.exceptionOrNull() is BackupFailure)
        } finally {
            com.mockrun.app.core.location.TrackRecordState.endSave()
        }
        assertFalse(archive.exists())
        val faultyProvider = object : BackupDocument {
            override fun openRead() = byteArrayOf(13, 42).inputStream()
            override fun openWrite() = archive.outputStream()
        }
        assertTrue(runCatching { repo.export(faultyProvider) }.exceptionOrNull() is BackupFailure)
        assertEquals(place, db.routeDao().getRouteById(11))
    }

    @Test fun corruptedAndChangedDocumentsDoNotWrite() = runBlocking {
        seed()
        repo.export(document)
        val review = repo.preview(document)
        val original = archive.readBytes()
        db.routeDao().deleteRouteById(11)
        for (bad in listOf(original.copyOf(6), original.dropLast(1).toByteArray(), original + byteArrayOf(0),
            original.clone().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() })) {
            archive.writeBytes(bad)
            assertTrue(runCatching { repo.preview(document) }.isFailure)
            assertTrue(runCatching { repo.restore(document, review, RestoreMode.REPLACE_ALL) }.isFailure)
        }
        repo.export(document) // a different, but otherwise valid, file at the same URI
        assertTrue(runCatching { repo.restore(document, review, RestoreMode.REPLACE_ALL) }.isFailure)
        assertNull(db.routeDao().getRouteById(11))
        assertEquals(record, db.trackDao().getTrackById(41))
        assertEquals(settings, PortableSettings.snapshot(sandbox))
    }

    @Test fun actorFailureAfterExternalWritesRollsBackBothStores() = runBlocking {
        seed()
        repo.export(document)
        db.routeDao().clearForRestore()
        db.trackDao().clearForRestore()
        db.routeDao().insertRoute(place.copy(name = "保持本机数据"))
        PortableSettings.install(sandbox, mapOf(1 to false))
        picture.writeBytes(byteArrayOf(1, 3, 5, 7))
        val preview = repo.preview(document)
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE fg_restore_receipt (id INTEGER PRIMARY KEY, token TEXT NOT NULL)")
        sql.execSQL("CREATE TRIGGER test_stop BEFORE INSERT ON fg_restore_receipt BEGIN SELECT RAISE(ABORT, 'stop'); END")
        assertTrue(runCatching { repo.restore(document, preview, RestoreMode.REPLACE_ALL) }.isFailure)
        db.close()
        open()
        assertEquals("保持本机数据", db.routeDao().getRouteById(11)?.name)
        assertEquals(emptyList<Long>(), db.trackDao().backupIds(10))
        assertArrayEquals(byteArrayOf(1, 3, 5, 7), picture.readBytes())
        assertEquals(mapOf(1 to false), PortableSettings.snapshot(sandbox))
        assertFalse(RestoreJournal.pending(sandbox))
    }

    @Test fun interruptedReceiptRecoveryChecksDurableCommit() = runBlocking {
        seed()
        repo.export(document)
        val incoming = BackupCodec.read(archive, File(root, "picture-in"))
        val oldSettings = mapOf(1 to false)
        PortableSettings.install(sandbox, oldSettings)
        check(picture.delete())
        val journal = RestoreJournal(sandbox, db)
        val journalDir = File(root, "journal-one").apply { check(mkdir()) }
        val preCommit = journal.prepare(journalDir)
        val error = runCatching {
            db.withTransaction {
                journal.applyAndMark(preCommit, incoming)
                error("Simulated interruption before commit")
            }
        }.exceptionOrNull()
        assertEquals("Simulated interruption before commit", error?.message)
        assertTrue(RestoreJournal.pending(sandbox))
        assertEquals(settings, PortableSettings.snapshot(sandbox))
        db.close()
        open()
        repo.recoverInterrupted()
        assertEquals(oldSettings, PortableSettings.snapshot(sandbox))
        assertFalse(picture.exists())
        val second = RestoreJournal(sandbox, db)
        val committed = second.prepare(File(root, "journal-two").apply { check(mkdir()) })
        db.withTransaction {
            second.applyAndMark(committed, BackupCodec.read(archive, File(root, "picture-in-2")))
        }
        // Deliberately leave the journal behind as if killed after COMMIT but before cleanup.
        db.close()
        open()
        repo.recoverInterrupted()
        assertEquals(settings, PortableSettings.snapshot(sandbox))
        assertTrue(picture.exists())
        assertFalse(RestoreJournal.pending(sandbox))
    }
}
