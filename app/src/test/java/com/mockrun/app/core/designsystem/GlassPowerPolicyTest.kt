package com.mockrun.app.core.designsystem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassPowerPolicyTest {
    @Test fun powerSaverIsOptInAndReversible() {
        assertTrue(shouldRenderGlass(true, true, false, true))
        assertTrue(shouldRenderGlass(true, true, true, false))
        assertFalse(shouldRenderGlass(true, true, true, true))
        assertTrue(shouldRenderGlass(true, true, true, false))
    }

    @Test fun systemCannotOverrideUnsupportedDeviceOrExplicitSolidMode() {
        for (follow in listOf(true, false)) {
            for (active in listOf(true, false)) {
                assertFalse(shouldRenderGlass(false, true, follow, active))
                assertFalse(shouldRenderGlass(true, false, follow, active))
            }
        }
    }
}
