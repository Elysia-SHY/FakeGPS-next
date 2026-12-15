package com.mockrun.app.core.data.parser

import android.util.Xml
import com.mockrun.app.domain.model.WayPoint
import org.xmlpull.v1.XmlPullParser
import java.io.FilterInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses GPX files using Android XmlPullParser.
 * Supports trkpt (track), rtept (route), and wpt (waypoint) elements.
 * All output coordinates are WGS-84.
 */
@Singleton
class GpxParser @Inject constructor() {

    enum class SegmentKind { TRACK, ROUTE }

    data class Segment(
        val name: String?,
        val points: List<WayPoint>,
        val kind: SegmentKind,
        /** Present for the segments of a multi-segment track. */
        val partNumber: Int? = null
    )

    data class Document(
        val name: String?,
        val segments: List<Segment>,
        val standaloneWaypoints: List<WayPoint>
    )

    /** Compatibility convenience for callers expecting a single path, never flattening tracks. */
    fun parse(inputStream: InputStream): List<WayPoint> =
        readDocument(inputStream).segments.singleOrNull()?.points.orEmpty()

    /**
     * Reject an invalid file as a unit. Substituting 0 or dropping bad points silently changes
     * the path. Use the root namespace so a vendor's <extensions> cannot add fake waypoints.
     */
    fun readDocument(inputStream: InputStream): Document {
        val segments = mutableListOf<Segment>()
        val standalone = mutableListOf<WayPoint>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(BoundedInputStream(inputStream), null)
        var namespace: String? = null
        var rootSeen = false
        var routeName: String? = null
        var metadataName: String? = null
        var section: String? = null
        var currentPoints: MutableList<WayPoint>? = null
        val trackParts = mutableListOf<List<WayPoint>>()
        var pointCount = 0
        var segmentCount = 0
        fun countSegment() {
            if (++segmentCount > MAX_SEGMENTS) throw InvalidGpx("GPX 路线或轨迹分段过多，请拆分文件")
        }
        var nameCharacters = 0
        fun readName(): String? {
            val name = parser.nextText().trim()
            nameCharacters += name.length
            if (nameCharacters > MAX_NAME_CHARS) throw InvalidGpx("GPX 名称数据过大，请精简名称或分段导入")
            return name.ifBlank { null }
        }
        var point: WayPoint? = null
        var pointDepth = 0
        var skipDepth = 0

        while (true) {
            when (parser.nextToken()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.DOCDECL -> throw InvalidGpx("不支持含文档类型声明的 GPX 文件")
                XmlPullParser.START_TAG -> {
                    if (parser.depth > MAX_DEPTH) throw InvalidGpx("GPX 嵌套层级过深")
                    if (skipDepth != 0) continue
                    if (parser.depth == 1) {
                        if (parser.name != "gpx" || rootSeen) throw InvalidGpx("不是有效的 GPX 文件")
                        rootSeen = true
                        namespace = parser.namespace
                        continue
                    }
                    if (parser.namespace != namespace || parser.name == "extensions") {
                        skipDepth = parser.depth
                        continue
                    }
                    val depth = parser.depth
                    if (depth == 2) {
                        section = parser.name
                        when (section) {
                            "rte" -> {
                                countSegment()
                                routeName = null
                                currentPoints = mutableListOf()
                            }
                            "trk" -> {
                                routeName = null
                                trackParts.clear()
                            }
                        }
                    }
                    when (parser.name) {
                        "trkseg" -> if (depth == 3 && section == "trk") {
                            countSegment()
                            currentPoints = mutableListOf()
                        }
                        "trkpt", "rtept", "wpt" -> {
                            if (point != null) throw InvalidGpx("GPX 航点嵌套错误")
                            val correctlyPlaced = when (parser.name) {
                                "wpt" -> depth == 2
                                "rtept" -> depth == 3 && section == "rte" && currentPoints != null
                                else -> depth == 4 && section == "trk" && currentPoints != null
                            }
                            if (!correctlyPlaced) {
                                skipDepth = depth
                                continue
                            }
                            if (++pointCount > MAX_POINTS) throw InvalidGpx("GPX 超过 ${MAX_POINTS} 个航点，请分段导入")
                            val lat = parser.getAttributeValue("", "lat")?.toDoubleOrNull()
                            val lon = parser.getAttributeValue("", "lon")?.toDoubleOrNull()
                            if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                                throw InvalidGpx("第 $pointCount 个航点的经纬度无效")
                            }
                            point = WayPoint(lat, lon)
                            pointDepth = depth
                        }
                        "ele" -> if (point != null && depth == pointDepth + 1) {
                            val altitude = parser.nextText().trim().toDoubleOrNull()
                            if (altitude == null || !altitude.isFinite()) throw InvalidGpx("第 $pointCount 个航点的海拔无效")
                            point = point.copy(altitude = altitude)
                        }
                        "name" -> if (point != null && depth == pointDepth + 1) {
                            point = point.copy(name = readName())
                        } else if (depth == 2 && metadataName == null) {
                            metadataName = readName() // GPX 1.0 puts this at the root.
                        } else if (point == null && depth == 3) {
                            when (section) {
                                "trk", "rte" -> if (routeName == null) routeName = readName()
                                "metadata" -> if (metadataName == null) metadataName = readName()
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val depth = parser.depth
                    if (skipDepth != 0) {
                        if (depth == skipDepth) skipDepth = 0
                        continue
                    }
                    if (point != null && depth == pointDepth) {
                        if (depth == 2) standalone.add(point) else currentPoints?.add(point)
                        point = null
                    }
                    if (depth == 3 && section == "trk" && parser.name == "trkseg") {
                        currentPoints?.let(trackParts::add)
                        currentPoints = null
                    }
                    if (depth == 2) {
                        when (section) {
                            "rte" -> segments.add(Segment(routeName, currentPoints.orEmpty(), SegmentKind.ROUTE))
                            "trk" -> trackParts.forEachIndexed { index, points ->
                                segments.add(Segment(routeName, points, SegmentKind.TRACK,
                                    partNumber = (index + 1).takeIf { trackParts.size > 1 }))
                            }
                        }
                        trackParts.clear()
                        currentPoints = null
                        section = null
                    }
                }
            }
        }
        if (!rootSeen) throw InvalidGpx("不是有效的 GPX 文件")
        return Document(metadataName, segments, standalone)
    }

    internal class InvalidGpx(message: String) : IllegalArgumentException(message)

    /** Content providers need not declare the length, so meter the bytes actually consumed. */
    private class BoundedInputStream(input: InputStream) : FilterInputStream(input) {
        private var remaining = MAX_INPUT_BYTES

        private fun consume(count: Int) {
            remaining -= count
            if (remaining < 0) throw InvalidGpx("GPX 文件超过 16 MiB，请分段导入")
        }

        override fun read(): Int = super.read().also { if (it != -1) consume(1) }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, minOf(length, remaining + 1)).also { if (it > 0) consume(it) }
    }

    companion object {
        internal const val MAX_POINTS = 10_000
        internal const val MAX_SEGMENTS = 500
        private const val MAX_NAME_CHARS = 256 * 1024
        private const val MAX_DEPTH = 64
        private const val MAX_INPUT_BYTES = 16 * 1024 * 1024
    }
}
