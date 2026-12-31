package com.mockrun.app.serviceqa

import com.mockrun.app.core.location.*
import org.junit.Assert.*
import org.junit.Test

class RecoveryPolicyTest {
    @Test fun localFailureNeedsConsecutiveEvidence() {
        val p = RecoveryPolicy()
        repeat(2) { assertNull(p.position(OutputStatus.FAILED)) }
        assertNull(p.position(OutputStatus.UNKNOWN))
        repeat(2) { assertNull(p.position(OutputStatus.FAILED)) }
        assertEquals(RouteIssue.POSITION, p.position(OutputStatus.FAILED))
        assertNull(p.position(OutputStatus.WRITTEN))
        assertEquals(RouteIssue.ACCESS, p.position(OutputStatus.DENIED))
    }

    @Test fun staleSensorResultsIgnoredAndReportBounded() {
        val old = RouteHealth.generation
        RouteHealth.reset()
        RouteHealth.sensor(old, false)
        assertEquals(0, RouteHealth.stepFailures)
        val policy = RecoveryPolicy()
        repeat(2) { assertFalse(policy.degraded(true, false, 0)) }
        assertTrue(policy.degraded(true, false, 0))
        assertFalse(policy.degraded(false, false, 4))
        assertTrue(policy.degraded(true, true, 3))
        repeat(20) { RouteHealth.event(RouteIssue.STEPS) }
        val q = RouteHealth.quality.value
        assertEquals(16, q.events.size)
        assertTrue(q.report().contains("接收情况未知"))
    }
}
