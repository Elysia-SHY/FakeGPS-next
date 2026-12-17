package com.mockrun.app.core.data

import android.content.Context
import com.mockrun.app.domain.model.RouteMode

/**
 * 「巡航参数配置」页（模拟参数设置页）的本地持久化。
 *
 * 只记忆**参数设置**：巡航配速与运行方式。步频模式 / 自定义步频 / 步频与计步仿真开关
 * 由 [com.mockrun.app.core.location.CadencePrefs] 落盘，模拟开始时读取的是同一份值。
 *
 * 数据边界：路线航点、起终点与已规划路线**永不**从这里恢复，冷启动一律清空。
 */
object SimParamStore {

    private const val FILE = "fake_gps_sim_params"
    private const val KEY_SPEED_KMH = "cruise_speed_kmh"
    private const val KEY_ROUTE_MODE = "route_mode"

    const val DEFAULT_SPEED_KMH = 8f
    const val MIN_SPEED_KMH = 1f
    const val MAX_SPEED_KMH = 120f
    val speedRange = MIN_SPEED_KMH..MAX_SPEED_KMH

    /** Old service snapshots accepted arbitrary positive speeds, even above the old 80 km/h ceiling. */
    internal fun restoredSpeedKmh(speed: Float): Float =
        if (speed.isFinite() && speed > 0f) speed.coerceIn(speedRange) else DEFAULT_SPEED_KMH

    fun loadSpeedKmh(context: Context): Float =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getFloat(KEY_SPEED_KMH, DEFAULT_SPEED_KMH)
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_SPEED_KMH, MAX_SPEED_KMH)
            ?: DEFAULT_SPEED_KMH

    /** 用户每次拖动滑块 / 点预设都会走到这里，实时落盘。 */
    fun saveSpeedKmh(context: Context, speedKmh: Float) {
        if (!speedKmh.isFinite()) return
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_SPEED_KMH, speedKmh.coerceIn(MIN_SPEED_KMH, MAX_SPEED_KMH))
            .apply()
    }

    fun loadRouteMode(context: Context): RouteMode {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_ROUTE_MODE, null)
            ?: return RouteMode.ONE_WAY
        return runCatching { RouteMode.valueOf(raw) }.getOrDefault(RouteMode.ONE_WAY)
    }

    fun saveRouteMode(context: Context, mode: RouteMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_ROUTE_MODE, mode.name)
            .apply()
    }
}
