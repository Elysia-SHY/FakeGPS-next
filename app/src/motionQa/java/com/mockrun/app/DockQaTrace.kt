package com.mockrun.app
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Window
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Scratch-only driver for real rendered pixels of the synthetic dock. */
internal class DockQaTrace(private val window: Window, private val out: File,
    private val scenario: String,
    private val onPointer: (Float, Float, Boolean) -> Unit,
    private val onSection: (String) -> Unit,
    private val selection: () -> Int) {
    private val h = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor()
    private val events = JSONArray()
    private val frames = JSONArray()
    private val commits = JSONArray()
    private var start = 0L
    private var down = 0L
    private var xLatest = 904f
    private var yLatest = 2220f
    private var pointerCount = 0
    private val demo = scenario == "demo"
    // PixelCopy reads only this app's surface, never notifications or another app.
    private val area = if (demo) Rect(0, 1536, 1080, 2376) else Rect(0, 2070, 1080, 2350)
    private var lostFocus = false

    fun commit(index: Int) {
        if (start > 0) commits.put(JSONObject().put("ms", SystemClock.uptimeMillis() - start).put("index", index))
    }
    fun launch() {
        check(!out.exists() && out.mkdirs())
        if (window.decorView.width != 1080 || window.decorView.height != 2400) {
            out.resolve("error.txt").writeText("Unexpected synthetic fixture geometry")
            return
        }
        start = SystemClock.uptimeMillis() + 320L
        val end = when (scenario) {
            "slow" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(225, 1100, 904f, 661f)
                send(1140, MotionEvent.ACTION_UP, 661f)
                1140
            }
            "reverse" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(166, 322, 904f, 610f)
                ramp(334, 502, 610f, 975f)
                send(530, MotionEvent.ACTION_UP, 975f)
                530
            }
            "tap" -> {
                send(110, MotionEvent.ACTION_DOWN, 418f)
                send(200, MotionEvent.ACTION_UP, 418f)
                200
            }
            "multi" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(165, 275, 904f, 729f)
                send(295, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 729f, secondX = 480f)
                send(350, MotionEvent.ACTION_MOVE, 663f, secondX = 414f)
                send(420, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 663f, secondX = 414f)
                send(460, MotionEvent.ACTION_UP, 663f)
                460
            }
            "up" -> {
                send(110, MotionEvent.ACTION_DOWN, 660f)
                ramp(220, 785, 660f, 660f, 2220f, 1820f)
                send(1070, MotionEvent.ACTION_UP, 660f, 1820f)
                1070
            }
            "down" -> {
                send(110, MotionEvent.ACTION_DOWN, 660f)
                ramp(205, 570, 660f, 660f, 2220f, 2324f)
                send(760, MotionEvent.ACTION_UP, 660f, 2324f)
                760
            }
            "diagonal" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(180, 805, 904f, 570f, 2220f, 1850f)
                send(965, MotionEvent.ACTION_UP, 570f, 1850f)
                965
            }
            "return" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(180, 525, 904f, 890f, 2220f, 1800f)
                ramp(695, 1100, 890f, 661f, 1800f, 2220f)
                send(1220, MotionEvent.ACTION_UP, 661f)
                1220
            }
            "repeat" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(175, 438, 904f, 661f)
                send(450, MotionEvent.ACTION_UP, 661f)
                send(458, MotionEvent.ACTION_DOWN, 661f)
                ramp(487, 745, 661f, 904f)
                send(770, MotionEvent.ACTION_UP, 904f)
                770
            }
            "cancel" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                ramp(180, 495, 904f, 630f)
                send(520, MotionEvent.ACTION_CANCEL, 630f)
                520
            }
            "demo" -> {
                fun section(ms: Int, text: String) = h.postAtTime({ onSection(text) }, start + ms)
                section(0, "轻触切换")
                send(440, MotionEvent.ACTION_DOWN, 418f)
                send(565, MotionEvent.ACTION_UP, 418f)
                section(1100, "横向轻移")
                send(1300, MotionEvent.ACTION_DOWN, 418f)
                ramp(1430, 2290, 418f, 904f)
                send(2410, MotionEvent.ACTION_UP, 904f)
                section(3070, "上拉悬停")
                send(3260, MotionEvent.ACTION_DOWN, 904f)
                ramp(3390, 4080, 904f, 904f, 2220f, 1850f)
                send(4560, MotionEvent.ACTION_UP, 904f, 1850f)
                section(5210, "斜向跟手")
                send(5390, MotionEvent.ACTION_DOWN, 904f)
                ramp(5520, 6350, 904f, 499f, 2220f, 1870f)
                send(6550, MotionEvent.ACTION_UP, 499f, 1870f)
                section(7250, "反向回弹")
                send(7430, MotionEvent.ACTION_DOWN, 904f)
                ramp(7540, 7980, 904f, 530f)
                ramp(8040, 8540, 530f, 936f)
                send(8630, MotionEvent.ACTION_UP, 936f)
                8630
            }
            "exit" -> {
                send(110, MotionEvent.ACTION_DOWN, 904f)
                send(230, MotionEvent.ACTION_MOVE, 880f)
                send(300, MotionEvent.ACTION_MOVE, 750f, 1770f)
                send(385, MotionEvent.ACTION_UP, 750f, 1710f)
                385
            }
            else -> error("No such synthetic scenario")
        }
        val times = if (demo) (0..284).map { (it * 1_000 + 15) / 30 } else
            (listOf(12, 95, 155, 215) + (240..end step 36).toList() +
            (if (scenario == "reverse") listOf(258, 282, 313, 330, 348, 368, 390, 414, 460, 498, 517) else emptyList()) +
            (if (scenario == "repeat") listOf(425, 438, 448, 456, 468, 482, 494, 510) else emptyList()) +
            listOf(8, 24, 40, 56, 72, 88, 105, 120, 143, 165, 186, 214, 267, 335, 445, 600, 835).map { end + it })
            .distinct().sorted()
        times.forEachIndexed { i, t -> h.postAtTime({ sample(i, t) }, start + t) }
        h.postAtTime({ finish(end) }, start + end + 1500)
    }
    private fun ramp(from: Int, to: Int, a: Float, b: Float, y0: Float = 2220f, y1: Float = 2220f) {
        for (t in from until to step 15) {
            val f = (t - from).toFloat() / (to - from)
            send(t, MotionEvent.ACTION_MOVE, a + (b - a) * f, y0 + (y1 - y0) * f)
        }
        send(to, MotionEvent.ACTION_MOVE, b, y1)
    }
    private fun send(t: Int, action: Int, x: Float, y: Float = 2220f, secondX: Float? = null) {
        h.postAtTime({
            if (!window.decorView.hasWindowFocus() || lostFocus) {
                lostFocus = true
                return@postAtTime
            }
            val now = SystemClock.uptimeMillis()
            val masked = action and MotionEvent.ACTION_MASK
            if (masked == MotionEvent.ACTION_DOWN) down = now
            val xs = if (secondX == null) floatArrayOf(x) else floatArrayOf(x, secondX)
            val props = Array(xs.size) { i -> MotionEvent.PointerProperties().apply {
                id = i
                toolType = MotionEvent.TOOL_TYPE_FINGER
            } }
            val coords = Array(xs.size) { i -> MotionEvent.PointerCoords().apply {
                this.x = xs[i]
                this.y = y
                pressure = 1f
                size = 0.04f
            } }
            val m = MotionEvent.obtain(down, now, action, xs.size, props, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0)
            xLatest = x
            yLatest = y
            pointerCount = when (masked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 0
                MotionEvent.ACTION_POINTER_UP -> xs.size - 1
                else -> xs.size
            }
            if (demo) onPointer(x, y, pointerCount > 0)
            val handled = window.decorView.dispatchTouchEvent(m)
            m.recycle()
            events.put(JSONObject().put("ms", now - start).put("plannedMs", t)
                .put("action", masked).put("pointerCount", xs.size).put("x", x).put("y", y).put("handled", handled))
        }, start + t)
    }
    private fun sample(i: Int, t: Int) {
        if (!window.decorView.hasWindowFocus() || lostFocus) {
            lostFocus = true
            return
        }
        val b = Bitmap.createBitmap(area.width(), area.height(), Bitmap.Config.ARGB_8888)
        val name = "frame-%03d".format(java.util.Locale.ROOT, i) + if (demo) ".jpg" else ".png"
        val rec = JSONObject().put("file", name).put("plannedMs", t)
            .put("requestMs", SystemClock.uptimeMillis() - start).put("fingerX", xLatest).put("fingerY", yLatest)
            .put("pointers", pointerCount).put("selected", selection())
        frames.put(rec)
        PixelCopy.request(window, area, b, { result ->
            rec.put("pixelCopy", result).put("copyMs", SystemClock.uptimeMillis() - start)
            if (result == PixelCopy.SUCCESS) writer.execute {
                try {
                    val fmt = if (demo) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                    out.resolve(name).outputStream().use { b.compress(fmt, if (demo) 96 else 100, it) }
                } finally { b.recycle() }
            } else b.recycle()
        }, h)
    }
    private fun finish(end: Int) {
        val selected = selection()
        val data = JSONObject().put("scenario", scenario).put("endGestureMs", end)
            .put("crop", JSONObject().put("left", area.left).put("top", area.top)
                .put("right", area.right).put("bottom", area.bottom))
            .put("events", events).put("frames", frames).put("commits", commits)
            .put("lostFocus", lostFocus).put("finalSelection", selected).toString(2)
        writer.execute {
            out.resolve("trace.json").writeText(data)
            Log.i("DockQa", "Trace saved for " + scenario + " selection=" + selected)
        }
        writer.shutdown()
    }
}
