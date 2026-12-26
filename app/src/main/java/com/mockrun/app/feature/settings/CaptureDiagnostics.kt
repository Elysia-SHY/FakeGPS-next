package com.mockrun.app.feature.settings

import com.mockrun.app.core.location.fingerprint.SourceState
import com.mockrun.app.util.JournalSnapshot

/** Data minimization by construction. Never add platform exception text, scan results, a
 * fingerprint, package inventory, a device name, an identifier or coordinates to this model. */
internal enum class Grant(val title: String) {
    YES("已获准"), NO("未获准"), UNKNOWN("无法读取")
}

internal enum class PermissionField(val title: String) {
    FINE("精确位置"), COARSE("大致位置"), SCAN("附近设备 · 扫描"),
    CONNECT("附近设备 · 连接"), LEGACY_BT("旧版蓝牙"), LEGACY_ADMIN("旧版蓝牙管理"),
    NOTIFICATIONS("通知"), ACTIVITY("身体活动"), PHONE("电话状态"), WIFI_STATE("Wi-Fi 状态"),
    MOCK_LOCATION("模拟位置（AppOps）")
}

internal enum class OpMode(val title: String) {
    ALLOWED("允许"), FOREGROUND("仅前台"), DEFAULT("系统默认"), IGNORED("忽略"),
    ERRORED("拒绝"), UNKNOWN("未知"), NOT_APPLICABLE("不适用")
}

internal enum class AdapterStatus(val title: String) {
    ON("已开启"), OFF("已关闭"), TURNING_ON("正在开启"), TURNING_OFF("正在关闭"),
    NO_ADAPTER("没有蓝牙适配器"), NO_CONNECT("无法查询：缺少读取开关的权限"), UNKNOWN("无法读取")
}

internal enum class SwitchStatus(val title: String) {
    ON("已开启"), OFF("已关闭"), UNKNOWN("无法读取")
}

internal enum class ModuleObservation(val title: String) {
    SEEN("已检测到"), NOT_SEEN("未检测到"), UNKNOWN("无法读取")
}

internal data class PermissionReading(val field: PermissionField, val grant: Grant, val appOp: OpMode)

internal data class CaptureAttempt(val stage: String, val state: SourceState, val code: Int?, val discoveredCount: Int? = null) {
    // A closed vocabulary, even if a future producer changes stage or supplies a vendor code.
    fun safeLine(): String {
        val cause = when (code) {
            null -> null
            1 -> "1 · 已存在相同扫描"
            2 -> "2 · 应用注册失败"
            3 -> "3 · 系统内部错误"
            4 -> "4 · 功能不支持"
            5 -> "5 · 硬件资源不足"
            6 -> "6 · 启动过于频繁"
            else -> "未知的系统回调码"
        }
        return buildString {
            append(stageTitle(stage)); append(" / "); append(state.label)
            if (cause != null) { append(" / "); append(cause) }
            if (state == SourceState.OK || state == SourceState.NO_BROADCAST) {
                discoveredCount?.takeIf { it >= 0 }?.let { append(" / 发现数量："); append(it) }
            }
        }
    }

    private fun stageTitle(key: String): String = when (key) {
        "PERMISSIONS" -> "权限预检"
        "HARDWARE" -> "硬件能力"
        "LOCATION_SWITCH" -> "系统定位开关"
        "RADIO" -> "蓝牙开关"
        "SCANNER" -> "获取扫描器"
        "START" -> "启动扫描"
        "CALLBACK" -> "扫描回调"
        "STOP" -> "停止扫描"
        "WINDOW" -> "扫描窗口结束"
        else -> "其他阶段"
    }
}

internal data class CaptureDiagnostics(
    val versionCode: Int,
    val sdk: Int,
    val permissions: List<PermissionReading>,
    val adapter: AdapterStatus,
    val location: SwitchStatus,
    val ownModule: ModuleObservation,
    val systemHeartbeat: ModuleObservation,
    val events: List<CaptureAttempt>,
    val journal: JournalSnapshot = JournalSnapshot(emptyList(), true, true),
    val wifi: SwitchStatus = SwitchStatus.UNKNOWN,
    val network: SwitchStatus = SwitchStatus.UNKNOWN,
    val overlay: SwitchStatus = SwitchStatus.UNKNOWN,
    val batteryExemption: SwitchStatus = SwitchStatus.UNKNOWN,
    val installPermission: SwitchStatus = SwitchStatus.UNKNOWN
) {
    val lastBle: CaptureAttempt? get() = events.lastOrNull()

    // The screen, clipboard and SAF file all use the same formatter. Clipboard/export omit
    // module activity unless explicitly included. Nothing is automatically stored or uploaded.
    fun render(includeModule: Boolean = false) = buildString {
        appendLine("FakeGPS-next · 通用应用诊断 v2")
        appendLine("应用版本码：$versionCode  |  Android API：$sdk")
        appendLine()
        appendLine("【当前状态】")
        appendLine("蓝牙开关：${adapter.title}")
        appendLine("系统定位开关：${location.title}")
        appendLine("Wi-Fi 开关：${wifi.title}")
        appendLine("网络已验证：${network.title}")
        appendLine("悬浮窗权限：${overlay.title}")
        appendLine("电池优化豁免：${batteryExemption.title}")
        appendLine("安装未知应用权限：${installPermission.title}")
        for (p in permissions) {
            append(p.field.title); append("："); append(p.grant.title)
            if (p.appOp != OpMode.NOT_APPLICABLE) { append("（AppOps："); append(p.appOp.title); append("）") }
            appendLine()
        }
        appendLine()
        appendLine("【本次打开应用以来的 BLE 记录 · 由旧到新，最多 6 次】")
        val recent = events.takeLast(6)
        if (recent.isEmpty()) append("暂无记录；请先回到功能页复现环境采集，再返回此页。")
        else append(recent.mapIndexed { index, result -> "${index + 1}. ${result.safeLine()}" }.joinToString("\n"))
        if (includeModule && !journal.privacyProtected) {
            appendLine(); appendLine()
            appendLine("【LSPosed · 本应用可见的信号】")
            appendLine("本应用进程模块信号：${ownModule.title}")
            appendLine("最近系统模块心跳：${systemHeartbeat.title}")
            append("具体作用域请以框架管理器为准。")
        }
        appendLine(); appendLine()
        append(journal.render(includeModule && !journal.privacyProtected))
    }
}
