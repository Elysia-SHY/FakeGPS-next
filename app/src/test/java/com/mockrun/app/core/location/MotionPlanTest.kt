package com.mockrun.app.core.location

import org.junit.Assert.*
import org.junit.Test

class MotionPlanTest {
    @Test fun preciseIsUnchangedAndVehiclesDoNotFatigue() {
        for (t in listOf(0L, 75_000L, 3_600_000L, Long.MAX_VALUE)) {
            assertEquals(8f, MotionPlan().target(8f, t))
            assertEquals(32f, MotionPlan(PaceMode.NATURAL).target(32f, t))
            assertEquals(120f, MotionPlan(PaceMode.CUSTOM, 12, 25).target(120f, t))
            assertEquals(8f, MotionPlan(PaceMode.CUSTOM, 0, 0).target(8f, t))
        }
    }

    @Test fun customPaceBoundedSmoothAndResumable() {
        val plan = MotionPlan(PaceMode.CUSTOM, 12, 25)
        var last = plan.target(10f, 0L)
        for (second in 1..10800) {
            val now = plan.target(10f, second * 1000L)
            assertTrue(now in 6.3f..10f)
            assertTrue(kotlin.math.abs(now - last) < 0.1f)
            last = now
        }
        assertEquals(last, plan.copy().target(10f, 10800000L))
        assertTrue(last < 8f)
        assertEquals(1f, plan.target(1f, 999999L))
    }

    @Test fun automaticCadenceIsContinuousAndDoesNotOverrideManualModes() {
        val p = MotionPlan(PaceMode.NATURAL)
        assertNull(p.cadence(0f, CadenceMode.AUTO))
        assertNull(p.cadence(8f, CadenceMode.CUSTOM))
        assertNull(p.cadence(8f, CadenceMode.RUN))
        assertNull(MotionPlan().cadence(8f, CadenceMode.AUTO))
        assertEquals(160, p.cadence(8f, CadenceMode.AUTO))
        val values = (2..250).map { p.cadence(it / 10f, CadenceMode.AUTO)!! }
        assertTrue(values.zipWithNext().all { (a,b) -> b - a in 0..2 })
    }
}
