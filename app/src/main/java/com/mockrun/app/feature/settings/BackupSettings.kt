package com.mockrun.app.feature.settings

import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mockrun.app.MainActivity
import com.mockrun.app.core.data.backup.RestoreMode
import com.mockrun.app.core.designsystem.AtlasSectionLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException

@Composable
internal fun BackupSettings(model: BackupViewModel = viewModel()) {
    val context = LocalContext.current
    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(model::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::preview)
    }
    AtlasSectionLabel("数据迁移")
    AboutCard {
        SettingsRow(Icons.Default.Save, "导出备份", "选择保存位置，写入后自动回读校验") {
            val time = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            try {
                create.launch("FakeGPS-next-$time.fgbackup")
            } catch (_: Exception) {
                model.pickerFailed()
            }
        }
        SettingsDivider()
        SettingsRow(Icons.Default.FileOpen, "从文件恢复", "先检查内容，再合并记录或完整恢复") {
            try {
                open.launch(arrayOf("*/*"))
            } catch (_: Exception) {
                model.pickerFailed()
            }
        }
    }
    AtlasSectionLabel("备份范围")
    AboutCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("收藏地点与路线、航点、录制轨迹与收藏标记、上次选择的位置，以及外观、壁纸、巡航、步频、收藏偏移和摇杆大小。")
            Text("不含未保存的草稿、运行状态、系统授权、设备绑定配置或环境采集数据。步频只迁移模式和数值，开关保留本机选择。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    AtlasSectionLabel("安全保存")
    AboutCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("备份未加密，含位置和可能的私人照片。请存到「下载」等卸载不会清除的位置，不要放在应用目录里。")
            Text("只打开自己信任的备份。SHA-256 用于检测文件损坏，不能证明来源。卸载前请在另一处保留副本。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    when (val state = model.state) {
        BackupUi.Idle -> Unit
        is BackupUi.Busy -> AlertDialog(
            onDismissRequest = {},
            title = { Text(state.label) },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = {}
        )
        is BackupUi.Review -> if (state.confirming) {
            AlertDialog(
                onDismissRequest = model::dismiss,
                title = { Text("替换本机数据？") },
                text = {
                    Text("本机现有 ${state.preview.localRoutes} 条地点和路线、${state.preview.localTracks} 条轨迹，以及可迁移设置和壁纸，将被整份替换。未保存的草稿也会失去。\n\n请先单独备份本机数据。此操作成功后不可撤销。",
                        Modifier.verticalScroll(rememberScrollState()))
                },
                confirmButton = {
                    TextButton(onClick = { model.restore(RestoreMode.REPLACE_ALL) }) {
                        Text("确认替换", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = model::dismiss) { Text("返回预览") } }
            )
        } else {
            BackupReview(state, model)
        }
        is BackupUi.Message -> AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(state.title) },
            text = { Text(state.text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    if (state.relaunch) {
                        // A plain Activity.recreate() would retain stale ViewModels, selections and drafts.
                        context.startActivity(Intent.makeRestartActivityTask(ComponentName(context, MainActivity::class.java)))
                    } else model.dismiss()
                }) { Text(if (state.relaunch) "重新进入应用" else "知道了") }
            }
        )
    }
}

@Composable
private fun BackupReview(state: BackupUi.Review, model: BackupViewModel) {
    val summary = state.preview.summary
    val time = remember(summary.created) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(summary.created))
    }
    AlertDialog(
        onDismissRequest = model::dismiss,
        title = { Text("备份预览") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$time  ·  ${summary.version}", style = MaterialTheme.typography.bodySmall)
                Text(summary.counts, style = MaterialTheme.typography.titleMedium)
                Text("其中收藏轨迹 ${summary.favorites} 条 · 已保存 ${summary.preferences} 项偏好 · " +
                    if (summary.wallpaper) "含自定义壁纸" else "无自定义壁纸")
                Text("文件校验通过 · 尚未改动数据", color = MaterialTheme.colorScheme.primary)
                HorizontalDivider()
                Text("仅合并记录：保留本机数据与偏好，跳过内容完全相同的记录。同名但内容或创建时间不同的记录会保留。")
                Text("完整恢复：替换本机收藏、轨迹、偏好和壁纸。建议在新安装的设备上使用。")
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Button(onClick = { model.restore(RestoreMode.MERGE_LIBRARY) }, Modifier.fillMaxWidth()) {
                    Text("仅合并记录")
                }
                Row {
                    TextButton(onClick = model::dismiss) { Text("取消") }
                    TextButton(onClick = model::confirmReplacement) { Text("完整恢复") }
                }
            }
        }
    )
}

/** Gate initialization of the appearance, app navigation and cached preference readers. */
@Composable
internal fun BackupRecoveryGate(onReady: () -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            context.backupRepository().recoverInterrupted()
            onReady()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.padding(28.dp).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
            if (!failed) {
                CircularProgressIndicator()
                Text("正在检查上次恢复…")
            } else {
                Text("无法完成安全恢复", style = MaterialTheme.typography.titleLarge)
                Text("为避免覆盖数据，已暂停进入应用。请释放存储空间后重试，不要卸载或清除数据。")
                Button(onClick = { attempt++ }) { Text("重试") }
                TextButton(onClick = onExit) { Text("退出") }
            }
        }
    }
}
