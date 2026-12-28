package com.mockrun.app.core.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import com.mockrun.app.util.DiagnosticJournal
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale

private const val TAG = "AddressResolver"

/**
 * Reverse geocoding utility to resolve human-readable street/area address
 * from GPS coordinates.
 */
object AddressResolver {

    private const val MAX_CACHE_SIZE = 128

    // Thread-safe bounded LRU cache to prevent memory leaks during long-running simulations
    private val cache: MutableMap<Pair<Long, Long>, String> = Collections.synchronizedMap(
        object : LinkedHashMap<Pair<Long, Long>, String>(MAX_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Long, Long>, String>?): Boolean {
                return size > MAX_CACHE_SIZE
            }
        }
    )

    private val lookup = Mutex()
    private var nextOsmRequest = 0L

    suspend fun resolveAddress(context: Context, latitude: Double, longitude: Double): String {
        // Guard against invalid coordinates
        if (latitude.isNaN() || longitude.isNaN() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return "无效坐标"
        }

        return lookupAddress(context, latitude, longitude) ?: formatFallbackCoordinate(latitude, longitude)
    }

    suspend fun lookupAddress(context: Context, latitude: Double, longitude: Double): String? =
        cachedLookup(latitude, longitude) {
            val (gcjLat, gcjLon) = CoordinateConverter.wgs84ToGcj02(latitude, longitude)
            BookmarkNames.address(querySystemGeocoder(context, gcjLat, gcjLon)) ?: run {
                delay((nextOsmRequest - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                nextOsmRequest = SystemClock.elapsedRealtime() + 1100L
                queryOsmFallback(latitude, longitude)
            }
        }

    internal suspend fun cachedLookup(latitude: Double, longitude: Double, load: suspend () -> String?): String? {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val key = latitude.toBits() to longitude.toBits()
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            lookup.withLock {
                cache[key] ?: BookmarkNames.address(load())?.also { cache[key] = it }
            }
        }
    }

    private fun querySystemGeocoder(
        context: Context,
        gcjLat: Double,
        gcjLon: Double
    ): String? = runCatching {
        val geocoder = Geocoder(context, Locale.CHINA)
        @Suppress("DEPRECATION")
        val list = geocoder.getFromLocation(gcjLat, gcjLon, 1)
        if (!list.isNullOrEmpty()) {
            formatAddress(list[0])
        } else null
    }.onFailure { DiagnosticJournal.mark(TAG, "querySystemGeocoder", "FAILED") }.getOrNull()

    private fun queryOsmFallback(lat: Double, lon: Double): String? {
        var connection: HttpURLConnection? = null
        return runCatching {
            val url = URL("https://nominatim.openstreetmap.org/reverse?format=json&lat=$lat&lon=$lon&zoom=18")
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("User-Agent", "FakeGPS-next (https://github.com/Elysia-SHY/FakeGPS-next)")
            }
            if (connection?.responseCode == 200) {
                val text = connection?.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = JSONObject(text)
                json.optString("display_name").takeIf { it.isNotBlank() }
            } else {
                DiagnosticJournal.mark(TAG, "queryOsmFallback", "FAILED")
                null
            }
        }.onFailure { DiagnosticJournal.mark(TAG, "queryOsmFallback", "FAILED") }.getOrNull().also {
            connection?.disconnect()
        }
    }

    private fun formatAddress(addr: Address): String? {
        val sb = StringBuilder()
        val province = addr.adminArea
        val city = addr.locality
        val district = addr.subLocality
        val road = addr.thoroughfare
        val feature = addr.featureName

        if (!province.isNullOrBlank()) sb.append(province)
        if (!city.isNullOrBlank() && city != province) sb.append(city)
        if (!district.isNullOrBlank()) sb.append(district)
        if (!road.isNullOrBlank()) sb.append(road)
        if (!feature.isNullOrBlank() && feature != road && feature != district) sb.append(feature)

        val text = sb.toString().trim()
        return BookmarkNames.address(text) ?: BookmarkNames.address(addr.getAddressLine(0))
    }

    private fun formatFallbackCoordinate(lat: Double, lon: Double): String =
        "${"%.4f".format(lat)}, ${"%.4f".format(lon)}"
}
