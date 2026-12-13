package com.mockrun.app.core.location

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class BookmarkLocationOffsetTest {
    // Robolectric 同时覆盖 SharedPreferences 的真实读写行为。
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `disabled returns the exact bookmark coordinate`() {
        val result = BookmarkLocationOffset.resolve(
            latitude = 31.230416,
            longitude = 121.473701,
            settings = BookmarkOffsetSettings(enabled = false),
            random = Random(42)
        )

        assertEquals(31.230416, result.first, 0.0)
        assertEquals(121.473701, result.second, 0.0)
    }

    @Test
    fun `enabled keeps every result inside the configured annulus`() {
        val origin = 39.904202 to 116.407394
        val random = Random(42)

        repeat(500) {
            val result = BookmarkLocationOffset.resolve(
                latitude = origin.first,
                longitude = origin.second,
                settings = BookmarkOffsetSettings(
                    enabled = true,
                    minRadiusMeters = 3,
                    maxRadiusMeters = 25
                ),
                random = random
            )
            val distance = distanceMeters(origin, result)
            assertTrue("distance=$distance should be at least 3m", distance >= 2.999)
            assertTrue("distance=$distance should be at most 25m", distance <= 25.001)
        }
    }

    @Test
    fun `successive selections produce different coordinates without changing the origin`() {
        val origin = 22.543096 to 114.057865
        val random = Random(7)
        val settings = BookmarkOffsetSettings(enabled = true, minRadiusMeters = 1, maxRadiusMeters = 10)

        val results = List(12) {
            BookmarkLocationOffset.resolve(origin.first, origin.second, settings, random)
        }

        assertTrue(results.toSet().size > 1)
        assertTrue(results.none { it == origin })
        assertEquals(22.543096, origin.first, 0.0)
        assertEquals(114.057865, origin.second, 0.0)
    }

    @Test
    fun `equal minimum and maximum produce a fixed distance`() {
        val origin = 35.6762 to 139.6503
        val random = Random(99)

        repeat(50) {
            val result = BookmarkLocationOffset.resolve(
                latitude = origin.first,
                longitude = origin.second,
                settings = BookmarkOffsetSettings(enabled = true, minRadiusMeters = 5, maxRadiusMeters = 5),
                random = random
            )
            assertEquals(5.0, distanceMeters(origin, result), 0.001)
        }
    }

    @Test
    fun `polar and date line bookmarks stay within valid coordinate bounds`() {
        val origins = listOf(89.999999 to 179.999999, -89.999999 to -179.999999)
        val random = Random(123)

        for (origin in origins) {
            repeat(100) {
                val result = BookmarkLocationOffset.resolve(
                    latitude = origin.first,
                    longitude = origin.second,
                    settings = BookmarkOffsetSettings(enabled = true, minRadiusMeters = 1, maxRadiusMeters = 100),
                    random = random
                )
                assertTrue(result.first in -90.0..90.0)
                assertTrue(result.second in -180.0..180.0)
            }
        }
    }

    @Test
    fun `preferences retain the switch and custom distance range`() {
        val expected = BookmarkOffsetSettings(enabled = true, minRadiusMeters = 7, maxRadiusMeters = 35)

        BookmarkLocationOffset.save(context, expected)
        val restored = BookmarkLocationOffset.load(context)

        assertEquals(expected, restored)
        BookmarkLocationOffset.save(context, restored.copy(enabled = false))
        assertFalse(BookmarkLocationOffset.load(context).enabled)
    }

    private fun distanceMeters(start: Pair<Double, Double>, end: Pair<Double, Double>): Double {
        val startLat = Math.toRadians(start.first)
        val endLat = Math.toRadians(end.first)
        val deltaLat = endLat - startLat
        val deltaLon = Math.toRadians(end.second - start.second)
        val a = sin(deltaLat / 2.0) * sin(deltaLat / 2.0) +
            cos(startLat) * cos(endLat) * sin(deltaLon / 2.0) * sin(deltaLon / 2.0)
        return 6_371_000.0 * 2.0 * asin(sqrt(a))
    }
}
