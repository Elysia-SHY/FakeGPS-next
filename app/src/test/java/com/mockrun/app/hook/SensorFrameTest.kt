package com.mockrun.app.hook

import org.junit.Assert.*
import org.junit.Test

class SensorFrameTest {
    @Test fun wireAndTimeout() {
        val data = SensorFrame(12345, 101.25, 165)
        assertEquals(data, SensorFrame.parse(data.encode()))
        assertFalse(data.fresh(12344))
        assertTrue(data.fresh(17345))
        assertFalse(data.fresh(17346))
        for (bad in listOf("", "off", "1,NaN,160", "1,-1,160", "1,2,301", "1,0,0")) {
            assertNull(SensorFrame.parse(bad))
        }
    }

    @Test fun detectorAndCounterAgreeForOneMinute() {
        for (spm in listOf(40, 110, 160, 165, 180, 300)) {
            val clock = StepClock()
            clock.observeHardware(12345)
            val data = SensorFrame(0, 10.0, spm)
            var pulses = 0
            var count = 0L
            for (ms in 0L..60000L step 25) {
                val frame = data.copy(elapsedMs = ms, position = data.positionAt(ms))
                val tick = clock.sample(frame.positionAt(ms)) ?: continue
                pulses += tick.pulses
                count = tick.counter
            }
            assertEquals(spm, pulses)
            assertEquals(12345L + spm, count)
        }
    }

    @Test fun fractionalMotionPauseAndReset() {
        val clock = StepClock()
        assertEquals(0, clock.sample(30.75)!!.pulses)
        assertEquals(1, clock.sample(31.0)!!.pulses)
        assertNull(clock.sample(30.99))
        assertNull(clock.sample(31.2))
        clock.stop()
        assertEquals(0, clock.sample(52.0)!!.pulses)
        assertEquals(StepClock.Tick(52, 0), clock.sample(0.0))
        assertEquals(StepClock.Tick(53, 1), clock.sample(1.0))
    }

    @Test fun accelerationUsesEventTimeWithinOnePublication() {
        val data = SensorFrame(0, 0.0, 180)
        assertTrue(data.linearZ(83) > 1.7f)
        assertTrue(data.linearZ(250) < -1.7f)
        assertEquals(0f, data.linearZ(1000), 0.0001f)
    }
}
