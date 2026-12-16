package com.mockrun.app

import android.os.Bundle
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.mockrun.app.core.designsystem.AppAppearancePreferences
import com.mockrun.app.core.designsystem.AppBackground
import com.mockrun.app.core.designsystem.BackgroundThemeManager
import com.mockrun.app.core.designsystem.LocalLiquidGlassEnabled
import com.mockrun.app.core.designsystem.MockRunTheme
import com.mockrun.app.ui.components.AndroidFloatingBottomBar
import com.mockrun.app.ui.components.FloatingTabItem

/** Scratch fixture only. No original app activity, user content or device permissions. */
class DockQaActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppAppearancePreferences.initialize(this)
        BackgroundThemeManager.initialize(this)
        val detailed = intent.getBooleanExtra("qa_detailed", false)
        val scenario = intent.getStringExtra("qa_scenario")?.takeIf { it in setOf(
            "slow", "reverse", "tap", "multi", "exit", "up", "down", "diagonal", "return", "repeat", "cancel", "demo"
        ) }
        val run = intent.getStringExtra("qa_run")?.takeIf { it.matches(Regex("[a-z0-9-]{1,40}")) }
        val demo = scenario == "demo"
        var driver: DockQaTrace? = null
        AppAppearancePreferences.setDetailedGlass(this, detailed)
        setContent {
            MockRunTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLiquidGlassEnabled provides true) {
                    var selected by remember { mutableIntStateOf(3) }
                    var ready by remember { mutableStateOf(false) }
                    val marker = remember { mutableStateOf<Offset?>(null) }
                    val section = remember { mutableStateOf("轻触切换") }
                    val tabs = remember {
                        listOf(
                            FloatingTabItem("location", "定位", Icons.Default.Place),
                            FloatingTabItem("route", "路线", Icons.Default.Route),
                            FloatingTabItem("features", "功能", Icons.Default.Tune),
                            FloatingTabItem("about", "设置", Icons.Default.Settings)
                        )
                    }
                    LaunchedEffect(Unit) {
                        ready = demo || BackgroundThemeManager.importWallpaper(this@DockQaActivity) {
                            assets.open("fgqa-dock-stripe.png")
                        }
                    }
                    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                        LaunchedEffect(ready) {
                            if (ready && scenario != null && run != null) {
                                val parent = getExternalFilesDir("dockqa-frames") ?: error("No QA output directory")
                                val test = DockQaTrace(window, File(parent, run), scenario,
                                    onPointer = { x, y, active -> marker.value = if (active) Offset(x, y) else null },
                                    onSection = { section.value = it }
                                ) { selected }
                                driver = test
                                kotlinx.coroutines.delay(750)
                                test.launch()
                            }
                        }
                        if (ready) {
                            val atlasBackdrop = rememberLayerBackdrop()
                            // Same backdrop capture and production dock, synthetic QA content only.
                            Box(Modifier.fillMaxSize().layerBackdrop(atlasBackdrop)) {
                                if (demo) {
                                    DemoMap()
                                    Column(Modifier.align(Alignment.BottomStart).height(310.dp).padding(start = 22.dp)) {
                                        Text("FAKE GPS NEXT     /     2.7.2", fontSize = 12.sp, color = Color(0xFF286380),
                                            letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
                                        Text(section.value, fontSize = 27.sp, color = Color(0xFF153454),
                                            fontWeight = FontWeight.Bold)
                                        Text(if (detailed) "精细模式  ·  真机测试" else "流畅模式  ·  真机测试",
                                            fontSize = 13.sp, color = Color(0xFF48627A))
                                    }
                                } else AppBackground()
                            }
                            AndroidFloatingBottomBar(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                tabs = tabs,
                                currentPosition = selected.toFloat(),
                                backdrop = atlasBackdrop,
                                onTabSelected = { selected = it; driver?.commit(it) }
                            )
                            if (demo) Canvas(Modifier.fillMaxSize()) {
                                val center = marker.value ?: return@Canvas
                                drawCircle(Color(0x5A174269), 11.dp.toPx(), center)
                                drawCircle(Color.White, 10.dp.toPx(), center, style = Stroke(width = 1.5.dp.toPx()))
                                drawCircle(Color.White, 2.5.dp.toPx(), center)
                            }
                        } else {
                            Text("QA loading synthetic stripes", Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}

/** Deliberately synthetic map without network imagery or any actual coordinates. */
@androidx.compose.runtime.Composable
private fun DemoMap() {
    Canvas(Modifier.fillMaxSize()) {
        val h = size.height
        val w = size.width
        drawRect(Brush.verticalGradient(
            listOf(Color(0xFFEAF6FF), Color(0xFFE1F3F5), Color(0xFFC2DCE8)),
            startY = h - 870f, endY = h
        ))
        val water = Path().apply {
            moveTo(w + 20f, h - 830f)
            cubicTo(w - 335f, h - 575f, w - 285f, h - 383f, w - 460f, h - 231f)
            lineTo(w - 840f, h + 150f)
            lineTo(w + 20f, h + 150f)
            close()
        }
        drawPath(water, Color(0xFF83D4E8))
        val street = Color(0xB6FFFFFF)
        for (i in 0..10) {
            val x = -300f + i * 128f
            drawLine(street, Offset(x, h - 434f), Offset(x + 261f, h + 40f), 10f)
        }
        for (i in 0..6) {
            val y = h + 230f - i * 115f
            drawLine(street, Offset(0f, y), Offset(w, y - 540f), 13f)
        }
        val route = Path().apply {
            moveTo(-60f, h - 155f)
            lineTo(366f, h - 368f)
            quadraticTo(388f, h - 379f, 399f, h - 357f)
            lineTo(515f, h - 135f)
            quadraticTo(526f, h - 113f, 548f, h - 124f)
            lineTo(w - 175f, h - 309f)
        }
        drawPath(route, Color.White, style = Stroke(width = 27f, cap = StrokeCap.Round))
        drawPath(route, Color(0xFF267CEB), style = Stroke(width = 16f, cap = StrokeCap.Round))
        val pin = Offset(w - 175f, h - 309f)
        drawCircle(Color(0x402377D8), 51f, pin)
        drawCircle(Color.White, 31f, pin)
        drawCircle(Color(0xFF267CEB), 22f, pin)
    }
}
