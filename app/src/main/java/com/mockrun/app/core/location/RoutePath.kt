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
    private val forwardLimit = DoubleArray(points.size)
    private val reverseLimit = DoubleArray(points.size)
    val length: Double get() = metres[end]

    init {
        for (i in 0 until end) {
            metres[i + 1] = metres[i] + Route.haversineDistance(points[i], points[i + 1])
            bearings[i] = bearing(points[i], points[i + 1])
        }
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
            val speed = limits.computeCurvatureConstrainedSpeed(MAX_SPEED_MS, radius)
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
                reverseLimit[i] = min(reverseLimit[i], reachable(reverseLimit[i - 1], i - 1))
            }
        }
    }

    private fun reachable(exitSpeed: Double, segment: Int) =
        sqrt(exitSpeed * exitSpeed + 2.0 * BRAKE * (metres[segment + 1] - metres[segment]))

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
            a.altitude + fraction * (b.altitude - a.altitude)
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
