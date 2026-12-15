package com.mockrun.app.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class AccentContrastTest {
    @Test fun matchingBackgroundIsAdjustedInBothThemes() {
        val lightSurfaces = listOf(Color.White, Color(0xFFE8E9EA))
        val darkSurfaces = listOf(Color.Black, Color(0xFF38383A))
        val lightAccent = accessibleAccent(Color.White.toArgb(), Color(0xFF141416), lightSurfaces)
        val darkAccent = accessibleAccent(Color.Black.toArgb(), Color(0xFFF4F4F5), darkSurfaces)

        assertTrue(lightSurfaces.all { ColorUtils.calculateContrast(lightAccent.toArgb(), it.toArgb()) >= 4.5 })
        assertTrue(darkSurfaces.all { ColorUtils.calculateContrast(darkAccent.toArgb(), it.toArgb()) >= 4.5 })
    }

    @Test fun contrastingAccentIsNotRecolored() {
        val seed = Color(0xFF004994)
        assertEquals(seed, accessibleAccent(seed.toArgb(), Color.Black, listOf(Color.White)))
    }
}
