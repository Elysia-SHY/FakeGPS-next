package com.mockrun.app.feature.mock

import com.mockrun.app.ui.navigation.TabBackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.mockrun.app.core.designsystem.*
import java.util.Locale

internal enum class FeaturePage(val title: String) {
    Home("功能"), Apps("多应用分流"), Places("环境指纹"), System("系统设置"), Help("定位帮助")
}

@Composable
internal fun FeatureDashboard(
    address: String,
    source: String,
    latitude: Double,
    longitude: Double,
    running: Boolean,
    joystick: Boolean,
    appCount: Int,
    placeCount: Int,
    onCopy: () -> Unit,
    onToggle: () -> Unit,
    onMap: () -> Unit,
    onRestore: () -> Unit,
    onJoystick: (Boolean) -> Unit,
    sharedBackdrop: LayerBackdrop? = null,
    joystickOptions: @Composable () -> Unit = {},
    details: @Composable (FeaturePage) -> Unit
) {
    var page by rememberSaveable { mutableStateOf(FeaturePage.Home) }
    val homeScroll = rememberScrollState()
    val back = { page = FeaturePage.Home }
    TabBackHandler(enabled = page != FeaturePage.Home, onBack = back)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        AtlasGlassPage(sharedBackdrop = sharedBackdrop) {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp)
                    .fillMaxSize().statusBarsPadding()
            ) {
                if (page != FeaturePage.Home) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                        IconButton(onClick = back, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "返回功能",
                                Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(page.title, Modifier.padding(horizontal = 56.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
                key(page) {
                    val scroll = if (page == FeaturePage.Home) homeScroll else rememberScrollState()
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll)
                            .padding(top = 8.dp, bottom = ScreenInsets.bottomInset()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (page == FeaturePage.Home) {
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("功能", Modifier.weight(1f).semantics { heading() },
                                    style = MaterialTheme.typography.headlineLarge)
                                AtlasStatusPill(
                                    if (running) "模拟中" else "待机",
                                    if (running) AtlasStatusTone.ACTIVE else AtlasStatusTone.NEUTRAL
                                )
                            }
                            PositionCard(address, source, latitude, longitude, running, onCopy, onToggle, onMap, onRestore)
                            AtlasSectionLabel("工具", Modifier.padding(horizontal = 16.dp))
                            FeatureGroup {
                                FeatureLine("悬浮摇杆", Icons.Default.SportsEsports) {
                                    Switch(joystick, onJoystick,
                                        modifier = Modifier.semantics { contentDescription = "悬浮摇杆" },
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = MaterialTheme.colorScheme.primary, checkedThumbColor = Color.White,
                                            uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
                                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                                        ))
                                }
                                if (joystick) joystickOptions()
                                InsetLine()
                                FeatureLink(FeaturePage.Apps, Icons.Default.GridView,
                                    if (appCount == 0) "未配置" else "$appCount 个应用") { page = FeaturePage.Apps }
                                InsetLine()
                                FeatureLink(FeaturePage.Places, Icons.Default.Fingerprint,
                                    if (placeCount == 0) "暂无记录" else "$placeCount 条记录") { page = FeaturePage.Places }
                            }
                            AtlasSectionLabel("管理与支持", Modifier.padding(horizontal = 16.dp))
                            FeatureGroup {
                                FeatureLink(FeaturePage.System, Icons.Default.Settings,
                                    "权限与后台") { page = FeaturePage.System }
                                InsetLine()
                                FeatureLink(FeaturePage.Help, Icons.AutoMirrored.Filled.Help,
                                    "") { page = FeaturePage.Help }
                            }
                        } else details(page)
                    }
                }
            }
        }
    }
}

@Composable
private fun PositionCard(
    address: String, source: String, latitude: Double, longitude: Double, running: Boolean,
    onCopy: () -> Unit, onToggle: () -> Unit, onMap: () -> Unit, onRestore: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val coordinates = remember(latitude, longitude) {
        String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
    }
    FeatureGroup {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, Modifier.size(18.dp), tint = colors.primary)
                Spacer(Modifier.width(5.dp))
                Text(source, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant)
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, "复制坐标", Modifier.size(19.dp), tint = colors.primary)
                }
            }
            Text(address.ifBlank { "位置待确认" }, style = MaterialTheme.typography.titleLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Text(coordinates, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = AppShapes.panel,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) colors.surfaceContainerHigh else colors.primary,
                    contentColor = if (running) colors.onSurface else colors.onPrimary
                )
            ) {
                Icon(if (running) Icons.Default.Stop else Icons.Default.PlayArrow, null, Modifier.size(21.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (running) "停止虚拟定位" else "开启虚拟定位", style = MaterialTheme.typography.titleSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PositionAction("地图选点", Icons.Default.Map, onMap)
                VerticalDivider(Modifier.height(18.dp), color = colors.outlineVariant)
                PositionAction("回到真机", Icons.Default.MyLocation, onRestore)
            }
        }
    }
}

@Composable
private fun RowScope.PositionAction(label: String, icon: ImageVector, action: () -> Unit) {
    TextButton(onClick = action, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun FeatureGroup(content: @Composable ColumnScope.() -> Unit) {
    AtlasGlassGroup(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
}

@Composable
private fun InsetLine() {
    HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), thickness = 0.5.dp)
}

@Composable
private fun FeatureLink(page: FeaturePage, icon: ImageVector, value: String, open: () -> Unit) {
    FeatureLine(page.title, icon, Modifier.clickable(role = Role.Button, onClick = open)) {
        if (value.isNotEmpty()) Text(value, Modifier.widthIn(max = 104.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun FeatureLine(
    title: String, icon: ImageVector, modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit
) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(title, Modifier.weight(1f).padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodyLarge)
        trailing()
    }
}
