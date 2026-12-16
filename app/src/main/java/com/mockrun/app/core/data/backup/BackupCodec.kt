package com.mockrun.app.core.data.backup

import android.graphics.BitmapFactory
import com.mockrun.app.BuildConfig
import com.mockrun.app.core.data.db.RouteDatabase
import com.mockrun.app.core.data.db.RouteEntity
import com.mockrun.app.core.data.db.TrackEntity
import com.mockrun.app.core.designsystem.BackgroundThemeManager
import com.mockrun.app.domain.model.RouteMode
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID

internal class BackupFailure(val explanation: String) : Exception(explanation)

internal data class BackupSummary(
    val version: String,
    val created: Long,
    val bookmarks: Int,
    val routes: Int,
    val tracks: Int,
    val favorites: Int,
    val preferences: Int,
    val wallpaper: Boolean,
    val checksum: String
) {
    val total get() = bookmarks + routes + tracks
    val counts get() = "地点 $bookmarks · 路线 $routes · 轨迹 $tracks"
}

internal data class BackupData(
    val summary: BackupSummary,
    val settings: Map<Int, Any>,
    val wallpaper: File?,
    val token: UUID
)

/**
 * FGN backup v1. All integers big-endian. No ZIP, file names, Java serialization,
 * database files, SQL, or unbounded object graphs are accepted from outside the app.
 * The final 32 bytes authenticate integrity against accidental damage, NOT the author.
 */
internal object BackupCodec {
    const val MAX_FILE = 512L * 1024 * 1024
    const val MAX_ROWS = 100_000
    private const val MAX_ROUTE = 1536 * 1024
    private const val MAX_TRACK = 32 * 1024 * 1024
    private const val MAX_PICTURE = 64 * 1024 * 1024
    private const val NAME_BYTES = 4 * 4096
    private const val FORMAT = 1
    private const val SCHEMA = 3
    private const val MAGIC = 0x46474e42 // FGNB
    private const val JOURNAL = 0x46474e4a // FGNJ; internal only

    private fun checkLength(length: Long) {
        if (length > MAX_FILE) throw BackupFailure("备份超过 512 MB 上限，未导入或替换数据。")
    }

    fun copyBounded(input: InputStream, output: OutputStream): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return total
            require(read > 0)
            total += read
            checkLength(total)
            output.write(buffer, 0, read)
        }
    }

    suspend fun write(
        file: File,
        settings: Map<Int, Any>,
        wallpaper: File?,
        db: RouteDatabase? = null, // null only for private external-state rollback journals
        token: UUID = UUID.randomUUID()
    ) {
        val internal = db == null
        if (!internal) {
            PortableSettings.validate(settings)
            require(PortableSettings.hasWallpaper(settings) == (wallpaper != null))
        }
        FileOutputStream(file).use { raw ->
            val digest = MessageDigest.getInstance("SHA-256")
            val checked = DigestOutputStream(raw.buffered(64 * 1024), digest)
            val out = DataOutputStream(checked)
            out.writeInt(if (internal) JOURNAL else MAGIC)
            out.writeInt(FORMAT)
            out.writeInt(SCHEMA)
            out.writeLong(token.mostSignificantBits)
            out.writeLong(token.leastSignificantBits)
            out.writeLong(System.currentTimeMillis())
            out.writeUTF(BuildConfig.VERSION_NAME)
            PortableSettings.write(out, settings)
            val bytes = wallpaper?.length() ?: 0L
            if (bytes > MAX_PICTURE) throw BackupFailure("自定义壁纸超过 64 MB，请先另存壁纸并更换为较小的图片。")
            out.writeInt(bytes.toInt())
            if (wallpaper != null) {
                require(bytes > 0)
                wallpaper.inputStream().use { copyExactly(it, out, bytes.toInt()) }
            }
            val tracks = db?.trackDao()?.backupIds(MAX_ROWS + 1).orEmpty()
            val routes = db?.routeDao()?.backupIds(MAX_ROWS + 1).orEmpty()
            if (tracks.size > MAX_ROWS || routes.size > MAX_ROWS) {
                throw BackupFailure("单类记录超过 10 万条，无法完整导出。")
            }
            out.writeInt(tracks.size)
            for (id in tracks) {
                out.track(requireNotNull(db!!.trackDao().getTrackById(id)))
                checkLength(out.size().toLong() + 32)
            }
            out.writeInt(routes.size)
            for (id in routes) {
                out.route(requireNotNull(db!!.routeDao().getRouteById(id)))
                checkLength(out.size().toLong() + 32)
            }
            checked.on(false)
            out.write(digest.digest())
            out.flush()
            raw.fd.sync()
        }
    }

    suspend fun read(
        file: File, wallpaperTarget: File,
        journal: Boolean = false,
        onTrack: suspend (TrackEntity) -> Unit = {},
        onRoute: suspend (RouteEntity) -> Unit = {}
    ): BackupData {
        checkLength(file.length())
        val digest = MessageDigest.getInstance("SHA-256")
        val checked = DigestInputStream(file.inputStream().buffered(64 * 1024), digest)
        DataInputStream(checked).use { input ->
            if (input.readInt() != (if (journal) JOURNAL else MAGIC)) {
                throw BackupFailure("这不是 FakeGPS-next 的备份文件，请选择 .fgbackup 文件。")
            }
            if (input.readInt() != FORMAT || input.readInt() != SCHEMA) {
                throw BackupFailure("不支持该备份格式或数据版本。请使用兼容版本的应用。")
            }
            val token = UUID(input.readLong(), input.readLong())
            val created = input.readLong().also { require(it >= 0L) }
            val version = input.readUTF().also { require(it.matches(Regex("[a-zA-Z0-9.+_-]{1,64}"))) }
            val settings = PortableSettings.read(input)
            val pictureSize = input.readInt().also { require(it in 0..MAX_PICTURE) }
            if (!journal) {
                PortableSettings.validate(settings)
                require((pictureSize > 0) == PortableSettings.hasWallpaper(settings))
            }
            val wallpaper = if (pictureSize == 0) null else {
                wallpaperTarget.outputStream().use { copyExactly(input, it, pictureSize) }
                wallpaperTarget
            }
            val trackCount = input.readInt().also { require(it in 0..MAX_ROWS) }
            require(!journal || trackCount == 0)
            var favoriteCount = 0
            var previousId = 0L
            repeat(trackCount) {
                val track = input.track()
                require(track.id > previousId && track.id < Long.MAX_VALUE)
                previousId = track.id
                require(track.name.length <= 4096)
                require(track.distanceMeters.isFinite() && track.distanceMeters >= 0.0)
                require(track.avgSpeedKmh.isFinite() && track.avgSpeedKmh >= 0f)
                require(track.pointCount == countValidatedPoints(track.pointsJson, track = true))
                require(track.durationMs >= 0 && track.stepCount >= 0 && track.avgCadenceSpm >= 0)
                if (track.isFavorite) favoriteCount++
                onTrack(track)
            }
            val routeCount = input.readInt().also { require(it in 0..MAX_ROWS) }
            require(!journal || routeCount == 0)
            previousId = 0L
            var bookmarks = 0
            repeat(routeCount) {
                val route = input.route()
                require(route.id > previousId && route.id < Long.MAX_VALUE)
                previousId = route.id
                require(route.name.length <= 4096)
                require(route.sourceTrackId == null || route.sourceTrackId > 0)
                require(RouteMode.entries.any { it.name == route.mode })
                if (countValidatedPoints(route.waypointsJson, track = false) == 1) bookmarks++
                onRoute(route)
            }
            checked.on(false)
            val expected = ByteArray(32)
            input.readFully(expected)
            if (!MessageDigest.isEqual(expected, digest.digest()) || input.read() != -1) {
                throw BackupFailure("备份校验失败，文件可能损坏或不完整。请重新导出。")
            }
            if (!journal && wallpaper != null) validateImage(wallpaper)
            val summary = BackupSummary(
                version, created, bookmarks, routeCount - bookmarks, trackCount, favoriteCount,
                settings.size, wallpaper != null, expected.hex()
            )
            return BackupData(summary, settings, wallpaper, token)
        }
    }

    private fun validateImage(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width !in 1..32_768 || height !in 1..32_768 || width.toLong() * height > 256_000_000L) {
            throw BackupFailure("壁纸尺寸无效或过大（最长边 32768，最多 2.56 亿像素）。请更换较小的壁纸。")
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = BackgroundThemeManager.calculateInSampleSize(
                bounds.outWidth, bounds.outHeight, 256, 256
            )
        }
        requireNotNull(BitmapFactory.decodeFile(file.path, options)).recycle()
    }

    private fun DataOutputStream.string(value: String, max: Int): Int {
        require(value.length <= max)
        val bytes = value.encodeToByteArray(throwOnInvalidSequence = true)
        require(bytes.size <= max)
        writeInt(bytes.size)
        write(bytes)
        return bytes.size
    }

    private fun DataInputStream.string(max: Int): String {
        val size = readInt()
        // The source is a seekable, fully staged private file, never a provider pipe.
        require(size in 0..max && size <= available())
        return ByteArray(size).also { readFully(it) }.decodeToString(throwOnInvalidSequence = true)
    }

    private fun DataOutputStream.route(row: RouteEntity) {
        writeLong(row.id)
        val nameSize = string(row.name, NAME_BYTES)
        string(row.waypointsJson, MAX_ROUTE - nameSize)
        writeLong(row.createdAt)
        writeUTF(row.mode)
        writeLong(row.sourceTrackId ?: 0L)
    }

    private fun DataInputStream.route(): RouteEntity {
        val id = readLong()
        val name = string(NAME_BYTES)
        return RouteEntity(
            id, name, string(MAX_ROUTE - name.toByteArray().size),
            readLong(), readUTF(), readLong().takeUnless { it == 0L }
        )
    }

    private fun DataOutputStream.track(row: TrackEntity) {
        writeLong(row.id)
        string(row.name, NAME_BYTES)
        string(row.pointsJson, MAX_TRACK)
        writeDouble(row.distanceMeters)
        writeLong(row.durationMs)
        writeFloat(row.avgSpeedKmh)
        writeInt(row.avgCadenceSpm)
        writeLong(row.stepCount)
        writeInt(row.pointCount)
        writeLong(row.startedAt)
        writeLong(row.endedAt)
        writeBoolean(row.isClosed)
        writeBoolean(row.hasAltitude)
        writeBoolean(row.isFavorite)
    }

    private fun DataInputStream.track() = TrackEntity(
        readLong(), string(NAME_BYTES), string(MAX_TRACK),
        readDouble(), readLong(), readFloat(), readInt(), readLong(), readInt(),
        readLong(), readLong(), strictBoolean(), strictBoolean(), strictBoolean()
    )

    /** Compare the saved content, not IDs assigned independently on two devices. */
    fun identity(track: TrackEntity) = fingerprint { this.track(track.copy(id = 0)) }
    fun identity(route: RouteEntity) = fingerprint { this.route(route.copy(id = 0)) }

    private fun fingerprint(write: DataOutputStream.() -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val stream = object : OutputStream() {
            override fun write(b: Int) = digest.update(b.toByte())
            override fun write(b: ByteArray, off: Int, len: Int) = digest.update(b, off, len)
        }
        DataOutputStream(stream).apply(write)
        return digest.digest().hex()
    }

    private fun ByteArray.hex(): String {
        val digits = "0123456789abcdef"
        return buildString(size * 2) {
            this@hex.forEach { byte ->
                append(digits[(byte.toInt() ushr 4) and 15])
                append(digits[byte.toInt() and 15])
            }
        }
    }

    private fun copyExactly(input: InputStream, output: OutputStream, total: Int) {
        val buffer = ByteArray(64 * 1024)
        var remaining = total
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(remaining, buffer.size))
            require(read > 0)
            output.write(buffer, 0, read)
            remaining -= read
        }
    }
}
