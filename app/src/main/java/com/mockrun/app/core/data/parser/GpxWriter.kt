package com.mockrun.app.core.data.parser

import android.util.Xml
import com.mockrun.app.domain.model.Route
import java.io.File
import java.io.StringWriter
import java.io.Writer
import java.math.BigDecimal

/** A streaming GPX 1.1 writer shared by text export and FileProvider sharing. */
internal object GpxWriter {
    private const val NS = "http://www.topografix.com/GPX/1/1"

    fun asString(route: Route): String = StringWriter().also { write(route, it) }.toString()

    fun toCache(cacheDir: File, route: Route): File {
        val dir = File(cacheDir, "gpx")
        check(dir.isDirectory || dir.mkdirs() || dir.isDirectory) { "无法创建导出目录" }
        val safeName = route.name.replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
            .take(60).ifBlank { "route" }
        // A pending share must keep referring to the same bytes, even for identical names.
        val file = File.createTempFile("${safeName}_".padEnd(3, '_'), ".gpx", dir)
        try {
            file.bufferedWriter(Charsets.UTF_8).use { write(route, it) }
            return file
        } catch (error: Exception) {
            file.delete() // Only this invocation's incomplete temporary file.
            throw error
        }
    }

    private fun write(route: Route, writer: Writer) {
        require(route.waypoints.isNotEmpty()) { "没有可导出的航点" }
        val xml = Xml.newSerializer()
        xml.setOutput(writer)
        xml.startDocument("UTF-8", null)
        xml.setPrefix("", NS)
        xml.startTag(NS, "gpx").attribute(null, "version", "1.1").attribute(null, "creator", "FakeGPS")
        xml.startTag(NS, "trk")
        xml.startTag(NS, "name").text(route.name).endTag(NS, "name")
        xml.startTag(NS, "trkseg")
        for (point in route.waypoints) {
            require(point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0 && point.altitude.isFinite()) {
                "航点经纬度或海拔无效"
            }
            xml.startTag(NS, "trkpt")
                .attribute(null, "lat", BigDecimal.valueOf(point.latitude).toPlainString())
                .attribute(null, "lon", BigDecimal.valueOf(point.longitude).toPlainString())
            xml.startTag(NS, "ele").text(BigDecimal.valueOf(point.altitude).toPlainString()).endTag(NS, "ele")
            point.name?.let { xml.startTag(NS, "name").text(it).endTag(NS, "name") }
            xml.endTag(NS, "trkpt")
        }
        xml.endTag(NS, "trkseg").endTag(NS, "trk").endTag(NS, "gpx")
        xml.endDocument()
    }
}
