package com.mockrun.app.feature.disclaimer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mockrun.app.core.designsystem.AppShapes
import kotlinx.coroutines.launch

/**
 * 首次启动的免责声明门禁。
 *
 * 设计要求（来自项目所有者）：
 *  1. 正文必须**滚动到底部**才能解锁输入框 —— 不允许直接勾选/直接确认；
 *  2. 解锁后由用户**手动输入**确认短语，而不是点一下复选框；
 *  3. 输入完全匹配才放行，拒绝则退出应用。
 *
 * 这不是可以跳过的形式条款：本应用会修改系统定位行为，误用后果由使用者承担，
 * 因此必须留下「用户确实读过并主动键入确认」的记录。
 */
object DisclaimerPrefs {
    private const val PREFS_NAME = "disclaimer_prefs"
    private const val KEY_ACCEPTED_VERSION = "accepted_version"

    /** 确认短语。改这里即可换文案；[requiredPhrase] 是唯一真源，UI 与校验共用。 */
    const val requiredPhrase = "我已完整阅读并同意"

    /** 当前声明版本。文案有实质修改时递增，会让所有用户重新确认一次。 */
    const val currentVersion = 1

    fun hasAccepted(context: android.content.Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .getInt(KEY_ACCEPTED_VERSION, 0) >= currentVersion

    fun markAccepted(context: android.content.Context) {
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_ACCEPTED_VERSION, currentVersion)
            .apply()
    }
}

/** 免责声明的正文段落。分开存放便于将来单独增删条目。 */
private val disclaimerSections = listOf(
    "工具用途" to
        "Fake GPS 供具备相关技术能力的人员调试定位功能、验证自动化测试脚本。请仅在合法合规的场景中使用。软件本身不提供位置数据，也不会代替第三方应用执行操作。",
    "允许和禁止的使用场景" to
        "您可以在自己的设备上测试功能、调试应用兼容性、验证自动化脚本，或开展依法取得授权的安全评估。\n\n" +
        "请勿代打卡、伪造行程、实施位置欺诈、规避监管或侵犯他人隐私。使用时还须遵守当地法律法规和第三方服务条款。",
    "账号与第三方服务" to
        "平台可能将模拟定位判定为异常行为，限制或封禁账号、清除数据。由此造成的信用受损、劳动纠纷等后果由您承担。作者不承担相关责任，不代为申诉，也不保证申诉结果。",
    "设备与数据" to
        "请先备份重要数据。部分功能需要 Root 或 LSPosed 等系统级支持，可能影响设备稳定性、系统更新、保修及其他应用。因使用本软件导致的设备异常、数据丢失、系统损坏或第三方索赔由您承担。",
    "权限与本机数据" to
        "应用会按功能申请定位、通知、悬浮窗等权限。当您主动采集本机指纹时，应用会读取 Wi-Fi、基站和蓝牙等环境信息。这些指纹数据只保存在本机应用私有目录中，不会上传到服务器。",
    "服务与担保" to
        "软件按现状提供。作者不保证软件始终可用、没有错误或适合您的具体需求，也不作任何明示或默示担保，包括适销性、特定用途适用性及不侵权担保。",
    "责任限制" to
        "在适用法律允许的最大范围内，作者不承担因使用或无法使用本软件而产生的直接、间接、附带、特殊或后果性损害，即使作者事先已知可能发生这些损害。",
    "条款变更与接受" to
        "继续使用表示您已阅读、理解并同意全部条款。如不同意任何一条，请停止使用并卸载。声明可能随版本更新而调整，实质性变更后需要重新确认。",
    "法律适用" to
        "请自行确认所在国家或地区是否允许使用本软件。如当地禁止或限制使用，请勿使用。违反当地法律法规产生的后果由您承担。"
)

@Composable
fun DisclaimerGateScreen(
    onAccepted: () -> Unit,
    onDecline: () -> Unit,
    reviewOnly: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var read by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    val phrase = DisclaimerPrefs.requiredPhrase
    val matches = input == phrase
    val focus = LocalFocusManager.current
    val back = {
        focus.clearFocus()
        if (confirming) confirming = false else onDecline()
    }
    BackHandler(onBack = back)
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.maxValue != Int.MAX_VALUE && !scroll.canScrollForward }
            .collect { if (it) read = true }
    }
    Surface(Modifier.fillMaxSize(), color = colors.surface) {
        Box(Modifier.safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 22.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (confirming || reviewOnly) {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                    }
                    Text("Fake GPS", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = colors.primary)
                    Spacer(Modifier.weight(1f))
                    Text(when {
                        reviewOnly -> "使用须知"
                        confirming -> "2 / 2   确认"
                        else -> "1 / 2   阅读"
                    }, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                }
                // Only redraw the route line as the reader scrolls.
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    val fraction = if (read || confirming) 1f else
                        scroll.value.toFloat() / scroll.maxValue.coerceAtLeast(1)
                    val radius = 4.dp.toPx()
                    val start = Offset(radius, center.y)
                    val end = Offset(size.width - radius, center.y)
                    val cursor = start + (end - start) * fraction
                    drawLine(colors.surfaceContainerHighest, start, end, 3.dp.toPx(), StrokeCap.Round)
                    drawLine(colors.primary, start, cursor, 3.dp.toPx(), StrokeCap.Round)
                    drawCircle(colors.primary, radius, cursor)
                }
                AnimatedContent(
                    targetState = confirming,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val direction = if (targetState) 1 else -1
                        (slideInHorizontally(tween(210)) { direction * it / 9 } + fadeIn(tween(170)))
                            .togetherWith(fadeOut(tween(105)))
                    }, label = "noticeStep"
                ) { confirm ->
                    Column(Modifier.fillMaxSize().verticalScroll(if (confirm) rememberScrollState() else scroll)
                        .padding(vertical = 20.dp)) {
                        Text(if (confirm) "确认使用须知" else "免责声明",
                            Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        if (confirm) {
                            Text("如果您已理解使用限制与风险，请在下方输入这句话。", color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(24.dp))
                            Text(phrase, style = MaterialTheme.typography.titleLarge, color = colors.primary)
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = input, onValueChange = { input = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("确认短语") },
                                isError = input.isNotEmpty() && !phrase.startsWith(input),
                                supportingText = {
                                    Text(when {
                                        matches -> "内容一致，可以继续"
                                        !phrase.startsWith(input) -> "请核对文字，注意不要多输入空格"
                                        else -> "还需输入 ${phrase.length - input.length} 个字"
                                    })
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                shape = AppShapes.button
                            )
                        } else {
                            Text("模拟定位会改变其他应用收到的位置。请在自己的设备上测试，留意账号与数据风险。",
                                style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp, color = colors.onSurfaceVariant)
                            disclaimerSections.forEach { (title, body) ->
                                Spacer(Modifier.height(24.dp))
                                Text(title, Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(7.dp))
                                Text(body, style = MaterialTheme.typography.bodyMedium, lineHeight = 24.sp,
                                    color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!reviewOnly) TextButton(onClick = onDecline) { Text("不同意并退出") }
                    Button(
                        onClick = {
                            when {
                                reviewOnly -> onDecline()
                                confirming && read && matches -> onAccepted()
                                read -> confirming = true
                                else -> scope.launch { scroll.animateScrollTo(
                                    (scroll.value + scroll.viewportSize * 4 / 5).coerceAtMost(scroll.maxValue),
                                    tween(260)
                                ) }
                            }
                        },
                        enabled = !confirming || (read && matches),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = AppShapes.button
                    ) {
                        Text(when {
                            reviewOnly -> "返回设置"
                            confirming -> "同意并进入"
                            read -> "下一步"
                            else -> "继续阅读"
                        })
                    }
                }
            }
        }
    }
}
