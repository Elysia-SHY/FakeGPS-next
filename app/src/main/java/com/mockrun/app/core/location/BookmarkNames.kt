package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import java.util.Locale

internal object BookmarkNames {
    private const val PREFIX = "收藏地点: "
    private val pair = Regex("""([+-]?\d{1,3}(?:[.,]\d+)?)[,，]\s*([+-]?\d{1,3}(?:[.,]\d+)?)""")

    fun pending(lat: Double, lon: Double) = PREFIX + String.format(Locale.ROOT, "%.6f, %.6f", lat, lon)

    fun address(text: String?): String? = text?.trim()?.takeIf {
        it.isNotEmpty() && it != "无效坐标" && it != "null" && !pair.matches(it)
    }

    fun resolved(text: String) = PREFIX + text.take(50)

    // Old releases used four decimals from AddressResolver or six from the loading state.
    fun needsAddress(route: Route): Boolean {
        val point = route.waypoints.singleOrNull() ?: return false
        val value = route.name.trim().removePrefix("收藏地点:").removePrefix("收藏地点：").trim()
        val match = pair.matchEntire(value) ?: return false
        fun matches(part: String, coordinate: Double): Boolean {
            val normalized = part.replace(',', '.')
            val digits = normalized.substringAfter('.', "").length
            return normalized.toDoubleOrNull() == coordinate ||
                (digits in 4..6 && normalized == String.format(Locale.ROOT, "%." + digits + "f", coordinate))
        }
        return matches(match.groupValues[1], point.latitude) && matches(match.groupValues[2], point.longitude)
    }
}
