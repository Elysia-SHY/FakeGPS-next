package com.mockrun.app.feature.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mockrun.app.core.designsystem.AtlasSectionLabel
import com.mockrun.app.util.DiagnosticJournal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The document picker must not be an implicit network share. No broad storage permission. */
internal object LocalDiagnosticDocument : ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String) =
        Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .putExtra(Intent.EXTRA_TITLE, input)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK && it.scheme == "content" }
}

internal class DiagnosticFileExport : ViewModel() {
    // Rotation keeps the exact reviewed report. Process death invalidates it; never silently write a new one.
    private var approved: String? = null
    var busy by mutableStateOf(false)
        private set
    fun begin(text: String) { approved = text; busy = true }
    fun cancel() { approved = null; busy = false }
    fun finish(app: Context, target: Uri?) {
        val text = approved
        approved = null
        if (target == null) { busy = false; return }
        if (text == null) {
            busy = false
            Toast.makeText(app, "诊断快照已失效，请重新预览并导出", Toast.LENGTH_LONG).show()
            return
        }
        viewModelScope.launch {
            val written = try {
                withContext(Dispatchers.IO) {
                    val stream = app.contentResolver.openOutputStream(target, "wt")
                        ?: return@withContext false
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                    true
                }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { false }
            busy = false
            Toast.makeText(app, if (written) "已保存诊断文本" else "保存失败，请重新选择本机位置",
                Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
internal fun CaptureDiagnosticCard(files: DiagnosticFileExport = viewModel()) {
    val app = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    var revision by remember { mutableIntStateOf(0) }
    var snapshot by remember { mutableStateOf<CaptureDiagnostics?>(null) }
    var preview by remember { mutableStateOf<CaptureDiagnostics?>(null) }
    var includeModule by rememberSaveable { mutableStateOf(false) }
    var privacyOn by remember { mutableStateOf(DiagnosticJournal.privacyProtected) }
    var showPrivacyConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(revision) {
        snapshot = withContext(Dispatchers.IO) { CaptureDiagnosticsReader.read(app) }
    }
    val save = rememberLauncherForActivityResult(LocalDiagnosticDocument) { files.finish(app, it) }
    AtlasSectionLabel("通用应用日志")
    AboutCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().toggleable(value = privacyOn, role = Role.Checkbox, onValueChange = { checked ->
                if (!checked) showPrivacyConfirm = true
                else {
                    DiagnosticJournal.setPrivacyProtected(true); privacyOn = true
                    includeModule = false; preview = null; revision++
                }
            }), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = privacyOn, onCheckedChange = null)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("保护隐私（不生成敏感日志）", style = MaterialTheme.typography.titleSmall)
                    Text(if (privacyOn) "只记录结构化事件、异常类别与调用点" else "已允许本次会话记录可选原始细节",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("覆盖定位与路线、环境采集、权限、录制、备份、更新、设置及应用错误。最近脱敏日志会跨进程重启保留；关闭保护后的原始细节仅在本次会话内存保留。",
                style = MaterialTheme.typography.bodySmall)
            Text("本机最近 ${snapshot?.journal?.entries?.size ?: 0} 条（最多 ${DiagnosticJournal.CAPACITY} 条）",
                style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = { revision++ }) { Text("刷新日志") }
                TextButton(onClick = { showClearConfirm = true }) { Text("清空通用日志") }
            }
        }
    }
    if (showPrivacyConfirm) AlertDialog(
        onDismissRequest = { showPrivacyConfirm = false },
        title = { Text("关闭隐私保护？") },
        text = { Text("关闭后，后续本应用日志可能包含位置、文件路径或应用信息等敏感内容。原始细节仅在本次会话内存，不自动上传；再次勾选或重启会清除这些原始细节。分享前请仔细预览。可能的凭据仍会过滤。") },
        confirmButton = { TextButton(onClick = {
            DiagnosticJournal.setPrivacyProtected(false); privacyOn = false; showPrivacyConfirm = false; revision++
        }) { Text("关闭保护") } },
        dismissButton = { TextButton(onClick = { showPrivacyConfirm = false }) { Text("取消") } }
    )
    if (showClearConfirm) AlertDialog(
        onDismissRequest = { showClearConfirm = false }, title = { Text("清空通用日志？") },
        text = { Text("仅删除通用诊断日志，不删除路线、收藏或环境指纹。") },
        confirmButton = { TextButton(onClick = {
            showClearConfirm = false; preview = null
            scope.launch { withContext(Dispatchers.IO) { DiagnosticJournal.clear() }; revision++ }
        }) { Text("清空") } },
        dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("取消") } }
    )
    AtlasSectionLabel("环境采集")
    AboutCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最近一次 BLE 采集", style = MaterialTheme.typography.titleMedium)
            Text(snapshot?.let { it.lastBle?.safeLine() ?: "本次打开应用后暂无采集记录" } ?: "正在读取…")
            snapshot?.let {
                Text("蓝牙：${it.adapter.title}　定位：${it.location.title}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("本应用进程模块信号：${it.ownModule.title}；最近系统模块心跳：${it.systemHeartbeat.title}。作用域以框架管理器为准。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("刷新只读状态，不会发起扫描。若要记录故障，请先在功能页复现，再回到这里。",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { revision++ }) { Text("刷新状态") }
        }
        SettingsDivider()
        SettingsRow(Icons.Default.Description, "查看诊断报告", "预览通用日志及环境采集信息，可复制或保存文本") {
            scope.launch {
                includeModule = false
                preview = withContext(Dispatchers.IO) { CaptureDiagnosticsReader.read(app) }
            }
        }
    }
    preview?.let { data ->
        val text = remember(data, includeModule) { data.render(includeModule && !data.journal.privacyProtected) }
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("诊断报告预览") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (data.journal.privacyProtected) "下方为脱敏报告。仅结构化事件和可公开核对的调用信息，不含精确坐标、设备标识、周边设备标识或原始系统日志。"
                        else "此报告可能包含敏感的本应用原始日志细节。请认真预览，勿上传至公开平台；不包含完整系统日志。",
                        style = MaterialTheme.typography.bodySmall)
                    if (!data.journal.privacyProtected) Row(Modifier.fillMaxWidth().toggleable(value = includeModule, role = Role.Checkbox,
                        onValueChange = { includeModule = it }),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeModule, onCheckedChange = null)
                        Text("附上本应用可见的 LSPosed 状态", Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider()
                    SelectionContainer { Text(text, style = MaterialTheme.typography.bodySmall) }
                    Text("AppOps 是系统策略快照；可结合通用日志定位其他故障，报告不会自动发给开发者。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = !files.busy, onClick = {
                    files.begin(text)
                    try { save.launch("FakeGPS-next-diagnostics.txt") }
                    catch (_: RuntimeException) {
                        files.cancel()
                        Toast.makeText(app, "无法打开本机文件选择器，可改用复制", Toast.LENGTH_LONG).show()
                    }
                }) { Text("保存文本") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { preview = null }) { Text("关闭") }
                    TextButton(onClick = {
                        val copied = try {
                            val clip = ClipData.newPlainText("FakeGPS-next 诊断", text)
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            app.getSystemService(ClipboardManager::class.java)?.let {
                                it.setPrimaryClip(clip); true
                            } ?: false
                        } catch (_: RuntimeException) { false }
                        Toast.makeText(app, if (copied) "已复制诊断报告" else "复制失败，可改用保存文本", Toast.LENGTH_SHORT).show()
                    }) { Text("复制") }
                }
            }
        )
    }
}
