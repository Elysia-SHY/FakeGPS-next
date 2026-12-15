package com.mockrun.app.core.data.parser

import android.app.Application
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.WayPoint
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class GpxRoundTripTest {
    @get:Rule val temp = TemporaryFolder()
    private val parser = GpxParser()

    @Test fun prefixedElementsSkipExtensionsAndKeepPointNamesSeparate() {
        val xml = """
            <g:gpx xmlns:g="http://www.topografix.com/GPX/1/1" xmlns:x="urn:vendor">
              <g:metadata><g:name>文件名</g:name></g:metadata>
              <g:wpt lat="0" lon="-1"><g:name>起点</g:name></g:wpt>
              <g:rte><g:name>沿河</g:name><g:rtept lat="1" lon="2"><g:ele>-5.5</g:ele></g:rtept></g:rte>
              <g:trk><g:trkseg><g:trkpt lat="3" lon="4">
                <g:extensions><g:name>ignore</g:name><g:trkpt lat="9" lon="9"/></g:extensions>
                <x:ele>100</x:ele>
              </g:trkpt></g:trkseg></g:trk>
            </g:gpx>
        """.trimIndent()
        val document = parser.readDocument(xml.byteInputStream())
        assertEquals("文件名", document.name)
        assertEquals(listOf(WayPoint(0.0, -1.0, name = "起点")), document.standaloneWaypoints)
        assertEquals(listOf(
            GpxParser.Segment("沿河", listOf(WayPoint(1.0, 2.0, -5.5)), GpxParser.SegmentKind.ROUTE),
            GpxParser.Segment(null, listOf(WayPoint(3.0, 4.0)), GpxParser.SegmentKind.TRACK)
        ), document.segments)
        assertTrue(parser.parse(xml.byteInputStream()).isEmpty())
    }

    @Test fun unrelatedRoutesTrackSegmentsAndStandaloneWaypointsNeverBecomeOnePath() {
        val xml = """
            <gpx xmlns="http://www.topografix.com/GPX/1/1">
              <wpt lat="9" lon="1"/><wpt lat="9" lon="2"/>
              <rte><name>一</name><rtept lat="1" lon="1"/><rtept lat="1" lon="2"/></rte>
              <rte><name>二</name><rtept lat="2" lon="1"/><rtept lat="2" lon="2"/></rte>
              <trk><name>晨练</name>
                <trkseg><trkpt lat="3" lon="1"/><trkpt lat="3" lon="2"/></trkseg>
                <trkseg><trkpt lat="4" lon="1"><name>另段起点</name><ele>20</ele></trkpt><trkpt lat="4" lon="2"/></trkseg>
              </trk>
            </gpx>
        """.trimIndent()
        val document = parser.readDocument(xml.byteInputStream())
        assertEquals(listOf("一", "二", "晨练", "晨练"), document.segments.map { it.name })
        assertEquals(listOf(null, null, 1, 2), document.segments.map { it.partNumber })
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), document.segments.map { it.points.first().latitude })
        assertEquals(WayPoint(4.0, 1.0, 20.0, "另段起点"), document.segments.last().points.first())
        assertEquals(2, document.standaloneWaypoints.size)
    }

    @Test fun badCoordinatesDoNotSilentlyBecomeZeroOrPartialRoutes() {
        listOf(
            """<wpt lon="2"/>""", """<wpt lat="NaN" lon="2"/>""",
            """<wpt lat="90.1" lon="2"/>""", """<wpt lat="0" lon="-181"/>""",
            """<wpt lat="1" lon="0"><ele>Infinity</ele></wpt>"""
        ).forEach { bad ->
            val xml = """<gpx><wpt lat="1" lon="2"/>${bad}<wpt lat="3" lon="4"/></gpx>"""
            assertThrows(GpxParser.InvalidGpx::class.java) { parser.parse(xml.byteInputStream()) }
        }
    }

    @Test fun pointAndNestingBudgetsRejectInsteadOfTruncating() {
        val points = """<wpt lat="0" lon="0"/>""".repeat(GpxParser.MAX_POINTS + 1)
        val deep = "<x>".repeat(65) + "</x>".repeat(65)
        val segments = "<trk>" + "<trkseg/>".repeat(GpxParser.MAX_SEGMENTS + 1) + "</trk>"
        for (body in listOf(points, deep, segments)) {
            assertThrows(GpxParser.InvalidGpx::class.java) { parser.parse("<gpx>$body</gpx>".byteInputStream()) }
        }
    }

    @Test fun twoSharesWithTheSameNameKeepTheirOriginalBytes() {
        val first = Route(name = "晨跑 / A & <B>", waypoints = listOf(
            WayPoint(0.0000001, 12.0, -2.5, "甲 & 乙 <站>"), WayPoint(-2.0, 1.0)
        ))
        val second = first.copy(waypoints = first.waypoints.reversed())
        val file1 = GpxWriter.toCache(temp.root, first)
        val file2 = GpxWriter.toCache(temp.root, second)
        assertNotEquals(file1, file2)
        assertEquals(first.name, file1.inputStream().use(parser::readDocument).segments.single().name)
        assertEquals(first.waypoints, file1.inputStream().use(parser::parse))
        assertEquals(second.waypoints, file2.inputStream().use(parser::parse))
        assertTrue(file1.readText().contains("0.0000001"))
    }
}
