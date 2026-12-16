package com.mockrun.app.core.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.io.IOException

private const val INLINE_TRACK_BYTES = 512 * 1024
private const val TRACK_CHUNK_CHARACTERS = 256 * 1024
private const val MAX_TRACK_READ_BYTES = 32 * 1024 * 1024

internal class TrackPayloadReadException(message: String, cause: Throwable? = null) : IOException(message, cause)
internal const val TRACK_INCOMPLETE_MESSAGE = "无法完整读取轨迹，原始记录未更改"

data class TrackReadHead(
    @Embedded val track: TrackEntity,
    val payloadBytes: Int,
    val payloadCharacters: Int
)

/** 列表页只读元数据，避免把 pointsJson 整行拉进内存。 */
data class TrackSummary(
    val id: Long,
    val name: String,
    val distanceMeters: Double,
    val durationMs: Long,
    val avgSpeedKmh: Float,
    val avgCadenceSpm: Int,
    val stepCount: Long,
    val pointCount: Int,
    val startedAt: Long,
    val isClosed: Boolean,
    val isFavorite: Boolean
)

@Dao
interface TrackDao {
    // IDs only: never put the full track history into a single CursorWindow or List.
    @Query("SELECT id FROM tracks ORDER BY id LIMIT :limit")
    suspend fun backupIds(limit: Int): List<Long>

    @Query("DELETE FROM tracks")
    suspend fun clearForRestore()


    @Query(
        "SELECT id, name, distanceMeters, durationMs, avgSpeedKmh, avgCadenceSpm, stepCount, pointCount, startedAt, isClosed, isFavorite " +
            "FROM tracks ORDER BY isFavorite DESC, startedAt DESC"
    )
    fun observeSummaries(): Flow<List<TrackSummary>>

    // Inline a normal-sized payload in one cursor row; don't ask Android to put
    // a very large, otherwise valid JSON column into its bounded CursorWindow.
    @Query(
        """
        SELECT id, name,
               CASE WHEN length(CAST(pointsJson AS BLOB)) <= $INLINE_TRACK_BYTES
                    THEN pointsJson ELSE '' END AS pointsJson,
               distanceMeters, durationMs, avgSpeedKmh, avgCadenceSpm, stepCount,
               pointCount, startedAt, endedAt, isClosed, hasAltitude, isFavorite,
               length(CAST(pointsJson AS BLOB)) AS payloadBytes,
               length(pointsJson) AS payloadCharacters
        FROM tracks WHERE id = :id LIMIT 1
        """
    )
    suspend fun readTrackHead(id: Long): TrackReadHead?

    @Query("SELECT substr(pointsJson, :start, :count) FROM tracks WHERE id = :id LIMIT 1")
    suspend fun readTrackChunk(id: Long, start: Int, count: Int): String?

    /**
     * All reads share a transaction snapshot; a concurrent delete cannot leave a
     * partially fetched track. SQLite TEXT offsets are Unicode code points, not
     * JVM UTF-16 code units or UTF-8 bytes. At up to 4 bytes per code point, a
     * chunk fits comfortably in a normal Android CursorWindow.
     */
    @Transaction
    suspend fun getTrackById(id: Long): TrackEntity? {
        val head = readTrackHead(id) ?: return null
        if (head.payloadBytes <= INLINE_TRACK_BYTES) return head.track
        if (head.payloadBytes > MAX_TRACK_READ_BYTES) throw TrackPayloadReadException("轨迹数据过大，原始记录仍保留")
        if (head.payloadCharacters <= 0) throw TrackPayloadReadException(TRACK_INCOMPLETE_MESSAGE)
        val buffer = StringBuilder(head.payloadCharacters)
        var read = 0
        var readBytes = 0
        while (read < head.payloadCharacters) {
            val count = minOf(TRACK_CHUNK_CHARACTERS, head.payloadCharacters - read)
            val chunk = readTrackChunk(id, read + 1, count) ?: throw TrackPayloadReadException(TRACK_INCOMPLETE_MESSAGE)
            if (chunk.codePointCount(0, chunk.length) != count) throw TrackPayloadReadException(TRACK_INCOMPLETE_MESSAGE)
            buffer.append(chunk)
            readBytes += chunk.toByteArray(Charsets.UTF_8).size
            read += count
        }
        if (readBytes != head.payloadBytes) throw TrackPayloadReadException(TRACK_INCOMPLETE_MESSAGE)
        return head.track.copy(pointsJson = buffer.toString())
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteTrackById(id: Long)
}
