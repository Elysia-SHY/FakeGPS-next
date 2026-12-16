package com.mockrun.app.core.data.backup

import android.content.Context
import com.mockrun.app.core.data.SimParamStore
import com.mockrun.app.core.location.CadenceMode
import com.mockrun.app.domain.model.RouteMode
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Stable wire keys, never arbitrary preference file names from a document. Adding a field
 * requires an explicit portability decision. In particular, we never copy raw shared preferences files.
 * A full restore resets only the owned keys, not the rest of the file.
 */
internal object PortableSettings {
    private const val UI = "fake_gps_ui_prefs"
    private const val OFFSET = "bookmark_location_settings"
    private const val CRUISE = "fake_gps_sim_params"
    private const val CADENCE = "fake_gps_cadence_prefs"
    private const val JOYSTICK = "fake_gps_joystick_prefs"
    private const val LAST = "last_mock_selection"
    private enum class Kind { BOOL, INT, LONG, FLOAT, ENUM }
    private data class Field(val file: String, val name: String, val kind: Kind)

    private val fields = linkedMapOf(
        1 to Field(UI, "is_liquid_glass_enabled", Kind.BOOL),
        2 to Field(UI, "glass_detailed", Kind.BOOL),
        3 to Field(UI, "glass_follow_power_saver", Kind.BOOL),
        4 to Field(UI, "accent_color_argb", Kind.INT),
        5 to Field(UI, "bg_has_custom_wallpaper", Kind.BOOL),
        6 to Field(OFFSET, "random_offset_enabled", Kind.BOOL),
        7 to Field(OFFSET, "random_offset_min_radius", Kind.INT),
        8 to Field(OFFSET, "random_offset_max_radius", Kind.INT),
        9 to Field(CRUISE, "cruise_speed_kmh", Kind.FLOAT),
        10 to Field(CRUISE, "route_mode", Kind.ENUM),
        // 11 is reserved; the device-operation switch stays local, never exported or replaced.
        12 to Field(CADENCE, "cadence_mode", Kind.ENUM),
        13 to Field(CADENCE, "cadence_custom_spm", Kind.INT),
        14 to Field(JOYSTICK, "pref_joystick_size_dp", Kind.INT),
        15 to Field(LAST, "latitude_bits", Kind.LONG),
        16 to Field(LAST, "longitude_bits", Kind.LONG)
    )
    private val groups = fields.entries.groupBy { it.value.file }

    fun snapshot(context: Context): Map<Int, Any> = buildMap {
        for ((file, entries) in groups) {
            val values = context.getSharedPreferences(file, Context.MODE_PRIVATE).all
            for ((id, field) in entries) values[field.name]?.let { put(id, it) }
        }
    }

    fun hasWallpaper(values: Map<Int, Any>) = values[5] == true

    fun validate(values: Map<Int, Any>) {
        for ((id, value) in values) {
            require(when (id) {
                1, 2, 3, 5, 6 -> value is Boolean
                4 -> value is Int && value ushr 24 == 255
                7, 8 -> value is Int && value in 1..100
                9 -> value is Float && value in SimParamStore.MIN_SPEED_KMH..SimParamStore.MAX_SPEED_KMH
                10 -> value is String && RouteMode.entries.any { it.name == value }
                12 -> value is String && CadenceMode.entries.any { it.name == value }
                13 -> value is Int && value in 40..300
                14 -> value is Int && value in 80..240
                15 -> value is Long && Double.fromBits(value) in -90.0..90.0
                16 -> value is Long && Double.fromBits(value) in -180.0..180.0
                else -> false
            })
        }
        require((15 in values) == (16 in values))
        require((values[7] as? Int ?: 1) <= (values[8] as? Int ?: 100))
    }

    fun write(out: DataOutputStream, values: Map<Int, Any>) {
        out.writeInt(values.size)
        for ((id, value) in values.toSortedMap()) {
            out.writeByte(id)
            when (fields.getValue(id).kind) {
                Kind.BOOL -> out.writeBoolean(value as Boolean)
                Kind.INT -> out.writeInt(value as Int)
                Kind.LONG -> out.writeLong(value as Long)
                Kind.FLOAT -> out.writeFloat(value as Float)
                Kind.ENUM -> out.writeUTF(value as String)
            }
        }
    }

    fun read(input: DataInputStream): Map<Int, Any> = buildMap {
        val count = input.readInt()
        require(count in 0..fields.size)
        repeat(count) {
            val id = input.readUnsignedByte()
            val field = requireNotNull(fields[id])
            require(!containsKey(id))
            put(id, when (field.kind) {
                Kind.BOOL -> input.strictBoolean()
                Kind.INT -> input.readInt()
                Kind.LONG -> input.readLong()
                Kind.FLOAT -> input.readFloat()
                Kind.ENUM -> input.readUTF().also { require(it.length <= 64) }
            })
        }
    }

    /** Synchronous commits on the restore I/O thread, including rollback. */
    fun install(context: Context, values: Map<Int, Any>) {
        for ((file, entries) in groups) {
            val edit = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
            for ((id, field) in entries) {
                when (val value = values[id]) {
                    null -> edit.remove(field.name)
                    is Boolean -> edit.putBoolean(field.name, value)
                    is Int -> edit.putInt(field.name, value)
                    is Long -> edit.putLong(field.name, value)
                    is Float -> edit.putFloat(field.name, value)
                    is String -> edit.putString(field.name, value)
                    else -> error("Unsupported preference")
                }
            }
            check(edit.commit()) { "Preference commit failed" }
        }
    }
}

internal fun DataInputStream.strictBoolean(): Boolean =
    readUnsignedByte().also { require(it in 0..1) } == 1
