package com.mockrun.app.feature.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.location.*
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutDialog(value: Workout, route: Route, speed: Float, close: () -> Unit, save: (Workout) -> Unit) {
    var kind by remember { mutableStateOf(value.kind) }
    var amount by remember(kind) { mutableStateOf(if (kind == value.kind && value.amount > 0)
        value.amount.toString() else when (kind) {
            GoalKind.TIME -> "1800"
            GoalKind.DISTANCE -> "3000"
            else -> "5"
        }) }
    var stages by remember { mutableStateOf(value.stages.ifEmpty {
        listOf(Stage(300, 5f), Stage(900, 9f), Stage(180, 4f))
    }.map { it.seconds.toString() to it.speed.toString() }) }
    val candidate = runCatching {
        when (kind) {
            GoalKind.FREE -> Workout()
            GoalKind.INTERVAL -> Workout(kind, stages = stages.map { Stage(it.first.toInt(), it.second.toFloat()) })
            else -> Workout(kind, amount.toInt())
        }
    }.getOrNull()
    val mode = effectiveRouteMode(route, candidate?.mode(route.mode) ?: route.mode)
    val leg = remember(route, mode) { route.totalDistanceMeters + if (mode == RouteMode.LOOP) route.closingGapMeters else 0.0 }
    AlertDialog(onDismissRequest = close, title = { Text("运动目标") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GoalKind.entries.forEach { option ->
                    FilterChip(option == kind, { kind = option }, { Text(option.label) })
                }
            }
            when (kind) {
                GoalKind.FREE -> Text("按路线原有运行方式运动，不额外设置终点。")
                GoalKind.INTERVAL -> {
                    Text("按顺序执行，阶段速度替代巡航设置。总时长不超过 24 小时。")
                    stages.forEachIndexed { i, item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(item.first, { s -> stages = stages.toMutableList().apply {
                                set(i, item.copy(first = s.filter(Char::isDigit).take(5)))
                            } }, Modifier.weight(1f), label = { Text("第${i+1}段 秒") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                            OutlinedTextField(item.second, { s -> stages = stages.toMutableList().apply {
                                set(i, item.copy(second = s.replace(',', '.').take(6)))
                            } }, Modifier.weight(1f), label = { Text("km/h") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                        }
                    }
                    Row {
                        TextButton({ stages = stages + ("60" to "8") }, enabled = stages.size < 24) { Text("添加一段") }
                        TextButton({ stages = stages.dropLast(1) }, enabled = stages.size > 1) { Text("移除末段") }
                    }
                }
                else -> OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(7) },
                    label = { Text(when (kind) {
                        GoalKind.TIME -> "时长（1–86400 秒）"
                        GoalKind.LAPS -> "圈数（1–1000）"
                        else -> "距离（1–1000000 米）"
                    }) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            if (candidate == null) Text("请检查数值，速度范围 1–120 km/h", color = MaterialTheme.colorScheme.error)
            else if (candidate.active) {
                Text(candidate.estimate(leg, mode, speed), style = MaterialTheme.typography.bodyMedium)
                Text("达到目标自动结束。环形按闭合一圈计，其余路线自动折返，一去一回计一圈。暂停不计时。",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }, confirmButton = { Button({ candidate?.let(save) }, enabled = candidate != null) { Text("应用目标") } },
        dismissButton = { TextButton(close) { Text("取消") } })
}
