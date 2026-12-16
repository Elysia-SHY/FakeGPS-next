package com.mockrun.app.core.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mockrun.app.core.data.db.RouteDatabase
import com.mockrun.app.core.data.db.RouteEntity
import com.mockrun.app.core.data.db.TrackEntity
import com.mockrun.app.core.location.SimulationStateRepository
import com.mockrun.app.core.location.TrackRecordState
import com.mockrun.app.domain.model.MockSimulationMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

internal interface BackupDocument {
    fun openRead(): InputStream
    fun openWrite(): OutputStream
}

internal enum class RestoreMode { MERGE_LIBRARY, REPLACE_ALL }
internal data class RestoreResult(val written: Int, val skipped: Int, val replaced: Boolean)
internal data class BackupPreview(val summary: BackupSummary, val localRoutes: Int, val localTracks: Int)

/** All transport is via user-selected, short-lived Storage Access Framework document grants. */
@Singleton
internal class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: RouteDatabase,
    private val sessions: SimulationStateRepository
) {
    private val journal = RestoreJournal(context, database)
    private val lock = Mutex()

    fun document(uri: Uri): BackupDocument {
        require(uri.scheme == "content")
        return object : BackupDocument {
            override fun openRead() = requireNotNull(context.contentResolver.openInputStream(uri))
            override fun openWrite() = requireNotNull(context.contentResolver.openOutputStream(uri, "wt"))
        }
    }

    private suspend fun <T> operation(action: suspend (File) -> T): T =
        withContext(Dispatchers.IO) {
            lock.withLock {
                // Fixed app-owned staging area. Remove leftovers after a process death, never
                // iterate through arbitrary user paths or delete a selected document.
                val dir = File(context.noBackupFilesDir, "backup-staging-v1")
                check(dir.isDirectory || dir.mkdir())
                dir.listFiles()?.forEach { check(it.isFile && it.delete()) }
                try {
                    action(dir)
                } finally {
                    dir.listFiles()?.forEach { if (it.isFile) it.delete() }
                    dir.delete()
                }
            }
        }

    suspend fun recoverInterrupted() = operation { dir -> journal.recover(dir) }

    private fun ensureIdle() {
        if (RestoreJournal.pending(context)) throw BackupFailure("上一次恢复尚未完成，请先重新打开应用。")
        if (TrackRecordState.isRecording.value || TrackRecordState.isSaving) {
            throw BackupFailure("请先停止录制，等待轨迹保存后再试。")
        }
        if (sessions.activeMode.value != MockSimulationMode.NONE) {
            throw BackupFailure("请先结束正在运行的任务，再进行备份或恢复。")
        }
    }

    suspend fun export(document: BackupDocument): BackupSummary = operation { dir ->
        ensureIdle()
        val staged = File(dir, "export")
        val (settings, image) = journal.snapshot(dir, journal = false)
        database.withTransaction {
            ensureIdle()
            BackupCodec.write(staged, settings, image, database)
        }
        // Do not touch the chosen destination until the full local snapshot is readable.
        val archive = BackupCodec.read(staged, File(dir, "export-check-picture"))
        val expected = MessageDigest.getInstance("SHA-256")
        document.openWrite().use { target ->
            DigestInputStream(staged.inputStream(), expected).use { source ->
                BackupCodec.copyBounded(source, target)
            }
            target.flush()
        }
        val actual = MessageDigest.getInstance("SHA-256")
        val size = document.openRead().use { source ->
            DigestInputStream(source, actual).use {
                BackupCodec.copyBounded(it, DISCARD)
            }
        }
        if (size != staged.length() || !MessageDigest.isEqual(expected.digest(), actual.digest())) {
            throw BackupFailure("保存后回读校验未通过。请换一个保存位置重试，不要卸载旧版。")
        }
        archive.summary
    }

    private suspend fun stage(document: BackupDocument, dir: File): Pair<File, BackupData> {
        val file = File(dir, "import")
        document.openRead().use { source ->
            file.outputStream().use { BackupCodec.copyBounded(source, it) }
        }
        return file to BackupCodec.read(file, File(dir, "preview-picture"))
    }

    suspend fun preview(document: BackupDocument): BackupPreview = operation { dir ->
        val data = stage(document, dir).second
        database.withTransaction {
            BackupPreview(data.summary, database.routeDao().backupIds(BackupCodec.MAX_ROWS + 1).size,
                database.trackDao().backupIds(BackupCodec.MAX_ROWS + 1).size)
        }
    }

    suspend fun restore(
        document: BackupDocument,
        preview: BackupPreview,
        mode: RestoreMode
    ): RestoreResult = operation { dir ->
        ensureIdle()
        // Re-open the grant and check the SAME bytes as the confirmed preview. Only a private,
        // verified file is consumed inside the Room transaction; no remote I/O holds its lock.
        val (input, data) = stage(document, dir)
        if (data.summary != preview.summary) throw BackupFailure("备份文件已发生变化，请重新选择并确认。")
        val replace = mode == RestoreMode.REPLACE_ALL
        withContext(NonCancellable) {
            try {
                val result = database.withTransaction {
                    ensureIdle()
                    val merger = LibraryImport(database, replace)
                    merger.prepare(preview)
                    val decoded = BackupCodec.read(input, File(dir, "restore-picture"),
                        onTrack = merger::track, onRoute = merger::route)
                    check(decoded.summary == preview.summary)
                    ensureIdle()
                    if (replace) {
                        val token = journal.prepare(dir)
                        journal.applyAndMark(token, decoded)
                    }
                    RestoreResult(merger.written, decoded.summary.total - merger.written, replace)
                }
                if (replace) journal.finish()
                result
            } catch (error: Exception) {
                if (RestoreJournal.pending(context)) journal.recover(dir)
                throw error
            }
        }
    }

    companion object {
        fun needsStartupCleanup(context: Context) = RestoreJournal.pending(context) ||
            File(context.noBackupFilesDir, "backup-staging-v1").exists()

        private val DISCARD = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
    }
}

/** Full snapshot replacement preserves IDs. Merge never uses a foreign ID as a local row ID. */
private class LibraryImport(private val database: RouteDatabase, private val replace: Boolean) {
    private val routes = database.routeDao()
    private val tracks = database.trackDao()
    private val trackByContent = HashMap<String, Long>()
    private val routeIdentities = HashSet<String>()
    private val remappedTracks = HashMap<Long, Long>()
    private var mergedTrackCount = 0
    private var mergedRouteCount = 0
    var written = 0
        private set

    suspend fun prepare(preview: BackupPreview) {
        val localTracks = tracks.backupIds(BackupCodec.MAX_ROWS + 1)
        val localRoutes = routes.backupIds(BackupCodec.MAX_ROWS + 1)
        if (localTracks.size > BackupCodec.MAX_ROWS || localRoutes.size > BackupCodec.MAX_ROWS)
            throw BackupFailure("本机数据量超过备份上限，未更改现有数据。")
        if (replace) {
            if (preview.localRoutes != localRoutes.size || preview.localTracks != localTracks.size) {
                throw BackupFailure("本机记录数量已变化，请重新预览再恢复。")
            }
            routes.clearForRestore()
            tracks.clearForRestore()
        } else {
            mergedTrackCount = localTracks.size
            mergedRouteCount = localRoutes.size
            val localTrackIds = localTracks.toHashSet()
            for (id in localTracks) {
                trackByContent[BackupCodec.identity(requireNotNull(tracks.getTrackById(id)))] = id
            }
            for (id in localRoutes) {
                val row = requireNotNull(routes.getRouteById(id))
                // A deleted source is semantically absent, even when its old ID remains in the row.
                routeIdentities += BackupCodec.identity(row.copy(sourceTrackId =
                    row.sourceTrackId?.takeIf { it in localTrackIds }))
            }
        }
    }

    suspend fun track(row: TrackEntity) {
        if (replace) {
            check(tracks.insertTrack(row) == row.id)
        } else {
            val key = BackupCodec.identity(row)
            val existing = trackByContent[key]
            if (existing != null) {
                remappedTracks[row.id] = existing
                return
            }
            if (++mergedTrackCount > BackupCodec.MAX_ROWS) {
                throw BackupFailure("合并后轨迹将超过 10 万条，已取消合并。")
            }
            val id = tracks.insertTrack(row.copy(id = 0))
            check(id > 0)
            trackByContent[key] = id
            remappedTracks[row.id] = id
        }
        written++
    }

    suspend fun route(row: RouteEntity) {
        if (replace) {
            check(routes.insertRoute(row) == row.id)
        } else {
            // An independently deleted source track must not point to an unrelated local track.
            val mapped = row.copy(id = 0, sourceTrackId = row.sourceTrackId?.let(remappedTracks::get))
            if (!routeIdentities.add(BackupCodec.identity(mapped))) return
            if (++mergedRouteCount > BackupCodec.MAX_ROWS) {
                throw BackupFailure("合并后地点和路线将超过 10 万条，已取消合并。")
            }
            check(routes.insertRoute(mapped) > 0)
        }
        written++
    }
}
