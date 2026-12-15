package com.mockrun.app.feature.map.tabs

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.AppShapes
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.WayPoint
import java.util.Locale

private fun distance(meters: Double) =
    if (meters < 1000) "%.0f 米".format(meters) else "%.2f 公里".format(meters / 1000)

@Composable
internal fun WaypointEditor(
    points: List<WayPoint>,
    onRemove: (Int) -> Unit,
    onReverse: () -> Unit,
    onClear: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    var confirmClear by remember(points) { mutableStateOf(false) }
    val total = remember(points) { Route(name = "", waypoints = points).totalDistanceMeters }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("航点编辑", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        AnimatedContent(distance(total), label = "routeLength",
            transitionSpec = { fadeIn(tween(165)) togetherWith fadeOut(tween(100)) }
        ) { Text(it, style = MaterialTheme.typography.titleMedium, color = colors.primary) }
    }
    Column(Modifier.fillMaxWidth().clip(AppShapes.panel)
        .background(colors.primary.copy(alpha = 0.07f)).padding(12.dp)) {
        if (points.isEmpty()) {
            Text("从起点开始", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("搜索或移动地图，添加第一个航点。添加后可在这里逐点查看距离、删除航点或反转路线。",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        } else {
            val state = rememberLazyListState()
            LaunchedEffect(points) { state.scrollToItem(points.lastIndex) }
            LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(points) { i, _ ->
                    FilterChip(selected = selected == i, onClick = { selected = i },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary
                        ),
                        label = { Text(when (i) {
                            0 -> "起点"
                            points.lastIndex -> "终点"
                            else -> "第 ${i + 1} 点"
                        }) })
                }
            }
            val point = points[selected]
            val segment = if (selected == 0) "路线起点" else
                "距上一点 " + distance(Route.haversineDistance(points[selected - 1], point))
            Crossfade(segment to point, animationSpec = tween(145), label = "pointDetail") { (label, p) ->
                Column {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Text("%.5f, %.5f".format(Locale.US, p.latitude, p.longitude),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onReverse, enabled = points.size >= 2, modifier = Modifier.weight(1.25f)) {
            Icon(Icons.Default.SwapHoriz, null, Modifier.size(18.dp))
            Text("反转路线")
        }
        TextButton(onClick = { onRemove(selected) }, enabled = points.isNotEmpty(), modifier = Modifier.weight(1f)) {
            Text("删除此点")
        }
        IconButton(onClick = { confirmClear = true }, enabled = points.isNotEmpty()) {
            Icon(Icons.Default.DeleteOutline, "清空全部")
        }
    }
    if (confirmClear) {
        AlertDialog(onDismissRequest = { confirmClear = false },
            title = { Text("清空全部航点？") },
            text = { Text("将移除当前规划的 ${points.size} 个航点，已保存的路线不受影响。") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) { Text("清空", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } })
    }
}
