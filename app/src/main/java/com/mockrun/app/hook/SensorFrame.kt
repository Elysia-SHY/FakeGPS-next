package com.mockrun.app.hook

import kotlin.math.PI
import kotlin.math.sin

/** A single property prevents a reader mixing cadence, count and time from different ticks. */
internal data class SensorFrame(val elapsedMs: Long, val position: Double, val spm: Int) {
    fun encode() = "$elapsedMs,$position,$spm"

    fun positionAt(ms: Long) = position + (ms - elapsedMs) * spm / 60_000.0

    fun linearZ(ms: Long) = (1.8 * sin(2 * PI * (positionAt(ms) % 1.0))).toFloat()

    fun fresh(now: Long) = now >= elapsedMs && now - elapsedMs <= 5_000L

    companion object {
        const val KEY = "debug.fakegps.sensor_frame"

        fun parse(raw: String): SensorFrame? {
            val fields = raw.split(',')
            if (fields.size != 3) return null
            val time = fields[0].toLongOrNull() ?: return null
            val steps = fields[1].toDoubleOrNull() ?: return null
            val cadence = fields[2].toIntOrNull() ?: return null
            if (time < 0 || !steps.isFinite() || steps < 0 || cadence !in 40..300) return null
            return SensorFrame(time, steps, cadence)
        }
    }
}

/** One detector pulse per crossed step. Never replay history on registration or resume. */
internal class StepClock {
    private var previous: Long? = null
    private var offset = 0L
    private var lastCounter = 0L

    fun observeHardware(count: Long) {
        lastCounter = count
    }

    fun stop() { previous = null }

    data class Tick(val counter: Long, val pulses: Int)

    fun sample(position: Double): Tick? {
        val current = position.toLong()
        val old = previous
        if (old == null || current + 1 < old) {
            offset = (lastCounter - current).coerceAtLeast(0)
            previous = current
            lastCounter = current + offset
            return Tick(lastCounter, 0)
        }
        // A fresh publication can lag our prediction slightly.
        if (current <= old) return null
        previous = current
        lastCounter = current + offset
        return Tick(lastCounter, (current - old).coerceAtMost(25).toInt())
    }
}
