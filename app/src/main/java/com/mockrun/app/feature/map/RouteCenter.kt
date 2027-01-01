package com.mockrun.app.feature.map

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.*
import com.mockrun.app.core.location.*
import com.mockrun.app.domain.model.Route
import com.mockrun.app.hook.HookStateBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouteCenter(
    route: Route?, point: RouteCheckpoint, busy: Boolean, root: Boolean, lap: Int,
    onStart: (RouteTask) -> Unit, close: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val glass = LocalLiquidGlassEnabled.current
    var health by remember { mutableStateOf(busy) }
    var revision by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<Result<TaskSummary>>?>(null) }
    var name by remember { mutableStateOf(route?.name.orEmpty().take(50)) }
    var deleting by remember { mutableStateOf<TaskSummary?>(null) }
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    fun launchTask(row: TaskSummary, restart: Boolean) {
        if (loading || busy) return
        loading = true
        scope.launch {
            val task = withContext(Dispatchers.IO) {
                runCatching { RouteTasks.read(context, row.id) }.getOrNull()
            }
            loading = false
            if (task == null) Toast.makeText(context, "无法读取这条路线", Toast.LENGTH_SHORT).show()
            else onStart(if (restart) task.copy(checkpoint = task.checkpoint.copy(
                metres = 0.0, elapsed = 0, steps = 0, stepFraction = 0.0)) else task)
        }
    }
    LaunchedEffect(revision, busy, health) {
        if (!health) rows = withContext(Dispatchers.IO) { RouteTasks.list(context) }
    }
    ModalBottomSheet(onDismissRequest = close, containerColor = Color.Transparent,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        AtlasSurface(modifier = Modifier.fillMaxWidth(), isLiquidGlass = glass,
            shape = AppShapes.sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer, elevation = 8.dp) {
            GlassDialogWindowEffect(glass)
            Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(!health, { health = false }, { Text("路线任务") })
                    FilterChip(health, { health = true }, { Text("运行诊断") })
                    Spacer(Modifier.weight(1f))
                    TextButton(close) { Text("关闭") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (health) {
                        if (busy) {
                            Text("${point.plan.mode.label} · 当前巡航目标 %.1f km/h".format(
                                point.plan.target(point.workout.target(point.elapsed, point.speed), point.elapsed)),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        if (busy && point.workout.active) Text(point.workout.progress(
                            point.elapsed, point.metres, lap, point.workout.mode(point.mode)))
                        RuntimePanel(root)
                    } else {
                        if (route != null) {
                            OutlinedTextField(name, { name = it.take(50) }, label = { Text("任务名称") },
                                singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(onClick = {
                                saving = true
                                val snapshot = route.copy(name = name.trim())
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        runCatching { RouteTasks.create(context, snapshot, point) }.isSuccess
                                    }
                                    saving = false
                                    if (ok) revision++
                                    Toast.makeText(context, if (ok) "已保存独立任务" else "保存失败，请检查存储空间", Toast.LENGTH_SHORT).show()
                                }
                            }, enabled = !saving && name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "另存当前进度" else "保存为新任务")
                            }
                        }
                        Text(if (busy) "请先停止当前路线再切换，已保存任务会保留进度。"
                            else "任务仅保存在本机。普通模拟停止后清除临时断点，未完成的任务可续跑。",
                            style = MaterialTheme.typography.bodySmall)
                        if (loading || rows == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (rows?.isEmpty() == true) Text("暂无任务，先选择或绘制一条路线。")
                        rows?.forEach { row ->
                            val task = row.getOrNull()
                            if (task == null) Text("有一个断点无法读取", color = MaterialTheme.colorScheme.error)
                            else with(task.checkpoint) {
                                HorizontalDivider()
                                Text((if (task.id == RouteTasks.TEMP) "临时断点 · " else "") + task.name,
                                    style = MaterialTheme.typography.titleMedium)
                                Text("${mode.label} · ${plan.mode.label} · $speed km/h\n${metres.toInt()} 米 · ${elapsed/1000} 秒 · $steps 步")
                                if (workout.active) Text("目标 · ${workout.label()}")
                                if (!busy) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton({ deleting = task }, enabled = !loading) { Text("删除") }
                                    if (metres > 0) TextButton({
                                        launchTask(task, true)
                                    }) { Text("从头开始") }
                                    FilledTonalButton({ launchTask(task, false) }, enabled = !loading) { Text(if (metres > 0) "续跑" else "启动") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { task ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除「${task.name}」及断点？") },
            confirmButton = { TextButton({
                deleting = null
                scope.launch {
                    withContext(Dispatchers.IO) { RouteTasks.delete(context, task.id) }
                    revision++
                }
            }) { Text("删除") } }, dismissButton = { TextButton({ deleting = null }) { Text("取消") } })
    }
}

@Composable
private fun RuntimePanel(root: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quality by RouteHealth.quality.collectAsState()
    val options = remember { RouteHealth.options(context) }
    var advanced by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri?.scheme == "content") scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                        it.write(quality.report())
                    }
                }.isSuccess
            }
            Toast.makeText(context, if (ok) "已导出脱敏报告" else "导出失败，请重新选择文件", Toast.LENGTH_SHORT).show()
        }
    }
    val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    Text("模块自检", style = MaterialTheme.typography.titleMedium)
    Text(if (fine) "精确定位已授权" else "请在系统权限中开启精确定位")
    Text(if (root) "Root 已确认" else "Root 未确认，步频可能不可用")
    Text(if (HookStateBridge.isSystemHookAlive()) "近期收到系统模块心跳" else "未观测到近期系统模块心跳")
    Text(quality.report().substringAfter('\n').substringBefore("目标应用") + "目标应用接收情况未知，请核对 LSPosed 作用域。")
    OutlinedButton({ export.launch("FakeGPS-runtime.txt") }) { Text("导出脱敏报告") }
    TextButton({ advanced = !advanced }) { Text(if (advanced) "收起高级设置" else "高级设置") }
    if (advanced) {
        listOf("strict" to "步频持续异常时暂停路线", "enhanced" to "增强后台运行（更耗电）").forEach { (key, label) ->
            var checked by remember(key) { mutableStateOf(options.getBoolean(key, false)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Switch(checked, { checked = it; options.edit().putBoolean(key, it).apply() })
            }
        }
    }
    Text("本次异常记录", style = MaterialTheme.typography.titleMedium)
    if (quality.events.isEmpty()) Text("暂未记录异常")
    quality.events.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}
