package com.mockrun.app.serviceqa

import android.app.Application
import com.mockrun.app.core.location.*
import com.mockrun.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, manifest = Config.NONE)
class AreaPlannerTest {
    private val pts = listOf(WayPoint(0.0,0.0),WayPoint(0.0,0.001),WayPoint(0.001,0.001),WayPoint(0.001,0.0))
    private val area = Region.around(pts[0], 300)
    private fun way(ids: List<Int>, tags: String = ""): String {
        val geometry = ids.joinToString { """{"lat":${pts[it].latitude},"lon":${pts[it].longitude}}""" }
        return """{"type":"way","tags":{"highway":"footway"$tags},"nodes":$ids,"geometry":[$geometry]}"""
    }
    private fun data(vararg ways: String) = """{"elements":[${ways.joinToString()}]}"""
    private val ring = way(listOf(0,1,2,3,0))

    @Test fun cycleIsClosedAndClippedByRegion() {
        val loop = AreaPlanner(area, AreaTool.LOOP).generate(data(ring)).single()
        assertEquals(RouteMode.LOOP,loop.mode)
        assertEquals(loop.waypoints.first(),loop.waypoints.last())
        assertEquals(445.0,loop.totalDistanceMeters,1.0)
        assertTrue(AreaPlanner(Region.around(pts[0], 90), AreaTool.LOOP).generate(data(ring)).isEmpty())
        assertTrue(AreaPlanner(area, AreaTool.TRACK).generate(data(ring)).isEmpty())
    }

    @Test fun avoidsBarriersAndDeniedShortcuts() {
        val graph = data(ring, way(listOf(0,2), ""","access":"private"""".trim()),
            """{"type":"node","id":1,"tags":{"barrier":"wall"}}""")
        val plan = AreaPlanner(area,AreaTool.VIA)
        val result = plan.generate(graph,listOf(pts[0],pts[2])).single()
        assertEquals(listOf(pts[0],pts[3],pts[2]),result.waypoints)
        assertTrue(plan.generate(graph,listOf(pts[0],pts[1])).isEmpty())
        assertTrue(AreaPlanner(area,AreaTool.LOOP).generate(graph).isEmpty())
    }

    @Test fun excludesAnEdgeCrossingTheCenterEvenWhenEndpointsAreClear() {
        val center = Region.around(WayPoint(0.0005,0.0005),300)
        val plan = AreaPlanner(center,AreaTool.VIA,40)
        val result = plan.generate(data(ring,way(listOf(0,2))),listOf(pts[0],pts[2])).single()
        assertEquals(3,result.waypoints.size)
    }

    @Test fun mixedAnchorsRequireConnectivityAndOrder() {
        val plan = AreaPlanner(area,AreaTool.VIA)
        assertTrue(plan.generate(data(way(listOf(0,1)),way(listOf(2,3))),listOf(pts[0],pts[2])).isEmpty())
        assertEquals(pts, plan.generate(data(ring),pts).single().waypoints)
        assertTrue(runCatching { AreaSource.endpoint("http://example.org/api") }.isFailure)
        assertTrue(runCatching { AreaSource.endpoint("https://u@example.org/api") }.isFailure)
        assertTrue(AreaSource.query(area,true).contains("leisure=track"))
    }
}
