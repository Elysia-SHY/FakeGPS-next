package com.mockrun.app.core.location

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

enum class OutputStatus(val label: String) {
    UNKNOWN("未确认"), WRITTEN("已写入"), FAILED("失败"), DENIED("权限不足")
}
enum class RouteIssue(val suggestion: String) {
    DELAY("调度延迟，已限制补偿距离"),
    GAP("长时间中断，确认环境后继续"),
    ACCESS("定位权限不足，请检查精确定位和模拟位置授权"),
    POSITION("连续定位写入失败，请检查系统定位服务"),
    STEPS("步频不可用，请检查 Root 及模块作用域"),
    STORAGE("断点保存失败，请检查剩余空间"),
    RECOVERY("检测到中断，请从路线任务中选择续跑"),
    ENGINE("路线运行异常，请检查路线后继续")
}

data class RouteQuality(
    val frames: Int = 0, val late: Int = 0, val failures: Int = 0,
    val position: OutputStatus = OutputStatus.UNKNOWN,
    val sensor: OutputStatus = OutputStatus.UNKNOWN,
    val events: List<String> = emptyList()
) {
    fun report() = buildString {
        appendLine("FakeGPS · 路线运行质量")
        appendLine("采样 $frames 次 · 延迟 $late 次 · 定位写入失败 $failures 次")
        appendLine("本地定位 ${position.label} · 步频写入 ${sensor.label}")
        appendLine("目标应用接收情况未知")
        events.forEach { appendLine(it) }
    }
}

object RouteHealth {
    val interrupted = MutableStateFlow(false)
    val quality = MutableStateFlow(RouteQuality())
    @Volatile var stepFailures = 0
        private set
    @Volatile var generation = 0L
        private set
    @Synchronized fun reset() {
        generation++
        stepFailures = 0
        interrupted.value = false
        quality.value = RouteQuality()
    }
    @Synchronized fun retrySteps() {
        generation++
        stepFailures = 0
        quality.update { it.copy(sensor = OutputStatus.UNKNOWN) }
    }
    @Synchronized fun sensor(session: Long, ok: Boolean) {
        if (session != generation) return
        stepFailures = if (ok) 0 else stepFailures + 1
        quality.update { it.copy(sensor = if (ok) OutputStatus.WRITTEN else OutputStatus.FAILED) }
    }
    fun event(issue: RouteIssue) {
        quality.update {
            val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
            it.copy(events = (listOf("$stamp  ${issue.suggestion}") + it.events).take(16))
        }
    }
    fun frame(gap: Long, status: OutputStatus) {
        quality.update {
            it.copy(frames = it.frames + 1, late = it.late + if (gap > 2000) 1 else 0,
                failures = it.failures + if (status == OutputStatus.FAILED || status == OutputStatus.DENIED) 1 else 0,
                position = status)
        }
    }

    fun options(context: Context) = context.getSharedPreferences("route_runtime", Context.MODE_PRIVATE)
}

internal class RecoveryPolicy {
    private var missing = 0
    private var disabled = 0
    fun position(status: OutputStatus): RouteIssue? {
        missing = if (status == OutputStatus.FAILED) missing + 1 else 0
        return when {
            status == OutputStatus.DENIED -> RouteIssue.ACCESS
            missing >= 3 -> RouteIssue.POSITION
            else -> null
        }
    }
    fun degraded(requested: Boolean, enabled: Boolean, failures: Int): Boolean {
        disabled = if (requested && !enabled) disabled + 1 else 0
        return requested && (disabled >= 3 || failures >= 3)
    }
    companion object { const val LONG_GAP = 30_000L }
}
