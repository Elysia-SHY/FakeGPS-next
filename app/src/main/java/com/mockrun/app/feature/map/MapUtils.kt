package com.mockrun.app.feature.map

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

/** High-speed AutoNavi (高德地图) Vector Tile Source (Domestic CDN, No Key Required) */
val AutoNaviVectorTileSource = object : OnlineTileSourceBase(
    "AutoNavi-Vector",
    3, 19, 256, ".png",
    arrayOf(
        "https://wprd01.is.autonavi.com/appmaptile?",
        "https://wprd02.is.autonavi.com/appmaptile?",
        "https://wprd03.is.autonavi.com/appmaptile?",
        "https://wprd04.is.autonavi.com/appmaptile?"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val zoom = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return "$baseUrl&lang=zh_cn&size=1&scale=1&style=7&x=$x&y=$y&z=$zoom"
    }
}

/** High-speed AutoNavi (高德地图) Satellite Tile Source */
val AutoNaviSatelliteTileSource = object : OnlineTileSourceBase(
    "AutoNavi-Satellite",
    3, 19, 256, ".png",
    arrayOf(
        "https://wprd01.is.autonavi.com/appmaptile?",
        "https://wprd02.is.autonavi.com/appmaptile?",
        "https://wprd03.is.autonavi.com/appmaptile?",
        "https://wprd04.is.autonavi.com/appmaptile?"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val zoom = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return "$baseUrl&lang=zh_cn&size=1&scale=1&style=6&x=$x&y=$y&z=$zoom"
    }
}

enum class MapSourceType(val label: String) {
    AUTONAVI_AUTO("高德路网 (跟随系统)"),
    AUTONAVI_VECTOR("高德路网 (浅色标准)"),
    AUTONAVI_DARK("高德路网 (深色夜间)"),
    AUTONAVI_SATELLITE("高德卫星影像"),
    OPEN_STREET_MAP("OSM 国际地图")
}

/**
 * Authentic Apple Maps Dark / Night Mode ColorMatrix Filter for vector tiles.
 * Inverts base light backgrounds to deep night gray (#141416) while keeping roads clear and readable.
 */
val DarkMapColorMatrix = android.graphics.ColorMatrix().apply {
    val r = -0.82f
    val g = -0.82f
    val b = -0.82f
    val offset = 215f
    set(floatArrayOf(
        r,  0f, 0f, 0f, offset,
        0f, g,  0f, 0f, offset,
        0f, 0f, b,  0f, offset + 15f,
        0f, 0f, 0f, 1f, 0f
    ))
}
val DarkMapColorFilter = android.graphics.ColorMatrixColorFilter(DarkMapColorMatrix)

/**
 * Apple Maps Style Vector Pin & Radar Marker Generator.
 * Creates crisp, high-DPI teardrop pins with ground shadow, white stroke, and concentric core.
 */
object MapPinHelper {
    private var cachedSelectedPin: BitmapDrawable? = null
    private var cachedActiveMockPin: BitmapDrawable? = null
    private var cachedJoystickPin: BitmapDrawable? = null
    private var cachedRunnerPin: BitmapDrawable? = null

    fun getSelectedPin(context: Context): BitmapDrawable {
        cachedSelectedPin?.let { return it }
        val d = createTeardropPin(
            context = context,
            primaryColor = android.graphics.Color.parseColor("#FF3B30"), // Apple iOS Red
            strokeColor = android.graphics.Color.WHITE
        )
        cachedSelectedPin = d
        return d
    }

    fun getActiveMockPin(context: Context): BitmapDrawable {
        cachedActiveMockPin?.let { return it }
        val d = createTeardropPin(
            context = context,
            primaryColor = android.graphics.Color.parseColor("#34C759"), // Apple iOS Green
            strokeColor = android.graphics.Color.WHITE
        )
        cachedActiveMockPin = d
        return d
    }

    fun getJoystickPin(context: Context): BitmapDrawable {
        cachedJoystickPin?.let { return it }
        val d = createRadarPin(
            context = context,
            ringColor = android.graphics.Color.parseColor("#33007AFF"),
            coreColor = android.graphics.Color.parseColor("#007AFF") // iOS Blue
        )
        cachedJoystickPin = d
        return d
    }

    fun getRunnerPin(context: Context): BitmapDrawable {
        cachedRunnerPin?.let { return it }
        val d = createRadarPin(
            context = context,
            ringColor = android.graphics.Color.parseColor("#33FF9500"),
            coreColor = android.graphics.Color.parseColor("#FF9500") // iOS Orange
        )
        cachedRunnerPin = d
        return d
    }

    private var cachedOriginPin: BitmapDrawable? = null
    private var cachedDestinationPin: BitmapDrawable? = null

    fun getOriginPin(context: Context): BitmapDrawable {
        cachedOriginPin?.let { return it }
        val d = createTeardropPin(
            context = context,
            primaryColor = android.graphics.Color.parseColor("#34C759"), // Apple Green (Start)
            strokeColor = android.graphics.Color.WHITE
        )
        cachedOriginPin = d
        return d
    }

    fun getDestinationPin(context: Context): BitmapDrawable {
        cachedDestinationPin?.let { return it }
        val d = createTeardropPin(
            context = context,
            primaryColor = android.graphics.Color.parseColor("#FF9500"), // Apple Orange (Destination)
            strokeColor = android.graphics.Color.WHITE
        )
        cachedDestinationPin = d
        return d
    }

    /**
     * Keep a lightweight icon per marker rather than a native bitmap per number.
     * The three circular backgrounds are shared by density; only the text varies.
     */
    fun getWaypointPin(context: Context, number: Int, isTerminal: Boolean): Drawable {
        val kind = when {
            number == 1 -> WaypointPinKind.FIRST
            isTerminal -> WaypointPinKind.LAST
            else -> WaypointPinKind.MIDDLE
        }
        return WaypointPinDrawable(
            density = context.resources.displayMetrics.density,
            number = number.coerceAtLeast(1),
            kind = kind
        )
    }

    private val cachedAppPins = mutableMapOf<Int, BitmapDrawable>()

    fun getAppPin(context: Context, color: Int): BitmapDrawable {
        return cachedAppPins.getOrPut(color) {
            createTeardropPin(
                context = context,
                primaryColor = color,
                strokeColor = android.graphics.Color.WHITE
            )
        }
    }

    private var cachedRealLocationPuck: BitmapDrawable? = null

    fun getRealLocationPuck(context: Context): BitmapDrawable {
        cachedRealLocationPuck?.let { return it }
        val density = context.resources.displayMetrics.density
        val size = (38 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = size / 2f

        // 1. Soft glowing outer pulse ring (iOS Royal Blue 20% alpha)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(55, 0, 122, 255)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, center - 2f * density, haloPaint)

        // 2. Light blue stroke ring
        val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(120, 0, 122, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
        canvas.drawCircle(center, center, center - 4.5f * density, ringStroke)

        // 3. Crisp white border
        val whiteBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, 9f * density, whiteBorder)

        // 4. Solid vibrant Apple Blue center core
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#007AFF")
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, 6.5f * density, corePaint)

        val d = BitmapDrawable(context.resources, bitmap)
        cachedRealLocationPuck = d
        return d
    }

    private fun createTeardropPin(
        context: Context,
        primaryColor: Int,
        strokeColor: Int
    ): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val w = (38 * density).toInt()
        val h = (48 * density).toInt()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = w / 2f
        val strokeWidth = 2.5f * density
        val shadowHeight = 6f * density
        val tipY = h - shadowHeight - 2f * density
        val topPadding = 2f * density
        val r = (w - strokeWidth * 2f - 4f * density) / 2f
        val cy = topPadding + strokeWidth + r

        // 1. Ground Shadow (soft drop shadow)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(70, 0, 0, 0)
            style = Paint.Style.FILL
        }
        val shadowRect = RectF(
            cx - r * 0.75f,
            h - shadowHeight - 1f * density,
            cx + r * 0.75f,
            h - 1f * density
        )
        canvas.drawOval(shadowRect, shadowPaint)

        // 2. Teardrop Path
        val path = Path().apply {
            moveTo(cx, tipY)
            // Left curve to bulb
            cubicTo(
                cx - r * 0.95f, cy + r * 0.95f,
                cx - r, cy + r * 0.45f,
                cx - r, cy
            )
            // Top circle arc
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false)
            // Right curve back to tip
            cubicTo(
                cx + r, cy + r * 0.45f,
                cx + r * 0.95f, cy + r * 0.95f,
                cx, tipY
            )
            close()
        }

        // 3. Body Fill
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, fillPaint)

        // 4. White Outer Stroke
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, strokePaint)

        // 5. Inner White Concentric Circle
        val innerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val innerRadius = r * 0.44f
        canvas.drawCircle(cx, cy, innerRadius, innerCirclePaint)

        // 6. Inner Dot (Center Target)
        val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, innerRadius * 0.45f, centerDotPaint)

        return BitmapDrawable(context.resources, bitmap)
    }

    private fun createRadarPin(
        context: Context,
        ringColor: Int,
        coreColor: Int
    ): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val size = (34 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = size / 2f

        // Outer translucent pulse ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, center - 2f * density, ringPaint)

        // White halo border
        val whiteBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val coreWhiteRadius = 9f * density
        canvas.drawCircle(center, center, coreWhiteRadius, whiteBorderPaint)

        // Inner solid core
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coreColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, 6.5f * density, corePaint)

        return BitmapDrawable(context.resources, bitmap)
    }
}

private enum class WaypointPinKind(val fill: Int) {
    FIRST(0xFF34C759.toInt()),
    LAST(0xFFFF9500.toInt()),
    MIDDLE(0xFF0F6C6D.toInt())
}

private fun waypointPinSize(density: Float): Int = (34 * density).toInt().coerceAtLeast(1)

private object WaypointPinAssets {
    // Each density keeps just three small rasters, independent of waypoint count.
    private val assets = object : LruCache<Float, WaypointPinAtlas>(3) {
        override fun create(key: Float): WaypointPinAtlas = WaypointPinAtlas(key)
    }

    fun forDensity(density: Float): WaypointPinAtlas = checkNotNull(assets.get(density))
}

private class WaypointPinAtlas(density: Float) {
    private val side = waypointPinSize(density)
    private val center = side / 2f
    private val square = Rect(0, 0, side, side)
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val normalText = NumberPainter(center, 12f * density)
    private val smallText = NumberPainter(center, 10f * density)
    private val backgrounds = Array(WaypointPinKind.entries.size) { ordinal ->
        Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(62, 0, 0, 0)
            }
            canvas.drawCircle(center, center + 1.5f * density, center - 1.5f * density, paint)
            paint.color = WaypointPinKind.entries[ordinal].fill
            canvas.drawCircle(center, center, center - 3f * density, paint)
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * density
            canvas.drawCircle(center, center, center - 3.5f * density, paint)
        }
    }

    fun draw(canvas: Canvas, kind: WaypointPinKind, label: String) {
        canvas.drawBitmap(backgrounds[kind.ordinal], null, square, backdropPaint)
        val text = if (label.length > 2) smallText else normalText
        canvas.drawText(label, center, text.baseline, text.paint)
    }

    private class NumberPainter(center: Float, pixelSize: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = pixelSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = paint.fontMetrics.run { center - (ascent + descent) / 2f }
    }
}

/** Per-marker bounds, alpha and tint. Never retains a bitmap indexed by waypoint number. */
private class WaypointPinDrawable(
    private val density: Float,
    number: Int,
    private val kind: WaypointPinKind
) : Drawable() {
    private val label = number.toString()
    private val side = waypointPinSize(density)
    private var opacity = 255
    private var explicitColorFilter: ColorFilter? = null
    private var tint: ColorStateList? = null
    private var porterDuffMode: PorterDuff.Mode? = PorterDuff.Mode.SRC_IN
    private var modernTint = false
    private var blendMode: BlendMode? = BlendMode.SRC_IN
    private var tintColor: Int? = null
    private var tintFilter: ColorFilter? = null
    private var layerPaint: Paint? = null

    override fun getIntrinsicWidth(): Int = side

    override fun getIntrinsicHeight(): Int = side

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = if (opacity == 0) PixelFormat.TRANSPARENT else PixelFormat.TRANSLUCENT

    override fun getAlpha(): Int = opacity

    override fun setAlpha(alpha: Int) {
        val normalized = alpha.coerceIn(0, 255)
        if (opacity == normalized) return
        opacity = normalized
        invalidateSelf()
    }

    override fun getColorFilter(): ColorFilter? = explicitColorFilter

    override fun setColorFilter(colorFilter: ColorFilter?) {
        if (explicitColorFilter === colorFilter) return
        explicitColorFilter = colorFilter
        invalidateSelf()
    }

    override fun isStateful(): Boolean = tint?.isStateful == true

    override fun onStateChange(state: IntArray): Boolean = updateTint()

    override fun setTintList(tint: ColorStateList?) {
        if (this.tint == tint) return
        this.tint = tint
        updateTint(force = true)
    }

    override fun setTintMode(tintMode: PorterDuff.Mode?) {
        if (!modernTint && porterDuffMode == tintMode) return
        modernTint = false
        porterDuffMode = tintMode
        updateTint(force = true)
    }

    override fun setTintBlendMode(blendMode: BlendMode?) {
        if (modernTint && this.blendMode == blendMode) return
        modernTint = true
        this.blendMode = blendMode
        updateTint(force = true)
    }

    private fun updateTint(force: Boolean = false): Boolean {
        val color = tint?.let { it.getColorForState(state, it.defaultColor) }
        if (!force && color == tintColor) return false
        tintColor = color
        tintFilter = color?.let {
            if (modernTint) blendMode?.let { mode -> BlendModeColorFilter(color, mode) }
            else porterDuffMode?.let { mode -> PorterDuffColorFilter(color, mode) }
        }
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val box = bounds
        if (box.isEmpty || opacity == 0) return
        val filter = explicitColorFilter ?: tintFilter
        val restored = if (filter != null || opacity < 255) {
            // Apply alpha/tint once to the composed icon, just like BitmapDrawable.
            val paint = layerPaint ?: Paint().also { layerPaint = it }
            paint.alpha = opacity
            paint.colorFilter = filter
            canvas.saveLayer(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), paint)
        } else {
            canvas.save()
        }
        try {
            canvas.translate(box.left.toFloat(), box.top.toFloat())
            if (box.width() != side || box.height() != side) {
                canvas.scale(box.width().toFloat() / side, box.height().toFloat() / side)
            }
            WaypointPinAssets.forDensity(density).draw(canvas, kind, label)
        } finally {
            canvas.restoreToCount(restored)
        }
    }
}
