package com.mockrun.app.core.location

import android.content.Context
import com.mockrun.app.core.data.SimParamStore
import kotlin.math.*

enum class PaceMode(val label: String) { PRECISE("精确"), NATURAL("自然"), CUSTOM("高级") }

/** A bounded cruise envelope. Active route time excludes suspension, pauses and failed writes. */
data class MotionPlan(
    val mode: PaceMode = PaceMode.PRECISE,
    val rhythm: Int = 4,
    val fatigue: Int = 8
) {
    init { require(rhythm in 0..12 && fatigue in 0..25) }

    fun target(kmh: Float, activeMs: Long): Float {
        if (mode == PaceMode.PRECISE || !RouteMotion.validSpeed(kmh)) return kmh
        val seconds = activeMs.coerceAtLeast(0L) / 1000.0
        val variation = if (mode == PaceMode.NATURAL) 4 else rhythm
        val endurance = if (mode == PaceMode.NATURAL) 8 else fatigue
        val wave = 0.5 + 0.33 * sin(seconds / 7.3) + 0.17 * sin(seconds / 23.7)
        val warmup = min(variation, 6) * exp(-seconds / 45.0)
        val load = 1.0 - exp(-max(0.0, seconds - 180.0) / 1800.0)
        // Human effort fades out between running and motorised speeds.
        val weight = ((32.0 - kmh) / 14.0).coerceIn(0.0, 1.0)
        val reduction = weight * (max(warmup, variation * wave) + endurance * load)
        return (kmh * (1.0 - reduction / 100.0)).toFloat().coerceIn(SimParamStore.MIN_SPEED_KMH, kmh)
    }

    /** Continuous cadence across walk/jog transitions. Manual cadence remains authoritative. */
    fun cadence(kmh: Float, cadenceMode: CadenceMode): Int? {
        if (mode == PaceMode.PRECISE || cadenceMode != CadenceMode.AUTO || !kmh.isFinite() || kmh <= 0.1f) return null
        val i = speeds.indexOfFirst { it >= kmh }
        if (i < 0) return rates.last()
        val f = (kmh - speeds[i - 1]) / (speeds[i] - speeds[i - 1])
        return (rates[i - 1] + f * (rates[i] - rates[i - 1])).roundToInt()
    }

    fun store(c: Context) {
        RouteHealth.options(c).edit().putString("pace", mode.name)
            .putInt("rhythm", rhythm).putInt("fatigue", fatigue).apply()
    }

    companion object {
        private val speeds = floatArrayOf(0f, 3f, 5f, 8f, 12f, 18f, 24f)
        private val rates = intArrayOf(40, 95, 120, 160, 175, 185, 195)
        fun load(c: Context) = with(RouteHealth.options(c)) {
            MotionPlan(parse(getString("pace", null)), getInt("rhythm", 4).coerceIn(0, 12),
                getInt("fatigue", 8).coerceIn(0, 25))
        }
        fun parse(name: String?) = PaceMode.entries.firstOrNull { it.name == name } ?: PaceMode.PRECISE
    }
}
