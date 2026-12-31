package com.mockrun.app.feature.map

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.*
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import kotlin.math.*

/** Only render base tiles. Capture the projection on the UI thread before the map can move. */
internal fun satelliteCrop(map: MapView, tap: GeoPoint): IntArray? {
    val projection = map.projection
    val point = projection.toPixels(tap, null)
    // Lock the metre grid to the viewport, not the fractional tap position.
    // Nearby taps on the same track must sample the same satellite pixels.
    val mid = projection.fromPixels(map.width / 2, map.height / 2)
    val edge = projection.fromPixels(map.width / 2 + 100, map.height / 2)
    val mpp = Route.haversineDistance(WayPoint(mid.latitude, mid.longitude),
        WayPoint(edge.latitude, edge.longitude)) / 100
    if (mpp !in 0.03..1.6) return null
    val n = TrackDetector.SIZE
    val bitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    return try {
        val canvas = Canvas(bitmap)
        canvas.translate(n/2f - (point.x * mpp).roundToInt(), n/2f - (point.y * mpp).roundToInt())
        canvas.scale(mpp.toFloat(), mpp.toFloat())
        map.overlayManager.tilesOverlay.draw(canvas, projection)
        IntArray(n*n).also { bitmap.getPixels(it, 0, n, 0, 0, n, n) }
    } finally {
        bitmap.recycle()
    }
}

internal class TrackPicker(private val scope: CoroutineScope) {
    var active by mutableStateOf(false)
        private set
    var anchors by mutableStateOf(emptyList<WayPoint>())
        private set
    var assisted by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var oval by mutableStateOf<Oval?>(null)
    private var origin: WayPoint? = null
    private var work: Job? = null
    var clockwise by mutableStateOf(false)
    var offset by mutableFloatStateOf(0f)
    val preview by derivedStateOf {
        oval?.let { it.copy(radius = it.radius + offset).route(requireNotNull(origin), clockwise) }
    }

    fun reset(manual: Boolean = false) {
        work?.cancel()
        active = true
        assisted = manual
        busy = false
        error = null
        oval = null
        anchors = emptyList()
        offset = 0f
        clockwise = false
    }

    fun close() {
        reset()
        active = false
    }

    fun tap(location: WayPoint, capture: () -> IntArray?) {
        if (!active || busy || oval != null) return
        error = null
        if (assisted) {
            if (anchors.size < 2) {
                anchors = anchors + location
                return
            }
            origin = anchors.first()
            oval = Oval.assist(anchors[0], anchors[1], location)
            if (oval == null) {
                anchors = emptyList()
                error = "尺寸不合理，请重新点选直道两端和对侧直道。"
            }
            return
        }
        val pixels = try {
            capture()
        } catch (_: RuntimeException) {
            error = "底图暂不可用，请等影像加载后再点。"
            return
        }
        if (pixels == null) {
            error = "请放大地图，让整条跑道清晰可见，再点操场内部。"
            return
        }
        busy = true
        work = scope.launch {
            try {
                val detected = withContext(Dispatchers.Default) { TrackDetector.detect(pixels) }
                origin = location
                oval = detected
                if (detected == null) error = "未识别到完整跑道。请等影像加载后点场地中央，或用三点辅助。"
            } finally {
                if (isActive) busy = false
            }
        }
    }
}

@Composable
internal fun TrackControls(picker: TrackPicker, accept: (Route) -> Unit) {
    val route = picker.preview
    val title = when {
        route != null -> "单圈约 ${route.totalDistanceMeters.roundToInt()} 米"
        picker.busy -> "正在识别跑道…"
        picker.assisted -> "三点辅助 · ${picker.anchors.size + 1}/3"
        else -> "识别操场"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = picker::close) { Text("取消") }
    }
    if (route == null) {
        val hint = when {
            picker.busy -> "正在本机分析卫星影像"
            !picker.assisted -> "让红色或蓝色跑道完整显示，点击操场内部。"
            picker.anchors.isEmpty() -> "点一侧直道的起点（与弯道相接处）。"
            picker.anchors.size == 1 -> "点同一条直道的另一端。"
            else -> "点对面平行直道上的同一道次。"
        }
        Text(picker.error ?: hint, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (picker.assisted) TextButton(onClick = { picker.reset(true) }) { Text("重新标点") }
            TextButton(onClick = { picker.reset(!picker.assisted) }) {
                Text(if (picker.assisted) "自动识别" else "三点辅助")
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("内外微调 ${picker.offset} m", style = MaterialTheme.typography.labelMedium)
            Slider(value = picker.offset, onValueChange = { picker.offset = (it * 2).roundToInt() / 2f },
                valueRange = -5f..5f, steps = 19, modifier = Modifier.weight(1f).padding(start = 12.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { picker.reset(picker.assisted) }) { Text("重选") }
            OutlinedButton(onClick = { picker.clockwise = !picker.clockwise }) {
                Text(if (picker.clockwise) "顺时针" else "逆时针")
            }
            Button(onClick = { accept(route) }) { Text("使用路线") }
        }
    }
}
