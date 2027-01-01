package com.mockrun.app.core.location

import android.content.Context
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal object AreaSource {
    const val PRIMARY = "https://overpass-api.de/api/interpreter"
    const val SECONDARY = "https://overpass.private.coffee/api/interpreter"
    const val LIMIT = 4 * 1024 * 1024

    fun endpoint(text: String): URI {
        val uri = URI(text.trim())
        require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
            uri.fragment == null && uri.query == null && uri.path.isNotBlank())
        return uri
    }

    fun query(area: Region, tracksOnly: Boolean): String {
        require(area.valid)
        val box = "(${area.south},${area.west},${area.north},${area.east})"
        return buildString {
            append("[out:json][timeout:15];(")
            append("way[leisure=track]$box;")
            if (!tracksOnly) append("way[highway~\"^(footway|path|residential|pedestrian|living_street|steps|service|track)$\"]$box;")
            append("node[barrier]$box;node[access]$box;node[foot=no]$box;);out geom;")
        }
    }

    suspend fun fetch(area: Region, tracksOnly: Boolean, custom: String): String {
        val body = ("data=" + URLEncoder.encode(query(area, tracksOnly), "UTF-8")).toByteArray()
        val servers = if (custom.isBlank()) listOf(PRIMARY,SECONDARY) else listOf(custom)
        for (server in servers) {
            currentCoroutineContext().ensureActive()
            val conn = endpoint(server).toURL().openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6000
                conn.readTimeout = 18000
                conn.instanceFollowRedirects = false
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("User-Agent","FakeGPS-next/2.8 (https://github.com/Elysia-SHY/FakeGPS-next)")
                conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded")
                conn.outputStream.use { it.write(body) }
                if (conn.responseCode == 200) {
                    val data = conn.inputStream.use { it.readMapResponse(LIMIT) }
                    if (data.trimStart().startsWith("{")) return data
                }
            } catch (e: CancellationException) { throw e }
            catch (e: MapResponseTooLarge) { throw e }
            catch (_: java.io.IOException) { /* try only the announced public fallback */ }
            finally { conn.disconnect() }
        }
        throw java.io.IOException("Map query unavailable")
    }

    fun file(context: Context) = File(context.noBackupFilesDir,"area-map-v1.json")
    fun save(context: Context, json: String) {
        val dest = file(context)
        val tmp = File.createTempFile("region", ".tmp", context.noBackupFilesDir)
        try {
            tmp.writeText(json)
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        } finally { tmp.delete() }
    }

    /** Local suggestions only. No coordinates leave the device while moving the map. */
    fun nearby(context: Context, center: WayPoint) = runCatching {
        AreaPlanner(Region.around(center, 500), AreaTool.TRACK).generate(file(context).readText()).firstOrNull()
    }.getOrNull()
}
