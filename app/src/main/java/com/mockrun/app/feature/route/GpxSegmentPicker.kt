package com.mockrun.app.feature.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun GpxSegmentPicker(
    requestId: Long,
    segments: List<GpxSegmentChoice>,
    standaloneWaypointCount: Int,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit
) {
    val noValidSegment = segments.none { it.pointCount >= 2 }
    var selected by remember(requestId) { mutableIntStateOf(-1) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("选择 GPX 路段") },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Text(
                        when {
                            noValidSegment -> "文件中没有至少包含 2 个点的路段。"
                            else -> "一次导入一段，分开的路段不会连成一条。"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (standaloneWaypointCount > 0) {
                    item {
                        Text(
                            "文件另有 $standaloneWaypointCount 个独立地标，不会添加到路线。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(segments, key = { it.index }) { segment ->
                    val enabled = segment.pointCount >= 2
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                            selected = selected == segment.index,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { selected = segment.index }
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == segment.index,
                            enabled = enabled,
                            onClick = null,
                            modifier = Modifier.padding(start = 2.dp, end = 12.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(segment.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "第 ${segment.index + 1} 段 · ${segment.pointCount} 个航点" +
                                    if (enabled) "" else "，至少需要 2 个",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = segments.any { it.index == selected && it.pointCount >= 2 },
                onClick = { onSelect(selected) }
            ) { Text("导入所选路段") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("取消") } }
    )
}

internal data class GpxSegmentChoice(val index: Int, val name: String, val pointCount: Int)
