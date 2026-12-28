package com.mockrun.app.core.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mockrun.app.core.data.db.RouteDao
import com.mockrun.app.core.data.db.RouteEntity
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import com.mockrun.app.util.Diag
import com.mockrun.app.util.logFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.lang.reflect.Type
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RouteRepository @Inject constructor(
    private val routeDao: RouteDao,
    private val gson: Gson
) {
    val routes: Flow<List<Route>> = routeDao.getAllRoutes().map { list ->
        list.map { it.toDomain() }
    }.flowOn(Dispatchers.Default)

    suspend fun getRoute(id: Long): Route? = withContext(Dispatchers.Default) {
        routeDao.getRouteById(id)?.toDomain()
    }

    suspend fun saveRoute(route: Route): Long = withContext(Dispatchers.Default) {
        routeDao.insertRoute(route.toEntity())
    }

    suspend fun updateRoute(route: Route) = withContext(Dispatchers.Default) {
        routeDao.updateRoute(route.toEntity())
    }

    suspend fun renameRoute(id: Long, name: String): Boolean =
        name.isNotBlank() && name.length <= MAX_NAME_LENGTH && routeDao.renameRoute(id, name) > 0

    suspend fun setRouteMode(id: Long, mode: RouteMode): Boolean = routeDao.setRouteMode(id, mode.name) > 0

    suspend fun deleteRoute(id: Long) = routeDao.deleteRouteById(id)

    suspend fun fillBookmarkName(expected: Route, name: String): Boolean = withContext(Dispatchers.Default) {
        val row = routeDao.getRouteById(expected.id) ?: return@withContext false
        if (row.toDomain() != expected || expected.waypoints.size != 1 || name.isBlank() ||
            name.length > MAX_NAME_LENGTH) return@withContext false
        routeDao.fillBookmarkName(row.id, row.name, row.createdAt, row.waypointsJson, name) == 1
    }

    private fun RouteEntity.toDomain(): Route {
        val wps: List<WayPoint> = runCatching {
            val parsed: List<WayPoint?>? = gson.fromJson(waypointsJson, WAYPOINT_LIST_TYPE)
            parsed.orEmpty().requireNoNulls().also { points ->
                require(points.all { it.isValid() }) { "Invalid route coordinates" }
            }
        }.logFailure("RouteRepository", "parse waypoints for route '$name'", Diag.Level.DEBUG)
            .getOrDefault(emptyList())
        return Route(
            id = id,
            name = name,
            waypoints = wps,
            createdAt = createdAt,
            mode = RouteMode.fromName(mode),
            sourceTrackId = sourceTrackId
        )
    }

    private fun WayPoint.isValid() =
        latitude in -90.0..90.0 && longitude in -180.0..180.0 && altitude.isFinite()

    /**
     * One serialized route occupies one SQLite row. Leave room below a typical 2 MiB
     * CursorWindow so the next library read won't fail because of a single imported row.
     */
    private fun Route.toEntity(): RouteEntity {
        require(waypoints.isNotEmpty() && waypoints.all { it.isValid() }) { "航点数据无效" }
        val json = gson.toJson(waypoints)
        if (json.length > MAX_ROW_BYTES || name.length > MAX_NAME_LENGTH ||
            json.toByteArray().size + name.toByteArray().size > MAX_ROW_BYTES
        ) throw RouteTooLargeException()
        return RouteEntity(
            id = id, name = name,
            waypointsJson = json,
            createdAt = createdAt,
            mode = mode.name,
            sourceTrackId = sourceTrackId
        )
    }

    internal class RouteTooLargeException : IllegalArgumentException("路线数据过大，请精简航点名称或分段导入")

    private companion object {
        private const val MAX_ROW_BYTES = 1536 * 1024
        private const val MAX_NAME_LENGTH = 4096
        /**
         * `List<WayPoint>` 的泛型类型，运行时显式组装。
         *
         * 不能写成 `object : TypeToken<List<WayPoint>>() {}`：该匿名子类在 release
         * 构建被 R8 处理后泛型签名丢失，Gson 会抛
         * `IllegalStateException: TypeToken must be created with a type argument`，
         * 且该异常发生在 runCatching 之外，会直接终止进程（真机崩溃栈已确认）。
         * [TypeToken.getParameterized] 不依赖签名保留，行为与混淆无关。
         */
        private val WAYPOINT_LIST_TYPE: Type =
            TypeToken.getParameterized(List::class.java, WayPoint::class.java).type
    }
}
