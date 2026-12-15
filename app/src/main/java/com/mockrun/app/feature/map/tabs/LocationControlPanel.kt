package com.mockrun.app.feature.map.tabs
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontFamily

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mockrun.app.domain.model.MultiTargetRule
import com.mockrun.app.domain.model.Route
import com.mockrun.app.core.location.SearchResultItem
import com.mockrun.app.core.designsystem.AppShapes
import com.mockrun.app.core.designsystem.minTouchTarget
import com.mockrun.app.core.designsystem.AtlasSearchField
import com.mockrun.app.feature.map.MapSearchState
import com.mockrun.app.feature.map.MapDrawerStage
import com.mockrun.app.feature.map.ThreeStageMapDrawer

@Composable
fun LocationControlPanel(
    modifier: Modifier = Modifier,
    topChromeHeight: Dp = 0.dp,
    onPanelHeightChanged: (Int) -> Unit = {},
    isMockActive: Boolean,
    latitude: Double,
    longitude: Double,
    address: String,
    searchQuery: String,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    searchError: String? = null,
    savedLocations: List<Route> = emptyList(),
    savedTracks: List<Route> = emptyList(),
    activeRule: MultiTargetRule? = null,
    onSetTargetLocation: ((MultiTargetRule) -> Unit)? = null,
    onToggleTargetRule: ((MultiTargetRule, Boolean) -> Unit)? = null,
    onClearActiveTarget: (() -> Unit)? = null,
    onSearchQueryChange: (String) -> Unit,
    onSearchResultSelect: (SearchResultItem) -> Unit,
    onClearSearch: () -> Unit,
    onStartMock: () -> Unit,
    onStopMock: () -> Unit,
    onResetRealLocation: () -> Unit,
    onSaveLocation: () -> Unit,
    onSelectSavedRoute: (Route) -> Unit
) {
    val context = LocalContext.current
    // Page-local state: every entry starts collapsed, while an active search opens the middle
    // anchor so results are not stranded below the fold.
    var panelState by remember { mutableStateOf(MapDrawerStage.COLLAPSED) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank() && panelState == MapDrawerStage.COLLAPSED) {
            panelState = MapDrawerStage.HALF_EXPANDED
        }
    }

    val fullAddress = address.ifBlank { "地图选定点" }
    val position: @Composable () -> Unit = {
        LocationSummary(fullAddress, latitude, longitude, onResetRealLocation, onSaveLocation) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Coordinates", "$latitude, $longitude"))
            Toast.makeText(context, "已复制经纬度坐标", Toast.LENGTH_SHORT).show()
        }
    }

    ThreeStageMapDrawer(
        modifier = modifier,
        stage = panelState,
        onStageChange = { panelState = it },
        topChromeHeight = topChromeHeight,
        horizontalMargin = 12.dp,
        onHeightChanged = onPanelHeightChanged
    ) { drawerStage ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    top = if (drawerStage == MapDrawerStage.COLLAPSED) 0.dp else 8.dp,
                    bottom = if (drawerStage == MapDrawerStage.COLLAPSED) 12.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                if (drawerStage == MapDrawerStage.COLLAPSED) 8.dp else 10.dp
            )
        ) {

            // 2. Master Action & Search Rows
            if (activeRule != null) {
                val activeRuleColor = MaterialTheme.colorScheme.primary

                // A. Search Box (Full Width)
                Box(modifier = Modifier.fillMaxWidth()) {
                    AtlasSearchField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = "为 ${activeRule.appName} 搜索地点",
                        onClear = onClearSearch,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (drawerStage == MapDrawerStage.COLLAPSED) {
                    Button(
                        onClick = { onSetTargetLocation?.invoke(activeRule) },
                        enabled = onSetTargetLocation != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = AppShapes.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (activeRule.isEnabled) "更新分流定位点" else "开启分流定位",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    if (searchQuery.isBlank()) position()
                    Surface(
                    shape = AppShapes.card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (activeRule.isEnabled) {
                                    activeRuleColor
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = activeRule.appName.take(1),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = activeRule.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (activeRule.isEnabled) {
                                            activeRuleColor.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = if (activeRule.isEnabled) "分流运行中" else "分流已暂停",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (activeRule.isEnabled) activeRuleColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (activeRule.isEnabled) "独立虚拟定位生效中" else "暂停后使用全局或物理定位",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = activeRule.isEnabled,
                            onCheckedChange = { isChecked ->
                                onToggleTargetRule?.invoke(activeRule, isChecked)
                            }
                        )
                    }
                }

                // C. Main Action Row: [ 设为该应用分流定位点 ] & [ 切回全局 ]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onSetTargetLocation?.invoke(activeRule) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = AppShapes.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (activeRule.isEnabled) "更新【${activeRule.appName}】定位点" else "开启并设为【${activeRule.appName}】定位点",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onClearActiveTarget?.invoke() },
                        modifier = Modifier
                            .height(52.dp),
                        shape = AppShapes.button,
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "切回全局",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                }
            } else {
                // Global Mode: Search Bar + Master Action Capsule Pill
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AtlasSearchField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = "搜索地点或地址",
                        onClear = onClearSearch,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (drawerStage != MapDrawerStage.COLLAPSED && searchQuery.isBlank()) position()
                    if (isMockActive) {
                        // Dual Capsule when active: [ 移动到此 ] & [ 停止定位 ]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onStartMock,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .widthIn(min = 88.dp),
                                shape = AppShapes.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "移动到此",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = onStopMock,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = AppShapes.button,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "停止定位",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = onStartMock,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = AppShapes.button,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    // 术语统一：与功能页「开启虚拟定位」同一动词与状态名
                                    text = "开启虚拟定位",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 3. Search Results Overlay —— 有结果 / 搜索中 / 无匹配 三态
            if (drawerStage != MapDrawerStage.COLLAPSED && !isSearching &&
                searchError == null && searchResults.isNotEmpty()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    shape = AppShapes.card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(searchResults) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minTouchTarget(minHeight = 48.dp)
                                    .clickable { onSearchResultSelect(item) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Place,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (drawerStage != MapDrawerStage.COLLAPSED) {
                MapSearchState(
                    isSearching = isSearching,
                    query = searchQuery,
                    resultCount = searchResults.size,
                    loadingText = "正在检索地点…",
                    emptyText = "未找到匹配的地点，换个关键词或直接在地图上点选",
                    searchError = searchError
                )
            }

            if (drawerStage != MapDrawerStage.COLLAPSED && searchQuery.isNotBlank()) position()

            // 5. Saved Drawer (visible only in EXPANDED)
            //    收藏地点（单点）与收藏路线（≥2 航点）分两组展示：
            //    数据源是 MapViewModel 自己的两条派生流，不做静默合并。
            AnimatedVisibility(
                visible = drawerStage == MapDrawerStage.EXPANDED,
                enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(140))
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    shape = AppShapes.card,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (savedLocations.isEmpty() && savedTracks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "暂无收藏：在地图上选点后点「收藏地点」，或规划航线后点「收藏路线」",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = "收藏地点 (${savedLocations.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (savedLocations.isEmpty()) {
                                Text(
                                    text = "暂无地点收藏",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 108.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(savedLocations) { route ->
                                        SavedEntryRow(
                                            name = route.name,
                                            trailing = "%.2f, %.2f".format(
                                                route.waypoints.firstOrNull()?.latitude ?: 0.0,
                                                route.waypoints.firstOrNull()?.longitude ?: 0.0
                                            ),
                                            icon = Icons.Default.Place,
                                            onClick = { onSelectSavedRoute(route) }
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "收藏路线 (${savedTracks.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (savedTracks.isEmpty()) {
                                Text(
                                    text = "暂无路线收藏",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 108.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(savedTracks) { route ->
                                        SavedEntryRow(
                                            name = route.name,
                                            trailing = "%.2f km".format(route.totalDistanceKm),
                                            icon = Icons.Default.Route,
                                            onClick = { onSelectSavedRoute(route) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 收藏条目行 —— 48dp 触区，名称省略、右侧数值等宽。 */
@Composable
private fun SavedEntryRow(
    name: String,
    trailing: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minTouchTarget(minHeight = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = trailing,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
internal fun LocationSummary(
    address: String, latitude: Double, longitude: Double,
    onRestore: () -> Unit, onSave: () -> Unit, onCopy: () -> Unit
) {
    var expanded by remember(address) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val coordinates = remember(latitude, longitude) {
        java.lang.String.format(java.util.Locale.US, "WGS-84 · %.6f, %.6f", latitude, longitude)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "收起地址" else "展开地址") {
                expanded = !expanded
            }.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(address, style = MaterialTheme.typography.titleLarge, color = colors.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(coordinates, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = colors.onSurfaceVariant)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null,
                Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onCopy, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("复制坐标") }
            VerticalDivider(Modifier.height(16.dp), color = colors.outlineVariant)
            TextButton(onRestore, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("回到真机") }
            VerticalDivider(Modifier.height(16.dp), color = colors.outlineVariant)
            TextButton(onSave, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("收藏地点") }
        }
    }
}
