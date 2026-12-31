package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.WayPoint
import kotlin.math.*

/**
 * Immutable metric polyline. The same forward distances drive both directions; a reversal
 * neither rebuilds the route nor accumulates the round-off of a differently ordered sum.
 */
internal class RoutePath private constructor(
    private val points: List<WayPoint>,
    val closed: Boolean,
    private val limits: KinematicsEngine
) {
    val end = points.lastIndex
    val metres = DoubleArray(points.size)
    private val bearings = DoubleArray(end)
    private val turn = DoubleArray(points.size)
    private val blendRadius = DoubleArray(points.size)
    private val cornerSpeed = DoubleArray(points.size) { MAX_SPEED_MS }
    private val grade = DoubleArray(end)
    private val slope = DoubleArray(points.size)
    private val forwardLimit = DoubleArray(points.size)
    private val reverseLimit = DoubleArray(points.size)
    val length: Double get() = metres[end]

    init {
        for (i in 0 until end) {
            metres[i + 1] = metres[i] + Route.haversineDistance(points[i], points[i + 1])
            bearings[i] = bearing(points[i], points[i + 1])
        }
        prepareElevation()
        for (i in 0..end) {
            if (!closed && (i == 0 || i == end)) continue // terminal speed = 0
            val prev = if (i == 0) end - 1 else i - 1
            val next = if (i == end) 0 else i
            val approach = bearing(points[i], points[prev]) + 180.0
            val angle = (bearings[next] - approach + 540.0) % 360.0 - 180.0
            turn[i] = angle
            val shorter = min(metres[prev + 1] - metres[prev], metres[next + 1] - metres[next])
            val blend = min(4.0, shorter * 0.5)
            blendRadius[i] = blend
            // A tangent fillet of size "blend" would have this radius. Only speed and
            // heading use the fillet: preserve every user waypoint and its distance.
            val radius = if (abs(angle) < 1e-6) Double.POSITIVE_INFINITY
                else blend / tan(Math.toRadians(abs(angle) * 0.5))
            // The peak derivative of the smooth heading is 0.75 * angle / blend.
            val headingRadius = blend / (0.75 * Math.toRadians(abs(angle)))
            val speed = limits.computeCurvatureConstrainedSpeed(MAX_SPEED_MS, min(radius, headingRadius))
            cornerSpeed[i] = speed
            forwardLimit[i] = speed
            reverseLimit[i] = speed
        }
        // Back-propagate the braking envelope across all intervening (even tiny) segments.
        // A second sweep of a loop propagates the first bend across the seam.
        repeat(if (closed) 2 else 1) {
            for (i in end - 1 downTo 0) {
                forwardLimit[i] = min(forwardLimit[i], reachable(forwardLimit[i + 1], i))
            }
            if (closed) forwardLimit[end] = forwardLimit[0]
        }
        if (!closed) {
            for (i in 1..end) {
                reverseLimit[i] = min(reverseLimit[i], reachable(reverseLimit[i - 1], i - 1, true))
            }
        }
    }

    // Slow through the middle half of the heading transition. Keep the original
    // coordinates and metre indices for saved checkpoints, ETA and reverse playback.
    fun core(i: Int) = if (cornerSpeed[i] < MAX_SPEED_MS) blendRadius[i] * 0.5 else 0.0
    fun turnSpeed(i: Int) = cornerSpeed[i]

    private fun reachable(exitSpeed: Double, segment: Int, reverse: Boolean = false): Double {
        val approach = metres[segment + 1] - metres[segment] - core(if (reverse) segment else segment + 1)
        return sqrt(exitSpeed * exitSpeed + 2.0 * BRAKE * approach)
    }

    private fun prepareElevation() {
        if (points.all { it.altitude == points.first().altitude }) return
        // Monotone Hermite slopes flatten at summits and valleys without overshoot.
        fun rise(i: Int) = (points[i + 1].altitude - points[i].altitude) / (metres[i + 1] - metres[i])
        for (i in 0..end) {
            val a = if (i > 0) rise(i - 1) else rise(if (closed) end - 1 else 0)
            val b = if (i < end) rise(i) else rise(if (closed) 0 else end - 1)
            slope[i] = if (a * b > 0.0) 2.0 / (1.0 / a + 1.0 / b) else 0.0
        }
        // Estimate grade over at least 30 m where possible, so metre-spaced GPX
        // elevation noise does not cause a new speed target at every waypoint.
        if (length < 15.0) return
        var left = 0
        var right = 1
        for (i in 0 until end) {
            val mid = (metres[i] + metres[i + 1]) * 0.5
            val lo = min(metres[i], max(0.0, mid - 15.0))
            val hi = max(metres[i + 1], min(length, mid + 15.0))
            while (left < i && metres[left + 1] <= lo) left++
            right = max(right, i + 1)
            while (right < end && metres[right] < hi) right++
            val g = (points[right].altitude - points[left].altitude) / (metres[right] - metres[left])
            if (abs(g) <= 0.30) grade[i] = g
        }
    }

    fun terrainSpeed(segment: Int, reverse: Boolean, cruise: Double): Double {
        val g = if (reverse) -grade[segment] else grade[segment]
        // Keep the requested pace as a ceiling. Ignore low grades and ease the
        // effect out at vehicle speeds. Steep descents also require control.
        val effort = if (g > 0.0) 2.0 * (g - 0.01) else -g - 0.06
        val weight = ((12.0 - cruise) / 7.0).coerceIn(0.0, 1.0)
        return cruise * (1.0 - weight * effort.coerceIn(0.0, 0.28))
    }

    fun limit(knot: Int, reverse: Boolean) =
        if (reverse) reverseLimit[knot] else forwardLimit[knot]

    fun segment(distance: Double): Int {
        val index = metres.binarySearch(distance)
        return (if (index < 0) -index - 2 else index).coerceIn(0, end - 1)
    }

    /** Advance on the sphere's tangent basis; no long-way longitude lerp at ±180°. */
    fun point(distance: Double, segment: Int): WayPoint {
        val a = points[segment]
        val b = points[segment + 1]
        if (distance <= metres[segment]) return a
        if (distance >= metres[segment + 1]) return b
        val along = distance - metres[segment]
        val fraction = along / (metres[segment + 1] - metres[segment])
        val span = metres[segment + 1] - metres[segment]
        val rise = b.altitude - a.altitude
        val t = fraction
        val altitude = a.altitude + t * rise + t * (1 - t) *
            ((1 - t) * (span * slope[segment] - rise) - t * (span * slope[segment + 1] - rise))
        val arc = along / KinematicsEngine.EARTH_RADIUS_M
        val lat = Math.toRadians(a.latitude)
        val az = Math.toRadians(bearings[segment])
        val forward = sin(arc) * cos(az)
        val east = sin(arc) * sin(az)
        val radial = cos(lat) * cos(arc) - sin(lat) * forward
        val height = sin(lat) * cos(arc) + cos(lat) * forward
        val lon = a.longitude + Math.toDegrees(atan2(east, radial))
        return WayPoint(
            Math.toDegrees(atan2(height, hypot(east, radial))),
            (lon + 540.0) % 360.0 - 180.0,
            altitude
        )
    }

    /** Blend signed turns on the shortest arc over non-overlapping windows around knots. */
    fun heading(distance: Double, segment: Int, p: WayPoint): Double {
        val from = distance - metres[segment]
        val left = metres[segment + 1] - distance
        val tangent = if (left > 1e-5) bearing(p, points[segment + 1])
            else bearing(points[segment + 1], points[segment]) + 180.0
        return when {
            from < blendRadius[segment] -> tangent - turn[segment] * weight(from / blendRadius[segment])
            left < blendRadius[segment + 1] -> tangent + turn[segment + 1] * weight(left / blendRadius[segment + 1])
            else -> tangent
        }
    }

    private fun weight(u: Double) = 0.5 - 0.75 * u + 0.25 * u * u * u

    private fun bearing(a: WayPoint, b: WayPoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        return (Math.toDegrees(atan2(
            sin(dLon) * cos(lat2),
            cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        )) + 360.0) % 360.0
    }

    companion object {
        const val MAX_SPEED_MS = com.mockrun.app.core.data.SimParamStore.MAX_SPEED_KMH / 3.6
        const val BRAKE = 1.8 // m/s²
        fun create(route: Route, closed: Boolean, limits: KinematicsEngine): RoutePath? {
            val points = ArrayList<WayPoint>(route.waypoints.size + 1)
            for (p in route.waypoints) {
                if (p.latitude !in -90.0..90.0 || p.longitude !in -180.0..180.0 || !p.altitude.isFinite()) return null
                if (points.isEmpty() || Route.haversineDistance(points.last(), p) > 1e-8) {
                    points.add(p)
                }
            }
            if (points.size < 2) return null
            if (closed) {
                if (Route.haversineDistance(points.last(), points.first()) > 1e-8) points.add(points.first())
                else points[points.lastIndex] = points.first()
            }
            return RoutePath(points, closed, limits)
        }
    }
}
