package com.mockrun.app.core.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    // IDs only: never put the full track history into a single CursorWindow or List.
    @Query("SELECT id FROM routes ORDER BY id LIMIT :limit")
    suspend fun backupIds(limit: Int): List<Long>

    @Query("DELETE FROM routes")
    suspend fun clearForRestore()

    @Query("SELECT * FROM routes ORDER BY createdAt DESC")
    fun getAllRoutes(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id = :id LIMIT 1")
    suspend fun getRouteById(id: Long): RouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoute(route: RouteEntity): Long

    @Update
    suspend fun updateRoute(route: RouteEntity)

    // 修改元数据不回写 UI 中的旧航点快照，也不覆盖另一项并发编辑。
    @Query("UPDATE routes SET name = :name WHERE id = :id")
    suspend fun renameRoute(id: Long, name: String): Int

    @Query("""UPDATE routes SET name = :name WHERE id = :id AND name = :oldName
        AND createdAt = :created AND waypointsJson = :points""")
    suspend fun fillBookmarkName(id: Long, oldName: String, created: Long, points: String, name: String): Int

    @Query("UPDATE routes SET mode = :mode WHERE id = :id")
    suspend fun setRouteMode(id: Long, mode: String): Int

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun deleteRouteById(id: Long)
}
