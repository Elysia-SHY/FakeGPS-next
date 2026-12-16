package com.mockrun.app.core.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.mockrun.app.core.data.db.RouteDatabase
import com.mockrun.app.core.designsystem.BackgroundThemeManager
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.UUID

/**
 * Room rolls back both user tables together, but preferences and wallpaper live outside SQL.
 * Before changing them, fsync an undo image and publish it by atomic rename. A random receipt
 * is written INSIDE the same SQLite transaction as the restored rows. On process restart:
 * - matching receipt: both parts committed; discard only the private journal;
 * - otherwise: SQLite already rolled back; replay the external undo image, idempotently.
 * There is no schema bump and no destructive database migration. The receipt never leaves the app.
 */
internal class RestoreJournal(private val context: Context, private val db: RouteDatabase) {
    companion object {
        private fun pendingFile(context: Context) = File(context.noBackupFilesDir, "restore-v1.pending")
        fun pending(context: Context) = pendingFile(context).exists()
        private const val TABLE = "fg_restore_receipt"
    }

    private val pending get() = pendingFile(context)
    private val wallpaper get() = BackgroundThemeManager.getWallpaperFile(context)

    fun snapshot(dir: File, journal: Boolean): Pair<Map<Int, Any>, File?> =
        BackgroundThemeManager.withBackupLock(replacing = journal) {
            val settings = PortableSettings.snapshot(context)
            val include = if (journal) wallpaper.isFile && wallpaper.length() > 0
                else PortableSettings.hasWallpaper(settings)
            val picture = if (include) {
                val copy = File(dir, if (journal) "old-picture" else "export-picture")
                if (wallpaper.length() > 64L * 1024 * 1024) {
                    throw BackupFailure("当前壁纸超过 64 MB，请先单独保存并更换较小的壁纸。")
                }
                wallpaper.copyTo(copy)
            } else null
            settings to picture
        }

    suspend fun prepare(dir: File): UUID {
        check(!pending.exists())
        val token = UUID.randomUUID()
        val staged = File(dir, "undo")
        val (settings, picture) = snapshot(dir, journal = true)
        BackupCodec.write(staged, settings, picture, token = token)
        Files.move(staged.toPath(), pending.toPath(), ATOMIC_MOVE)
        return token
    }

    private fun install(snapshot: BackupData) {
        BackgroundThemeManager.withBackupLock(replacing = true) {
            val image = snapshot.wallpaper
            if (image != null) {
                // Staged on the same private volume; flush before the rename and receipt.
                FileOutputStream(image, true).use { it.fd.sync() }
                Files.move(image.toPath(), wallpaper.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } else {
                Files.deleteIfExists(wallpaper.toPath())
            }
            PortableSettings.install(context, snapshot.settings)
        }
    }

    fun applyAndMark(token: UUID, incoming: BackupData) {
        check(db.inTransaction() && pending.exists())
        install(incoming)
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TABLE IF NOT EXISTS $TABLE (id INTEGER PRIMARY KEY, token TEXT NOT NULL)")
        sql.execSQL("INSERT OR REPLACE INTO $TABLE(id,token) VALUES(1,?)", arrayOf(token.toString()))
    }

    /** Invoked only after the Room transaction has returned successfully. */
    fun finish() {
        check(pending.delete() || !pending.exists())
    }

    suspend fun recover(dir: File) {
        if (!pending.exists()) return
        val old = BackupCodec.read(pending, File(dir, "undo-picture"), journal = true)
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            val hasReceipt = sql.query(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='$TABLE'"
            ).use { it.moveToFirst() }
            val committed = hasReceipt && sql.query("SELECT token FROM $TABLE WHERE id=1").use {
                it.moveToFirst() && it.getString(0) == old.token.toString()
            }
            if (!committed) install(old)
        }
        finish()
    }
}
