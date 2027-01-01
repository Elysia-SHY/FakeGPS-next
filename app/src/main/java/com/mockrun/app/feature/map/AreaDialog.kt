package com.mockrun.app.feature.map

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.location.*
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.*
import kotlin.math.*

private enum class Engine(val label: String) {
    PUBLIC("公共路网"), OFFLINE("离线"), CUSTOM("自建路网"), OSRM("OSRM")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AreaDialog(
    center: WayPoint, anchors: List<WayPoint>, suggestion: Route?,
    auto: Boolean, setAuto: (Boolean) -> Unit, close: () -> Unit, accept: (Route) -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { RouteHealth.options(ctx) }
    val scope = rememberCoroutineScope()
    val opener = LocalUriHandler.current
    var tool by remember { mutableStateOf(AreaTool.TRACK) }
    var source by remember { mutableStateOf(if (suggestion == null) Engine.PUBLIC else Engine.OFFLINE) }
    var custom by remember(source) { mutableStateOf(prefs.getString("server_${source.name}", "").orEmpty()) }
    var radius by remember { mutableIntStateOf(700) }
    var exclude by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(400) }
    var cache by remember { mutableStateOf(false) }
    var hasFile by remember { mutableStateOf(AreaSource.file(ctx).exists()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var routes by remember { mutableStateOf(listOfNotNull(suggestion)) }
    var index by remember { mutableIntStateOf(0) }
    var reversed by remember { mutableStateOf(false) }
    fun clear() { routes = emptyList(); index = 0; error = ""; reversed = false }
    val area = if (box && anchors.size == 2) Region.box(anchors.first(),anchors.last()) else Region.around(center,radius)
    val via = tool == AreaTool.VIA
    val osrm = source == Engine.OSRM
    val endpoint = if (osrm && custom.isBlank()) "https://router.project-osrm.org/" else custom.trim()
    val valid = when {
        via && anchors.size !in 2..12 -> "请先在地图上按顺序点选 2–12 个途经点"
        !osrm && !area.valid -> "范围过大或无效，请缩小到对角线 4.5 公里内"
        !osrm && via && !anchors.all(area::contains) -> "请调整地图中心或扩大范围，覆盖全部途经点"
        source == Engine.OFFLINE && !hasFile -> "请导入 Overpass JSON，或先在线保存一个区域"
        (osrm || source == Engine.CUSTOM) && runCatching { AreaSource.endpoint(endpoint.trimEnd('/') + "/") }.isFailure ->
            "请填写不含账号、参数和片段的 HTTPS 地址"
        else -> ""
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") {
            clear()
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val raw = requireNotNull(ctx.contentResolver.openInputStream(uri)).use { it.readMapResponse(AreaSource.LIMIT) }
                        val data = org.json.JSONObject(raw)
                        val items = data.getJSONArray("elements")
                        require(!data.has("remark") && items.length() in 1..20000 &&
                            (0 until items.length()).any { items.optJSONObject(it)?.has("geometry") == true })
                        AreaSource.save(ctx,raw)
                    }
                    hasFile = true
                    error = "已导入，请将地图移到对应区域后规划"
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = "无法导入，请使用含 out geom 的 Overpass JSON（最大 4 MB）" }
                finally { busy = false }
            }
        }
    }
    fun search() {
        clear()
        busy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (osrm) {
                        val a = anchors.first()
                        val b = anchors.last()
                        val result = RoadRoutingHelper.calculateRoute(a.latitude, a.longitude, b.latitude, b.longitude,
                            RoadMode.WALKING, endpoint, anchors.drop(1).dropLast(1))
                        if (result == null || result.waypoints.size < 2) throw java.io.IOException()
                        listOf(Route(name = "OSRM 途经路线", waypoints = result.waypoints))
                    } else {
                        val raw = if (source == Engine.OFFLINE) AreaSource.file(ctx).readText()
                            else AreaSource.fetch(area, tool == AreaTool.TRACK, if (source == Engine.CUSTOM) endpoint else "")
                        val paths = AreaPlanner(area, tool, if (exclude && tool != AreaTool.TRACK) 40 else 0)
                            .generate(raw, anchors, target)
                        currentCoroutineContext().ensureActive()
                        if (source != Engine.OFFLINE && cache && paths.isNotEmpty()) AreaSource.save(ctx,raw)
                        paths
                    }
                }
                if (source == Engine.CUSTOM || osrm) prefs.edit().putString("server_${source.name}",custom).apply()
                hasFile = AreaSource.file(ctx).exists()
                routes = result
                if (result.isEmpty()) error = when (tool) {
                    AreaTool.TRACK -> "没有完整跑道。可扩大范围，或回到路线页用「识别操场」尝试卫星图。"
                    AreaTool.LOOP -> "未找到完整环线，请扩大范围。仅有跑道的离线文件不含街道路网。"
                    AreaTool.VIA -> "途经点距可用节点超过 60 米或道路不连通，请重新选点。"
                }
            } catch (e: CancellationException) { throw e }
            catch (_: MapResponseTooLarge) { error = "路网超过 4 MB，请缩小范围" }
            catch (_: java.io.IOException) { error = "无法获取路网，请重试或换用离线数据、自建服务" }
            catch (_: Exception) { error = "路网数据无效或不完整，请缩小区域或更换来源" }
            finally { busy = false }
        }
    }
    val selected = routes.getOrNull(index)
    val scroll = rememberScrollState()
    LaunchedEffect(selected) { if (selected != null) scroll.animateScrollTo(scroll.maxValue) }
    AlertDialog(onDismissRequest = close, title = { Text("智能路线") }, text = {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AreaTool.entries.forEach { t ->
                    FilterChip(t == tool, {
                        clear(); tool = t
                        if (t != AreaTool.VIA && osrm) source = Engine.PUBLIC
                        if (t == AreaTool.VIA) box = false
                    }, { Text(t.title) }, enabled = !busy)
                }
            }
            Text(when (tool) {
                AreaTool.TRACK -> "按地图中心就近推荐已标注的闭合跑道。"
                AreaTool.LOOP -> "沿已连通的步行路网找环线，优先接近目标长度。"
                AreaTool.VIA -> "按手绘航点顺序沿路连接。当前 ${anchors.size} 个点。"
            }, style = MaterialTheme.typography.bodySmall)
            if (!osrm) {
                if (!via) Row {
                    Checkbox(box, { clear(); box = it }, enabled = !busy && anchors.size == 2)
                    Text("用手绘的两个点框选矩形", Modifier.padding(top=10.dp))
                }
                if (!box) {
                    Text("中心向四周各 ${radius} 米")
                    Slider(radius.toFloat(), { clear(); radius = it.roundToInt() }, valueRange = 200f..1500f,
                        steps = 12, enabled = !busy)
                }
                if (tool != AreaTool.TRACK) Row {
                    Checkbox(exclude, { clear(); exclude = it }, enabled = !busy)
                    Text("绕开区域中心 40 米", Modifier.padding(top = 10.dp))
                }
                if (tool == AreaTool.LOOP) {
                    Text("期望单圈 ${target} 米")
                    Slider(target.toFloat(), { clear(); target = it.roundToInt() }, valueRange = 100f..3000f,
                        steps = 28, enabled = !busy)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Engine.entries.filter { via || it != Engine.OSRM }.forEach { e ->
                    FilterChip(source == e, { clear(); source = e }, { Text(e.label) }, enabled = !busy)
                }
            }
            if (source == Engine.CUSTOM || osrm) OutlinedTextField(custom, { clear(); custom = it.take(256) },
                label = { Text(if (osrm) "OSRM 根地址（可留空）" else "Overpass HTTPS 接口") },
                enabled = !busy, singleLine = true)
            Text(when (source) {
                Engine.PUBLIC -> "查询会发送区域边界到 overpass-api.de，失败时尝试 overpass.private.coffee。"
                Engine.CUSTOM -> "仅向所填 Overpass 地址发送边界。成功后在本机记住地址。"
                Engine.OSRM -> "将发送所有途经点到所填服务，留空使用 router.project-osrm.org。道路类型取决于服务端配置。"
                Engine.OFFLINE -> "使用本机最后保存的区域，不联网规划。导入将替换旧区域。"
            }, style = MaterialTheme.typography.bodySmall)
            if (source == Engine.OFFLINE) Row {
                TextButton({ picker.launch(arrayOf("application/json","text/plain","application/octet-stream")) }, enabled = !busy) { Text("导入 JSON") }
                if (hasFile) TextButton({
                    if (AreaSource.file(ctx).delete()) { clear(); hasFile = false; setAuto(false) }
                }, enabled = !busy) { Text("清除区域") }
            } else if (!osrm) Row {
                Checkbox(cache, { cache = it }, enabled = !busy)
                Text("保存本次区域供离线使用（覆盖）", Modifier.padding(top = 8.dp))
            }
            if (hasFile) Row {
                Checkbox(auto, setAuto, enabled = !busy)
                Text("移动地图时自动推荐离线跑道", Modifier.padding(top = 8.dp))
            }
            if (valid.isNotEmpty() || error.isNotEmpty()) Text(error.ifEmpty { valid }, style = MaterialTheme.typography.bodySmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            else OutlinedButton({ search() }, enabled = valid.isEmpty(), modifier = Modifier.fillMaxWidth()) { Text("查找路线") }
            if (selected != null) {
                Text("${index+1}/${routes.size} · ${selected.name} · ${selected.totalDistanceMeters.roundToInt()} 米")
                if (tool == AreaTool.TRACK) Text("地图标注可能是场地外围，采用前请核对形状和长度。",style = MaterialTheme.typography.bodySmall)
                val line = remember(selected,reversed) { if (reversed) selected.waypoints.reversed() else selected.waypoints }
                PreviewPath(line)
                Row {
                    if (routes.size > 1) TextButton({ index = (index+1)%routes.size }) { Text("换一条") }
                    TextButton({ reversed = !reversed }) { Text(if (reversed) "恢复方向" else "反向") }
                }
            }
            Text("仅依据已标注的路网，不能保证实际通行。", style = MaterialTheme.typography.bodySmall)
            TextButton({ runCatching { opener.openUri("https://www.openstreetmap.org/copyright") } }) {
                Text("© OpenStreetMap contributors · ODbL", style = MaterialTheme.typography.labelSmall)
            }
        }
    }, confirmButton = {
        Button({ selected?.let { accept(if (reversed) it.copy(waypoints = it.waypoints.reversed()) else it) } },
            enabled = selected != null && !busy) { Text("采用路线") }
    }, dismissButton = { TextButton(close) { Text("取消") } })
}

@Composable
private fun PreviewPath(points: List<WayPoint>) {
    val color = MaterialTheme.colorScheme.primary
    val coords = remember(points) {
        val p = points.first()
        points.map { Offset(((it.longitude-p.longitude)*cos(Math.toRadians(p.latitude))).toFloat(),
            (p.latitude-it.latitude).toFloat()) }
    }
    Canvas(Modifier.fillMaxWidth().height(118.dp).padding(10.dp)) {
        val x = coords.minOf { it.x }; val y = coords.minOf { it.y }
        val w = coords.maxOf { it.x } - x; val h = coords.maxOf { it.y } - y
        val factor = min(size.width / max(w, 1e-8f),size.height / max(h, 1e-8f))
        val origin = center - Offset(w/2+x,h/2+y)*factor
        val path = Path()
        coords.forEachIndexed { i, pt ->
            val v = origin + pt * factor
            if (i == 0) path.moveTo(v.x,v.y) else path.lineTo(v.x,v.y)
        }
        drawPath(path,color,style = Stroke(3.dp.toPx()))
        drawCircle(color,6.dp.toPx(),origin)
    }
}
