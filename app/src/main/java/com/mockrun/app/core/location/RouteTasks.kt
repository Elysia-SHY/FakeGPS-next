package com.mockrun.app.core.location

import android.content.Context
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import com.google.gson.Gson
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.RouteMode
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class RouteCheckpoint(
    val speed: Float, val mode: RouteMode, val cadence: CadencePrefs.Snapshot,
    val metres: Double = 0.0, val elapsed: Long = 0, val steps: Long = 0
) {
    fun encode() = JSONObject().put("speed", speed.toDouble()).put("mode", mode.name)
        .put("enabled", cadence.enabled).put("cadence", cadence.mode.name)
        .put("custom", cadence.customSpm).put("metres", metres)
        .put("elapsed", elapsed).put("steps", steps).toString()

    companion object {
        fun decode(json: String) = with(JSONObject(json)) {
            RouteCheckpoint(getDouble("speed").toFloat(), RouteMode.valueOf(getString("mode")),
                CadencePrefs.Snapshot(getBoolean("enabled"), CadenceMode.valueOf(getString("cadence")),
                    getInt("custom")), getDouble("metres"), getLong("elapsed"), getLong("steps"))
                .also {
                    require(RouteMotion.validSpeed(it.speed) && it.metres.isFinite() &&
                        it.metres >= 0 && it.elapsed >= 0 && it.steps >= 0 && it.cadence.customSpm in 40..300)
                }
        }
    }
}

data class RouteTask(val id: String, val route: Route, val checkpoint: RouteCheckpoint)

/** Only explicit saves survive a stop. The temporary slot belongs to the current session. */
object RouteTasks {
    const val TEMP = "current"
    private val gson = Gson()
    private fun dir(c: Context) = File(c.noBackupFilesDir, "routes-v1").apply { mkdirs() }
    private fun file(c: Context, id: String, suffix: String): File {
        require(id == TEMP || UUID.fromString(id).toString() == id)
        return File(dir(c), "$id.$suffix")
    }

    private fun File.write(text: String) {
        val tmp = File(parentFile, "$name.tmp")
        try {
            tmp.outputStream().use { it.write(text.toByteArray()); it.fd.sync() }
            Files.move(tmp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }

    @Synchronized fun create(c: Context, route: Route, point: RouteCheckpoint, temp: Boolean = false): String {
        require(route.waypoints.size >= 2)
        val id = if (temp) TEMP else UUID.randomUUID().toString()
        // A temporary route replacement must never inherit an earlier route's distance.
        file(c, id, "state").delete()
        file(c, id, "route").write(gson.toJson(route.copy(id = 0L)))
        save(c, id, point)
        return id
    }

    @Synchronized fun save(c: Context, id: String, point: RouteCheckpoint) {
        require(file(c, id, "route").exists())
        file(c, id, "state").write(point.encode())
    }

    @Synchronized fun read(c: Context, id: String): RouteTask {
        val cp = RouteCheckpoint.decode(file(c, id, "state").readText())
        val route = gson.fromJson(file(c, id, "route").readText(), Route::class.java)
        require(route.waypoints.size >= 2)
        return RouteTask(id, route.copy(mode = cp.mode), cp)
    }

    fun list(c: Context) = dir(c).listFiles().orEmpty().filter { it.extension == "state" }
        .sortedByDescending { it.lastModified() }.map { runCatching { read(c, it.nameWithoutExtension) } }

    @Synchronized fun delete(c: Context, id: String) {
        file(c, id, "state").delete()
        file(c, id, "route").delete()
    }
}
