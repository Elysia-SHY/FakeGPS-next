package com.mockrun.app.core.location

import android.content.Context
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** 用户可配置的收藏地点偏移范围，单位为米。 */
data class BookmarkOffsetSettings(
    val enabled: Boolean = false,
    val minRadiusMeters: Int = 1,
    val maxRadiusMeters: Int = 10
)

/** 收藏地点的偏好存储及米制随机偏移。原收藏坐标始终只读。 */
object BookmarkLocationOffset {
    const val MIN_RADIUS_METERS = 1
    const val MAX_RADIUS_METERS = 100

    private const val PREFS_NAME = "bookmark_location_settings"
    private const val KEY_ENABLED = "random_offset_enabled"
    private const val KEY_MIN_RADIUS = "random_offset_min_radius"
    private const val KEY_MAX_RADIUS = "random_offset_max_radius"
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun load(context: Context): BookmarkOffsetSettings {
        val defaults = BookmarkOffsetSettings()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BookmarkOffsetSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, defaults.enabled),
            minRadiusMeters = prefs.getInt(KEY_MIN_RADIUS, defaults.minRadiusMeters),
            maxRadiusMeters = prefs.getInt(KEY_MAX_RADIUS, defaults.maxRadiusMeters)
        ).normalized()
    }

    fun save(context: Context, settings: BookmarkOffsetSettings) {
        val normalized = settings.normalized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, normalized.enabled)
            .putInt(KEY_MIN_RADIUS, normalized.minRadiusMeters)
            .putInt(KEY_MAX_RADIUS, normalized.maxRadiusMeters)
            .apply()
    }

    /**
     * 关闭时原样返回；开启时在配置的圆环内按面积均匀采样。
     * 最小与最大距离相同表示固定距离、随机方向。
     */
    fun resolve(
        latitude: Double,
        longitude: Double,
        settings: BookmarkOffsetSettings,
        random: Random = Random.Default
    ): Pair<Double, Double> {
        if (!settings.enabled) return latitude to longitude

        val normalized = settings.normalized()
        val minRadius = normalized.minRadiusMeters.toDouble()
        val maxRadius = normalized.maxRadiusMeters.toDouble()
        val distance = if (minRadius == maxRadius) {
            minRadius
        } else {
            // 对半径平方采样，避免点集中在圆心附近。
            sqrt(random.nextDouble(minRadius * minRadius, maxRadius * maxRadius))
        }
        val bearing = random.nextDouble(0.0, Math.PI * 2.0)
        val angularDistance = distance / EARTH_RADIUS_METERS
        val startLat = Math.toRadians(latitude)
        val startLon = Math.toRadians(longitude)

        val endLat = asin(
            sin(startLat) * cos(angularDistance) +
                cos(startLat) * sin(angularDistance) * cos(bearing)
        )
        val endLon = startLon + atan2(
            sin(bearing) * sin(angularDistance) * cos(startLat),
            cos(angularDistance) - sin(startLat) * sin(endLat)
        )

        return Math.toDegrees(endLat).coerceIn(-90.0, 90.0) to
            ((Math.toDegrees(endLon) + 540.0) % 360.0) - 180.0
    }

    private fun BookmarkOffsetSettings.normalized(): BookmarkOffsetSettings {
        val first = minRadiusMeters.coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS)
        val second = maxRadiusMeters.coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS)
        return copy(
            minRadiusMeters = minOf(first, second),
            maxRadiusMeters = maxOf(first, second)
        )
    }
}
