package com.mockrun.app.feature.map

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import kotlin.math.*

/** Local metric coordinates, east and south positive, origin at the tap. */
internal data class Oval(
    val x: Double, val y: Double, val angle: Double,
    val halfStraight: Double, val radius: Double
) {
    private val c = cos(angle)
    private val s = sin(angle)
    val length get() = 4 * halfStraight + 2 * PI * radius

    fun contains(px: Double, py: Double): Boolean {
        val u = (px - x) * c + (py - y) * s
        val v = (py - y) * c - (px - x) * s
        return hypot(max(0.0, abs(u) - halfStraight), v) <= radius
    }

    // Walk each half from straight to semicircle. Equal arc-length sampling
    // keeps curvature stable without duplicating tangent points.
    fun outline(n: Int, offset: Double = 0.0, visit: (Double, Double) -> Unit) {
        val r = radius + offset
        val h = halfStraight
        for (i in 0 until n) {
            val sign = if (i < n / 2) 1.0 else -1.0
            val d = (i % (n / 2)) * (2 * h + PI * r) / (n / 2)
            val a = max(0.0, d - 2 * h) / r
            val u = if (d < 2 * h) d - h else h + r * sin(a)
            val v = -r * cos(a)
            visit(x + sign * (u * c - v * s), y + sign * (u * s + v * c))
        }
    }

    fun route(origin: WayPoint, clockwise: Boolean): Route {
        val pts = ArrayList<WayPoint>()
        val scale = cos(Math.toRadians(origin.latitude))
        outline(2 * ceil(length / 7).toInt()) { east, south ->
            val lat = origin.latitude - Math.toDegrees(south / EARTH)
            val lon = origin.longitude + Math.toDegrees(east / (EARTH * scale))
            pts.add(WayPoint(lat, (lon + 540) % 360 - 180))
        }
        pts.add(pts.first())
        if (!clockwise) pts.reverse()
        return Route(name = "操场跑道 · 约${length.roundToInt()}米", waypoints = pts, mode = RouteMode.LOOP)
    }

    companion object {
        private const val EARTH = 6371000.0

        // First two points mark the ends of one straight, third its opposite side.
        fun assist(a: WayPoint, b: WayPoint, opposite: WayPoint): Oval? {
            fun east(p: WayPoint) = Math.toRadians((p.longitude - a.longitude + 540) % 360 - 180) *
                EARTH * cos(Math.toRadians(a.latitude))
            fun south(p: WayPoint) = Math.toRadians(a.latitude - p.latitude) * EARTH
            val dx = east(b)
            val dy = south(b)
            val len = hypot(dx, dy)
            if (len !in 12.0..160.0) return null
            val r = (dx * south(opposite) - dy * east(opposite)) / (2 * len)
            if (abs(r) !in 9.0..70.0) return null
            return Oval(dx / 2 - r * dy / len, dy / 2 + r * dx / len, atan2(dy, dx), len / 2, abs(r))
        }
    }
}

/** Input is a north-up, 1 m per pixel satellite crop centred on the tap. */
internal object TrackDetector {
    const val SIZE = 384

    fun detect(pixels: IntArray): Oval? {
        require(pixels.size == SIZE * SIZE)
        val mask = ByteArray(pixels.size) { i ->
            val rgb = pixels[i]
            val r = (rgb shr 16) and 255
            val g = (rgb shr 8) and 255
            val b = rgb and 255
            when {
                r >= 58 && r - g >= 16 && r - b >= 10 -> 1
                b >= 64 && b - r >= 21 && b - g >= 9 -> 2
                else -> 0
            }
        }
        val seen = BooleanArray(mask.size)
        val queue = IntArray(mask.size)
        var best: Oval? = null
        var bestScore = 0.48
        for (start in mask.indices) {
            val color = mask[start]
            if (color.toInt() == 0 || seen[start]) continue
            var n = 1
            var head = 0
            queue[0] = start
            seen[start] = true
            // Bridge thin painted lane lines, but keep separate playing fields apart.
            while (head < n) {
                val p = queue[head++]
                val x = p % SIZE
                val y = p / SIZE
                for (v in max(0, y-2)..min(SIZE-1, y+2)) {
                    for (u in max(0, x-2)..min(SIZE-1, x+2)) {
                        val j = v * SIZE + u
                        if (!seen[j] && mask[j] == color) {
                            seen[j] = true
                            queue[n++] = j
                        }
                    }
                }
            }
            if (n !in 350..14500) continue
            val guess = fit(queue, n) ?: continue
            if (!guess.copy(radius = guess.radius + 10).contains(0.0, 0.0)) continue
            fun hits(o: Oval, offset: Double): Int {
                var count = 0
                o.outline(80, offset) { x, y ->
                    val i = x.roundToInt() + SIZE/2
                    val j = y.roundToInt() + SIZE/2
                    if (i in 0 until SIZE && j in 0 until SIZE && mask[j*SIZE+i] == color) count++
                }
                return count
            }
            fun score(o: Oval): Double {
                if (o.radius !in 10.0..62.0 || o.halfStraight !in 7.0..75.0 || o.length !in 120.0..610.0) return -1.0
                val band = hits(o, 0.0) * 2 + hits(o, 1.5) + hits(o, -1.5)
                return (band - 2.0 * hits(o, 9.0) - 1.4 * hits(o, -9.0)) / 320.0
            }
            var oval = guess
            var quality = score(oval)
            for (step in doubleArrayOf(4.0, 2.0, 1.0, 0.5)) {
                repeat(2) {
                    for (delta in doubleArrayOf(step, -step)) {
                        for (candidate in listOf(
                            oval.copy(x = oval.x + delta), oval.copy(y = oval.y + delta),
                            oval.copy(angle = oval.angle + delta / (oval.radius + oval.halfStraight)),
                            oval.copy(halfStraight = oval.halfStraight + delta), oval.copy(radius = oval.radius + delta)
                        )) {
                            val q = score(candidate)
                            if (q > quality) { quality = q; oval = candidate }
                        }
                    }
                }
            }
            // A rectangular border also matches the straights. Require evidence
            // around all four shoulders of the semicircles.
            var shoulders = 0
            for (side in listOf(-1, 1)) for (end in listOf(-1, 1)) {
                var found = 0
                for (deg in 24..66 step 3) {
                    val t = Math.toRadians(deg.toDouble())
                    val u = end * (oval.halfStraight + oval.radius * cos(t))
                    val v = side * oval.radius * sin(t)
                    val i = SIZE/2 + (oval.x + u*cos(oval.angle) - v*sin(oval.angle)).roundToInt()
                    val j = SIZE/2 + (oval.y + v*cos(oval.angle) + u*sin(oval.angle)).roundToInt()
                    if (i in 0 until SIZE && j in 0 until SIZE && mask[j*SIZE+i] == color) found++
                }
                if (found >= 8) shoulders++
            }
            if (shoulders >= 3 && quality > bestScore && oval.contains(0.0, 0.0) && hits(oval, 0.0) >= 55 &&
                hits(oval, -9.0) < 52 && hits(oval, 9.0) < 32) {
                bestScore = quality
                best = oval
            }
        }
        return best
    }

    // Principal axis from second moments, then trimmed extents to reject outliers.
    private fun fit(indices: IntArray, n: Int): Oval? {
        val u = DoubleArray(n)
        val v = DoubleArray(n)
        var xx = 0.0; var xy = 0.0; var yy = 0.0
        var x = 0.0; var y = 0.0
        for (i in 0 until n) {
            val a = (indices[i] % SIZE - SIZE/2).toDouble()
            val b = (indices[i] / SIZE - SIZE/2).toDouble()
            x += a; y += b; xx += a*a; xy += a*b; yy += b*b
        }
        val angle = 0.5 * atan2(2 * (xy - x*y/n), xx - yy - (x*x-y*y)/n)
        val c = cos(angle)
        val s = sin(angle)
        for (i in 0 until n) {
            val a = indices[i] % SIZE - SIZE/2
            val b = indices[i] / SIZE - SIZE/2
            u[i] = a*c + b*s
            v[i] = b*c - a*s
        }
        u.sort(); v.sort()
        val lo = n / 100
        val hi = n - 1 - lo
        val a = (u[lo] + u[hi])/2
        val b = (v[lo] + v[hi])/2
        val width = (v[hi] - v[lo])/2
        val h = (u[hi] - u[lo])/2 - width
        if (width !in 11.0..70.0 || h !in 4.0..80.0) return null
        val r = width - (n / (4*h + 2*PI*width) / 2).coerceIn(1.5, 6.0)
        return Oval(a*c-b*s, a*s+b*c, angle, h, r)
    }
}

// Dense sampled loops keep their geometry when saved or reversed, but lose the
// transient picker reference. Retain all editing handles in selection mode.
internal fun denseLoop(points: List<WayPoint>): Boolean =
    points.size >= 32 && points.first() == points.last() &&
        (1 until points.size).all { Route.haversineDistance(points[it - 1], points[it]) <= 4.0 }
