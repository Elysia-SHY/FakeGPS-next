package com.mockrun.app.core.location

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

internal class MapResponseTooLarge : IOException("Map response exceeds the read limit")
internal class MapSearchUnavailable : IOException("Map search response unavailable")

/** Count actual body bytes delivered by the connection, not its Content-Length header. */
internal fun InputStream.readMapResponse(maxBytes: Int): String {
    require(maxBytes in 1 until Int.MAX_VALUE)
    val output = ByteArrayOutputStream(minOf(8192, maxBytes))
    val buffer = ByteArray(minOf(8192, maxBytes + 1))
    while (true) {
        val remaining = maxBytes - output.size()
        val count = read(buffer, 0, minOf(buffer.size, remaining + 1))
        if (count == -1) break
        if (count > remaining) throw MapResponseTooLarge()
        if (count == 0) {
            val next = read()
            if (next == -1) break
            if (remaining == 0) throw MapResponseTooLarge()
            output.write(next)
        } else {
            output.write(buffer, 0, count)
        }
    }
    return output.toString(Charsets.UTF_8.name())
}
