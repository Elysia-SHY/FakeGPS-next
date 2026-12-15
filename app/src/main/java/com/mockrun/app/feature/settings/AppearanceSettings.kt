package com.mockrun.app.feature.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mockrun.app.core.designsystem.*
import kotlinx.coroutines.launch

@Composable
internal fun AppearanceSettings() {
    val context = LocalContext.current
    val requested by AppAppearancePreferences.liquidGlassEnabled
    val follow by AppAppearancePreferences.followPowerSaver
    val active = LocalLiquidGlassEnabled.current
    val supported = GlassCapabilities.supportsBackdropBlur

    AtlasSectionLabel("界面材质")
    AboutCard {
        AppearanceSwitch(
            icon = Icons.Default.BlurOn,
            title = "液态玻璃",
            summary = when {
                !supported -> "需要 Android 12 或更高版本，当前使用实色"
                !requested -> "当前使用实色，已关闭背景采样"
                !active -> "系统正在省电，已暂时切换为实色"
                GlassCapabilities.supportsRefraction -> "实时模糊、边缘折射与高光"
                else -> "实时模糊与高光"
            },
            checked = requested,
            enabled = supported
        ) { AppAppearancePreferences.setLiquidGlassEnabled(context, it) }
        if (supported && requested) {
            SettingsDivider()
            GlassQualityPicker()
            SettingsDivider()
            AppearanceSwitch(
                icon = Icons.Default.BatterySaver,
                title = "跟随系统省电模式",
                summary = "省电时暂用实色，退出后恢复",
                checked = follow
            ) { AppAppearancePreferences.setFollowPowerSaver(context, it) }
        }
    }
    AtlasSectionLabel("强调色")
    AccentColorCard()
    AtlasSectionLabel("背景壁纸")
    WallpaperCard()
}

@Composable
private fun AppearanceSwitch(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    ListItem(
        modifier = Modifier.toggleable(checked, enabled, Role.Switch, onChange),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { SettingsIcon(icon) },
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(summary, style = MaterialTheme.typography.bodySmall) },
        trailingContent = {
            Switch(
                checked = checked, enabled = enabled, onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
                    uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                )
            )
        }
    )
}

@Composable
private fun WallpaperCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasCustomWallpaper by BackgroundThemeManager.hasCustomWallpaper
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            // setCustomWallpaper 现在是 suspend 且内部切到 IO 调度器：
            // 该回调本身跑在主线程上，直接复制 3-25 MB 的照片会卡住 UI。
            scope.launch {
                val success = BackgroundThemeManager.setCustomWallpaper(context, uri)
                Toast.makeText(
                    context,
                    if (success) "自定义壁纸已设置并在全应用生效" else "壁纸读取失败，请重试",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    AboutCard {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { SettingsIcon(Icons.Default.Photo) },
            headlineContent = { Text(if (hasCustomWallpaper) "自定义壁纸" else "默认背景") },
            trailingContent = {
                FilledTonalButton(onClick = { photoPickerLauncher.launch("image/*") }) {
                    Text(if (hasCustomWallpaper) "更换图片" else "选择图片")
                }
            }
        )
        if (hasCustomWallpaper) {
            SettingsDivider()
            TextButton(
                modifier = Modifier.align(Alignment.End).padding(end = 8.dp),
                onClick = { BackgroundThemeManager.clearCustomWallpaper(context) }
            ) { Text("恢复默认背景") }
        }
    }
}

private data class AccentOption(
    val argb: Int?,
    val label: String,
    val color: Color
)

@Composable
private fun AccentColorCard() {
    val context = LocalContext.current
    val accentArgb by AppAppearancePreferences.accentColorArgb
    val options = remember {
        listOf(
            AccentOption(null, "原生", Color(0xFF007AFF)),
            AccentOption(0xFF2F7BFF.toInt(), "海蓝", Color(0xFF2F7BFF)),
            AccentOption(0xFF2E9E6B.toInt(), "松绿", Color(0xFF2E9E6B)),
            AccentOption(0xFFD96854.toInt(), "珊瑚", Color(0xFFD96854)),
            AccentOption(0xFF8067B7.toInt(), "鸢尾", Color(0xFF8067B7)),
            AccentOption(0xFF6B7280.toInt(), "石墨", Color(0xFF6B7280))
        )
    }
    var hexInput by rememberSaveable(accentArgb) {
        mutableStateOf(accentArgb?.let { "#%06X".format(it and 0xFFFFFF) }.orEmpty())
    }
    val parsedColor = remember(hexInput) { AppAppearancePreferences.parseAccentColor(hexInput) }

    fun applyCustomColor() {
        parsedColor?.let {
            AppAppearancePreferences.setAccentColor(context, it)
        }
    }

    AboutCard {
        Column(
            modifier = Modifier.padding(AppSpacing.s4),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                val columns = if (maxWidth < 308.dp || LocalDensity.current.fontScale >= 1.3f) 3 else 6
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { option ->
                                val selected = option.argb == accentArgb
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(AppShapes.chip)
                                        .selectable(selected = selected, role = Role.RadioButton) {
                                            AppAppearancePreferences.setAccentColor(context, option.argb)
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(option.color)
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = hexInput,
                onValueChange = { hexInput = it.take(9) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("自定义 HEX") },
                placeholder = { Text("#2F7BFF") },
                supportingText = {
                    Text(
                        if (hexInput.isNotBlank() && parsedColor == null) {
                            "请输入 6 位十六进制颜色"
                        } else {
                            "例如 #2F7BFF，应用后立即生效"
                        }
                    )
                },
                isError = hexInput.isNotBlank() && parsedColor == null,
                singleLine = true,
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(parsedColor ?: accentArgb ?: 0xFF007AFF.toInt()))
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = ::applyCustomColor,
                        enabled = parsedColor != null
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "应用自定义强调色"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyCustomColor() })
            )

            if (accentArgb != null) {
                TextButton(
                    onClick = { AppAppearancePreferences.setAccentColor(context, null) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("恢复原生强调色")
                }
            }
        }
    }
}

@Composable
private fun GlassQualityPicker() {
    val context = LocalContext.current
    val detailed by AppAppearancePreferences.detailedGlass
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().selectableGroup()
                .background(scheme.onSurface.copy(alpha = 0.08f), AppShapes.chip).padding(3.dp)
        ) {
            listOf("流畅", "精细").forEachIndexed { index, label ->
                val selected = detailed == (index == 1)
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(if (selected) scheme.surface else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton) {
                            AppAppearancePreferences.setDetailedGlass(context, index == 1)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                !detailed -> "底栏不采样背景，地图面板保留玻璃效果。"
                GlassCapabilities.supportsRefraction -> "按住或横拖底栏可看到实时折射，功耗较高。"
                else -> "支持背景模糊；底栏折射需要 Android 13 或更新版本。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }
}
