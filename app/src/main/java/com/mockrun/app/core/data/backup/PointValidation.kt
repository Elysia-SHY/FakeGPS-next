package com.mockrun.app.core.data.backup

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader

/**
 * Preserve the exact historical JSON, but reject values that would crash the app or silently
 * become (0, 0) in Gson. Read one point at a time, including multi-megabyte tracks.
 */
internal fun countValidatedPoints(json: String, track: Boolean): Int {
    val latKey = if (track) "lat" else "latitude"
    val lonKey = if (track) "lon" else "longitude"
    var count = 0
    JsonReader(StringReader(json)).use { input ->
        input.beginArray()
        val seen = HashSet<String>(12)
        while (input.hasNext()) {
            seen.clear()
            input.beginObject()
            while (input.hasNext()) {
                val name = input.nextName()
                require(name.length <= 128 && seen.size < 64 && seen.add(name))
                when (name) {
                    latKey -> require(input.number() in -90.0..90.0)
                    lonKey -> require(input.number() in -180.0..180.0)
                    "alt", "altitude" -> require(input.number().isFinite())
                    "speedMps", "bearing", "accuracyM" -> require(input.number().toFloat().isFinite())
                    "tMs", "steps" -> {
                        require(input.peek() == JsonToken.NUMBER)
                        input.nextLong()
                    }
                    "cadenceSpm" -> {
                        require(input.peek() == JsonToken.NUMBER)
                        input.nextInt()
                    }
                    "name" -> {
                        require(input.peek() in setOf(JsonToken.NULL, JsonToken.STRING))
                        input.skipValue()
                    }
                    else -> {
                        // Historical extra scalar labels are harmless. Never recurse through a tree.
                        require(input.peek() != JsonToken.BEGIN_OBJECT && input.peek() != JsonToken.BEGIN_ARRAY)
                        input.skipValue()
                    }
                }
            }
            input.endObject()
            require(latKey in seen && lonKey in seen)
            count++
        }
        input.endArray()
        require(input.peek() == JsonToken.END_DOCUMENT && count > 0)
    }
    return count
}

private fun JsonReader.number(): Double {
    require(peek() == JsonToken.NUMBER)
    return nextDouble()
}
