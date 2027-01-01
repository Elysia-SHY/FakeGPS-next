package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import com.mockrun.app.domain.model.WayPoint
import org.json.JSONObject
import java.util.PriorityQueue
import kotlin.math.*

internal enum class AreaTool(val title: String) {
    TRACK("附近跑道"), LOOP("区域环线"), VIA("途经点")
}

internal data class Region(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center = WayPoint((south + north) / 2, (west + east) / 2)
    val diagonal = Route.haversineDistance(WayPoint(south, west), WayPoint(north, east))
    fun contains(p: WayPoint) = p.latitude in south..north && p.longitude in west..east
    val valid get() = south < north && west < east && south >= -85 && north <= 85 &&
        west >= -180 && east <= 180 && east-west < 1 && diagonal in 20.0..4500.0
    companion object {
        fun box(a: WayPoint, b: WayPoint) = Region(min(a.latitude,b.latitude), min(a.longitude,b.longitude),
            max(a.latitude,b.latitude), max(a.longitude,b.longitude))
        fun around(p: WayPoint, radius: Int): Region {
            val y = radius / 111195.0
            val x = y / cos(Math.toRadians(p.latitude))
            return Region(p.latitude-y,p.longitude-x,p.latitude+y,p.longitude+x)
        }
    }
}

/** Only follow mapped edges. Crossing lines without a common OSM node are not a junction. */
internal class AreaPlanner(private val area: Region, private val tool: AreaTool,
    private val exclusionMetres: Int = 0) {
    // Test the entire segment, including a crossing whose endpoints are outside the disk.
    private fun blocked(a: WayPoint, b: WayPoint): Boolean {
        if (exclusionMetres <= 0) return false
        val s = 111195 * cos(Math.toRadians(area.center.latitude))
        val x = (a.longitude-area.center.longitude)*s
        val y = (a.latitude-area.center.latitude)*111195
        val dx = (b.longitude-a.longitude)*s
        val dy = (b.latitude-a.latitude)*111195
        val t = (-(x*dx+y*dy)/max(1e-12, dx*dx+dy*dy)).coerceIn(0.0,1.0)
        return hypot(x+t*dx,y+t*dy) < exclusionMetres
    }
    private val points = hashMapOf<Long, WayPoint>()
    private val edges = hashMapOf<Long, MutableMap<Long, Double>>()
    private val tracks = mutableListOf<Route>()
    private val barriers = hashSetOf<Long>()
    private val allowed = setOf("path","footway","pedestrian","living_street","residential","service","steps","track")
    private val denied = setOf("no","private","customers","military","permit","destination","use_sidepath")
    private fun usable(tags: JSONObject): Boolean {
        val foot = tags.optString("foot")
        return foot !in denied && (tags.optString("access") !in denied || foot in setOf("yes","designated","permissive")) &&
            tags.optString("area") != "yes" && tags.optString("indoor") != "yes" &&
            !tags.has("construction") && tags.optString("sidewalk") != "no"
    }

    fun generate(json: String, anchors: List<WayPoint> = emptyList(), target: Int = 400): List<Route> {
        require(area.valid && target in 50..10000)
        edges.clear(); points.clear(); tracks.clear(); barriers.clear()
        val root = JSONObject(json)
        require(!root.has("remark")) { "Incomplete Overpass result" }
        val elements = root.getJSONArray("elements")
        require(elements.length() <= 20000)
        for (i in 0 until elements.length()) {
            val e = elements.getJSONObject(i)
            val tags = e.optJSONObject("tags") ?: continue
            if (e.optString("type") == "node" && (!usable(tags) ||
                    (tags.has("barrier") && tags.optString("foot") !in setOf("yes","designated","permissive")))) {
                barriers += e.getLong("id")
            }
        }
        var size = 0
        for (i in 0 until elements.length()) {
            val e = elements.getJSONObject(i)
            if (e.optString("type") != "way") continue
            val tags = e.optJSONObject("tags") ?: continue
            if (!usable(tags) || tags.has("building") || tags.has("barrier") ||
                tags.optString("athletics") in setOf("long_jump","high_jump","triple_jump","pole_vault")) continue
            val track = tags.optString("leisure") == "track"
            val sport = tags.optString("sport")
            if (track && sport.isNotBlank() && sport.split(';').none { it.trim() in setOf("athletics","running","jogging") }) continue
            if (!track && (tool == AreaTool.TRACK || tags.optString("highway") !in allowed)) continue
            val geo = e.optJSONArray("geometry") ?: continue
            val nodes = e.optJSONArray("nodes") ?: continue
            if (geo.length() != nodes.length() || nodes.length() < 2) continue
            size += nodes.length()
            require(size <= 50000)
            val ids = ArrayList<Long>()
            var previous: Long? = null
            var whole = true
            for (j in 0 until nodes.length()) {
                val id = nodes.getLong(j)
                val pair = geo.optJSONObject(j)
                val p = pair?.let { WayPoint(it.optDouble("lat"), it.optDouble("lon")) }
                if (p == null || !area.contains(p) || id in barriers) {
                    previous = null
                    continue
                }
                val known = points.putIfAbsent(id, p)
                require(known == null || known == p)
                ids.add(id)
                previous?.let { from ->
                    val d = distance(from, id)
                    if (d in 0.05..1000.0 && !blocked(points.getValue(from),p)) {
                        edges.getOrPut(from) { hashMapOf() }[id] = d
                        edges.getOrPut(id) { hashMapOf() }[from] = d
                    } else whole = false
                }
                previous = id
            }
            if (track && whole && ids.size == nodes.length() && ids.size >= 7 && ids.first() == ids.last()) {
                val name = tags.optString("name").take(60).ifBlank { "田径跑道" }
                val route = circuit(ids, name)
                if (route.totalDistanceMeters in 100.0..1500.0) tracks += route
            }
        }
        if (tool == AreaTool.VIA) {
            require(anchors.size in 2..12)
            val snapped = anchors.map { anchor ->
                val id = edges.keys.minByOrNull { Route.haversineDistance(points.getValue(it), anchor) } ?: return emptyList()
                if (Route.haversineDistance(points.getValue(id), anchor) > 60) return emptyList()
                id
            }
            val path = mutableListOf(snapped.first())
            for ((a,b) in snapped.zipWithNext()) {
                val section = shortest(a,b,false) ?: return emptyList()
                path.addAll(section.drop(1))
            }
            return if (path.size > 1) listOf(Route(name = "步行途经路线", waypoints = path.map { points.getValue(it) },
                mode = if (path.first() == path.last()) RouteMode.LOOP else RouteMode.ONE_WAY)) else emptyList()
        }
        if (tool == AreaTool.TRACK && tracks.isNotEmpty()) return tracks.sortedBy { near(it) }.take(8)
        val choices = if (tool == AreaTool.LOOP) tracks.toMutableList() else mutableListOf<Route>()
        // Close an actual cycle by finding a return path without the selected edge.
        val candidates = edges.keys.sortedBy { Route.haversineDistance(area.center, points.getValue(it)) }
        val checked = hashSetOf<Set<Long>>()
        var attempts = 0
        outer@ for (a in candidates) {
            for (b in edges.getValue(a).keys.sorted()) {
                if (a > b) continue
                if (++attempts > 48) break@outer
                val cycle = shortest(a,b,true) ?: continue
                if (cycle.size < (if (tool == AreaTool.TRACK) 6 else 3) || !checked.add(cycle.toSet())) continue
                val route = circuit(cycle + a, if (tool == AreaTool.TRACK) "分段跑道" else "步行环线")
                val length = route.totalDistanceMeters
                if (length in (if (tool == AreaTool.TRACK) 100.0..1500.0 else 50.0..10000.0)) choices += route
            }
        }
        if (tool == AreaTool.LOOP && candidates.size >= 4) {
            // Include larger cycles than the smallest city block. Find two disjoint walks
            // to a far vertex, without joining unrelated ways or retracing a cul-de-sac.
            val starts = candidates.take(4)
            val ends = candidates.sortedBy { abs(Route.haversineDistance(area.center,points.getValue(it)) - target * 0.38) }
            for (a in starts) for (b in ends.take(5)) {
                if (a == b) continue
                val out = shortest(a,b,false) ?: continue
                val back = shortest(b,a,out.size == 2, out.drop(1).dropLast(1).toSet()) ?: continue
                val ids = out + back.drop(1)
                if (!checked.add(ids.toSet())) continue
                val route = circuit(ids, "步行环线")
                if (route.totalDistanceMeters in 50.0..10000.0) choices += route
            }
        }
        return choices.sortedBy { if (tool == AreaTool.TRACK) near(it) else score(it,target) }
            .distinctBy { it.waypoints.toSet() }.take(8)
    }

    // Penalise long, narrow loops following the two sides of the same street.
    private fun score(route: Route, target: Int): Double {
        val scale = 111195.0 * 111195 * cos(Math.toRadians(area.center.latitude))
        val area2 = abs(route.waypoints.zipWithNext().sumOf { (a,b) ->
            (a.longitude-b.longitude) * (a.latitude+b.latitude-2*area.center.latitude)
        }) * scale
        val length = route.totalDistanceMeters
        val compactness = (2 * PI * area2 / (length*length)).coerceIn(0.0,1.0)
        return abs(length-target) + target * max(0.0,0.55-compactness) + near(route)*0.15
    }

    private fun circuit(ids: List<Long>, name: String): Route {
        val ring = ids.dropLast(1).map { points.getValue(it) }
        val i = ring.indices.minBy { Route.haversineDistance(area.center, ring[it]) }
        return Route(name = name, waypoints = ring.drop(i) + ring.take(i+1), mode = RouteMode.LOOP)
    }
    private fun near(route: Route) = Route.haversineDistance(area.center, route.waypoints.first())
    private fun distance(a: Long, b: Long) = Route.haversineDistance(points.getValue(a),points.getValue(b))
    private data class Visit(val id: Long, val cost: Double)

    private fun shortest(start: Long, end: Long, skipDirect: Boolean, omit: Set<Long> = emptySet()): List<Long>? {
        val queue = PriorityQueue(compareBy<Visit> { it.cost }.thenBy { it.id })
        val best = hashMapOf(start to 0.0)
        val parent = hashMapOf<Long,Long>()
        queue.add(Visit(start,0.0))
        while (queue.isNotEmpty()) {
            val (id,cost) = queue.remove()
            if (best[id] != cost) continue
            if (id == end) return generateSequence(end) { parent[it] }.toList().asReversed()
            if (skipDirect && (cost > 10000 || best.size > 5000)) break
            for ((next, metres) in edges[id].orEmpty()) {
                if (next in omit || (skipDirect && id == start && next == end)) continue
                val sum = cost + metres
                if (sum >= (best[next] ?: Double.POSITIVE_INFINITY)) continue
                parent[next] = id
                best[next] = sum
                queue.add(Visit(next, sum))
            }
        }
        return null
    }
}
