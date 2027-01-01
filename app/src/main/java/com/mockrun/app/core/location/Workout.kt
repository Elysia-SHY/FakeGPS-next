package com.mockrun.app.core.location

import android.content.Context
import com.mockrun.app.domain.model.RouteMode
import kotlin.math.roundToLong

enum class GoalKind(val label: String) {
    FREE("自由"), DISTANCE("距离"), TIME("时长"), LAPS("圈数"), INTERVAL("分段计划")
}

data class Stage(val seconds: Int, val speed: Float) {
    init { require(seconds in 1..86400 && RouteMotion.validSpeed(speed)) }
}

/** Durations are active simulation time, never wall-clock time. */
data class Workout(val kind: GoalKind = GoalKind.FREE, val amount: Int = 0, val stages: List<Stage> = emptyList()) {
    init {
        require(when (kind) {
            GoalKind.FREE -> amount == 0
            GoalKind.DISTANCE -> amount in 1..1000000
            GoalKind.TIME -> amount in 1..86400
            GoalKind.LAPS -> amount in 1..1000
            GoalKind.INTERVAL -> stages.size in 1..24 && stages.sumOf { it.seconds } <= 86400
        })
    }

    val active get() = kind != GoalKind.FREE
    val durationMs get() = when (kind) {
        GoalKind.TIME -> amount * 1000L
        GoalKind.INTERVAL -> stages.sumOf { it.seconds } * 1000L
        else -> Long.MAX_VALUE
    }

    fun mode(requested: RouteMode) =
        if (active && requested == RouteMode.ONE_WAY) RouteMode.PING_PONG else requested

    fun finishMetres(leg: Double, mode: RouteMode) = when (kind) {
        GoalKind.DISTANCE -> amount.toDouble()
        GoalKind.LAPS -> leg * amount * if (mode == RouteMode.LOOP) 1 else 2
        else -> Double.POSITIVE_INFINITY
    }

    fun phase(ms: Long): Int {
        if (kind != GoalKind.INTERVAL) return -1
        var until = 0L
        stages.forEachIndexed { i, stage ->
            until += stage.seconds * 1000L
            if (ms < until) return i
        }
        return stages.lastIndex
    }

    fun target(ms: Long, fallback: Float) = stages.getOrNull(phase(ms))?.speed ?: fallback

    fun nextBoundary(ms: Long): Long {
        if (kind != GoalKind.INTERVAL) return durationMs
        return stages.take(phase(ms) + 1).sumOf { it.seconds } * 1000L
    }

    fun fraction(ms: Long, metres: Double, lap: Int, mode: RouteMode, leg: Float) = when (kind) {
        GoalKind.FREE -> leg
        GoalKind.DISTANCE -> (metres / amount).toFloat()
        GoalKind.LAPS -> (lap + leg) / (amount * if (mode == RouteMode.LOOP) 1 else 2)
        else -> ms.toFloat() / durationMs
    }.coerceIn(0f, 1f)

    fun label() = when (kind) {
        GoalKind.FREE -> "自由运动"
        GoalKind.DISTANCE -> "$amount 米"
        GoalKind.LAPS -> "$amount 圈"
        GoalKind.TIME -> clock(durationMs)
        GoalKind.INTERVAL -> "${stages.size} 段 · ${clock(durationMs)}"
    }

    fun progress(ms: Long, metres: Double, lap: Int, mode: RouteMode) = when (kind) {
        GoalKind.DISTANCE -> "${metres.toInt()} / $amount 米"
        GoalKind.LAPS -> "${if (mode == RouteMode.LOOP) lap else lap / 2} / $amount 圈"
        GoalKind.INTERVAL -> "第 ${phase(ms)+1}/${stages.size} 段 · 剩余 ${clock(durationMs-ms)}"
        GoalKind.TIME -> "剩余 ${clock(durationMs-ms)}"
        else -> ""
    }

    fun estimate(leg: Double, mode: RouteMode, speed: Float): String {
        if (!active) return ""
        if (durationMs != Long.MAX_VALUE) return "计划时长 ${clock(durationMs)}"
        val distance = finishMetres(leg, mode)
        return if (distance <= 0) "选好路线后估算" else
            "按巡航速度约 ${clock((distance * 3600 / speed).roundToLong())}，未计转弯、起停与疲劳"
    }

    fun encode() = "${kind.name}|$amount|" + stages.joinToString(",") { "${it.seconds}@${it.speed}" }
    fun store(context: Context) = RouteHealth.options(context).edit().putString("workout", encode()).apply()

    companion object {
        fun clock(ms: Long): String {
            val seconds = (ms.coerceAtLeast(0) + 999) / 1000
            return "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
        }
        fun decode(value: String): Workout {
            if (value.isBlank()) return Workout()
            require(value.length < 1024)
            val parts = value.split('|')
            require(parts.size == 3)
            val stages = if (parts[2].isEmpty()) emptyList() else parts[2].split(',').map {
                Stage(it.substringBefore('@').toInt(), it.substringAfter('@').toFloat())
            }
            return Workout(GoalKind.valueOf(parts[0]), parts[1].toInt(), stages)
        }
        fun load(context: Context) = runCatching {
            decode(RouteHealth.options(context).getString("workout", "").orEmpty())
        }.getOrDefault(Workout())
    }
}
