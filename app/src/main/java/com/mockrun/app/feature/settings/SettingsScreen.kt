package com.mockrun.app.feature.settings

import com.mockrun.app.ui.navigation.TabBackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.mockrun.app.BuildConfig
import com.mockrun.app.core.data.repository.VersionSyncManager
import com.mockrun.app.core.data.repository.VersionSyncStatus
import com.mockrun.app.core.designsystem.*

private enum class SettingsPage(val title: String) {
    Home("设置"), Appearance("外观"), Backup("备份与恢复"), Updates("版本更新"), Diagnostics("诊断与日志")
}

@Composable
fun SettingsScreen(
    onNavigateToLibrary: () -> Unit,
    sharedGlassBackdrop: LayerBackdrop? = null
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.Home) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val homeScroll = rememberScrollState()
    val back = { page = SettingsPage.Home }
    TabBackHandler(enabled = page != SettingsPage.Home, onBack = back)

    AtlasGlassPage(sharedBackdrop = sharedGlassBackdrop) {
        Column(
            modifier = Modifier.align(Alignment.TopCenter)
                .widthIn(max = 680.dp).fillMaxSize()
                .statusBarsPadding().imePadding()
                .padding(horizontal = 16.dp)
        ) {
            if (page != SettingsPage.Home) {
                Box(Modifier.fillMaxWidth().heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = back, modifier = Modifier.align(Alignment.CenterStart)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "返回设置",
                            modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(page.title, Modifier.padding(horizontal = 48.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                }
            }
            key(page) {
                val scroll = if (page == SettingsPage.Home) homeScroll else rememberScrollState()
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(scroll)
                        .padding(top = 12.dp, bottom = ScreenInsets.bottomInset()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (page) {
                        SettingsPage.Home -> SettingsHome(
                            navigate = { page = it },
                            openLibrary = onNavigateToLibrary,
                            openAbout = { showAbout = true }
                        )
                        SettingsPage.Appearance -> AppearanceSettings()
                        SettingsPage.Backup -> BackupSettings()
                        SettingsPage.Updates -> UpdateSettings()
                        SettingsPage.Diagnostics -> {
                            CaptureDiagnosticCard()
                            AtlasSectionLabel("设备信息 · 仅本页显示")
                            DiagnosticSettings()
                        }
                    }
                }
            }
        }
    }
    if (showAbout) AboutDetailsSheet { showAbout = false }
}

@Composable
private fun SettingsHome(
    navigate: (SettingsPage) -> Unit,
    openLibrary: () -> Unit,
    openAbout: () -> Unit
) {
    var notice by rememberSaveable { mutableStateOf(false) }
    if (notice) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { notice = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.mockrun.app.feature.disclaimer.DisclaimerGateScreen(
                onAccepted = {}, onDecline = { notice = false }, reviewOnly = true
            )
        }
    }
    val glass = LocalLiquidGlassEnabled.current
    val wallpaper by BackgroundThemeManager.hasCustomWallpaper
    val material = when {
        glass -> if (AppAppearancePreferences.detailedGlass.value) "液态玻璃 · 精细" else "液态玻璃 · 流畅"
        AppAppearancePreferences.liquidGlassEnabled.value -> "省电中，暂用实色"
        else -> "纯净实色"
    }
    val update = when (val status = VersionSyncManager.status.value) {
        is VersionSyncStatus.HasUpdate -> "新版本 ${status.info.versionName} 可用"
        is VersionSyncStatus.Checking -> "正在检查更新…"
        is VersionSyncStatus.UpToDate -> "已是最新版本"
        is VersionSyncStatus.Error -> "检查失败，查看详情或本地日志"
        VersionSyncStatus.Idle -> "检查更新与查看日志"
    }
    Text("设置", modifier = Modifier.padding(start = 4.dp, top = 10.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
    AtlasSectionLabel("偏好与数据")
    AboutCard {
        SettingsRow(Icons.Default.Palette, "外观", material + if (wallpaper) " · 自定义壁纸" else "") {
            navigate(SettingsPage.Appearance)
        }
        SettingsDivider()
        SettingsRow(Icons.Default.Folder, "路线库", "收藏路线、航点与 GPX 导入导出", openLibrary)
        SettingsDivider()
        SettingsRow(Icons.Default.Backup, "备份与恢复", "迁移收藏、轨迹、偏好与壁纸") {
            navigate(SettingsPage.Backup)
        }
    }
    AtlasSectionLabel("应用信息")
    AboutCard {
        SettingsRow(Icons.Default.SystemUpdate, "版本更新", update) { navigate(SettingsPage.Updates) }
        SettingsDivider()
        SettingsRow(Icons.Default.PhoneAndroid, "诊断与日志", "查看、复制或保存脱敏的环境采集报告") {
            navigate(SettingsPage.Diagnostics)
        }
        SettingsDivider()
        SettingsRow(Icons.Default.Description, "免责声明", "查看使用限制、权限与风险") { notice = true }
        SettingsDivider()
        SettingsRow(Icons.Default.Info, "关于与致谢", "FakeGPS-next  ·  ${BuildConfig.VERSION_NAME}", openAbout)
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun SettingsIcon(icon: ImageVector) {
    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(23.dp))
    }
}

@Composable
internal fun SettingsRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { SettingsIcon(icon) },
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = { Text(summary, style = MaterialTheme.typography.bodySmall) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline) }
    )
}
