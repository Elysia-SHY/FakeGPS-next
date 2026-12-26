package com.mockrun.app.feature.settings

import com.mockrun.app.core.location.fingerprint.SourceState
import org.junit.Assert.*
import org.junit.Test

class CaptureDiagnosticsTest {
    private fun sample(vararg events: CaptureAttempt) = CaptureDiagnostics(
        81, 37, listOf(PermissionReading(PermissionField.SCAN, Grant.YES, OpMode.IGNORED)),
        AdapterStatus.NO_CONNECT, SwitchStatus.ON, ModuleObservation.NOT_SEEN, ModuleObservation.SEEN, events.toList()
    )

    @Test fun idleReportDoesNotAssumeAWorkingScan() {
        val text = sample().render()
        assertTrue(text.contains("暂无记录"))
        assertTrue(text.contains("无法查询"))
        assertFalse(text.contains("正常"))
    }

    @Test fun runtimeGrantAndPolicyCanDisagree() {
        assertTrue(sample().render().contains("附近设备 · 扫描：已获准（AppOps：忽略）"))
    }

    @Test fun moduleSignalsRequireOptInAndCannotCertifyScope() {
        val info = sample()
        assertFalse(info.render().contains("LSPosed"))
        assertFalse(info.render().contains("心跳"))
        assertFalse(info.render(true).contains("LSPosed"))
        val allowed = info.copy(journal = info.journal.copy(privacyProtected = false)).render(true)
        assertTrue(allowed.contains("本应用进程模块信号：未检测到"))
        assertTrue(allowed.contains("最近系统模块心跳：已检测到"))
        assertTrue(allowed.contains("具体作用域请以框架管理器为准"))
    }

    @Test fun exportAllowlistRejectsUnrecognizedFieldsAndVendorValues() {
        val injected = "MAC=01:02:03:04:05:06;SSID=home;lat=31.22"
        val text = sample(CaptureAttempt(injected, SourceState.FAILED, 924353771)).render()
        assertFalse(text.contains(injected))
        assertFalse(text.contains("924353771"))
        assertTrue(text.contains("其他阶段 / 失败 / 未知的系统回调码"))
    }

    @Test fun observedCountOnlyForCompletedScan() {
        assertTrue(sample(CaptureAttempt("WINDOW", SourceState.OK, null, 3)).render().contains("发现数量：3"))
        assertTrue(sample(CaptureAttempt("WINDOW", SourceState.NO_BROADCAST, null, 0)).render().contains("发现数量：0"))
        assertFalse(sample(CaptureAttempt("START", SourceState.FAILED, null, 7)).render().contains("发现数量"))
    }

    @Test fun reportKeepsOnlySixMostRecentResultsInOrder() {
        val items = (1..8).map { CaptureAttempt("CALLBACK", SourceState.FAILED, it) }
        val data = sample(*items.toTypedArray())
        val text = data.render()
        assertFalse(text.contains("已存在相同扫描"))
        assertFalse(text.contains("应用注册失败"))
        assertTrue(text.contains("1. 扫描回调 / 失败 / 3 · 系统内部错误"))
        assertTrue(text.contains("6. 扫描回调 / 失败 / 未知的系统回调码"))
        assertSame(items.last(), data.lastBle)
    }
}
