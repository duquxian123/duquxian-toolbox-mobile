package com.duquxian.toolbox.led

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedAppearanceTest {
    @Test
    fun defaultsKeepCurrentLookAndDynamicMotion() {
        val config = LedDisplayConfig()

        assertEquals(LedMotion.SCROLL, config.motion)
        assertEquals(LedSpeed.STANDARD, config.speed)
        assertEquals(LedDensity.STANDARD, config.density)
        assertEquals(LedInkColor.RED, config.color)
        assertEquals(false, config.borderEnabled)
    }

    @Test
    fun speedAndDensityPresetsExposeChosenPercentages() {
        assertEquals(listOf(50, 75, 100, 150, 200), LedSpeed.entries.map { it.percent })
        assertEquals(listOf(60, 80, 100, 125, 150), LedDensity.entries.map { it.percent })
        assertEquals(0.5f, LedSpeed.VERY_SLOW.multiplier, 0f)
        assertEquals(2f, LedSpeed.VERY_FAST.multiplier, 0f)
        assertEquals(0.6f, LedDensity.VERY_SPARSE.multiplier, 0f)
        assertEquals(1.5f, LedDensity.VERY_DENSE.multiplier, 0f)
    }

    @Test
    fun paletteContainsEightDistinctPrintColors() {
        val rgbValues = LedInkColor.entries.map { it.rgb and 0xFFFFFF }

        assertEquals(8, rgbValues.distinct().size)
        assertEquals(0xFFFF2D28.toInt(), LedInkColor.RED.rgb)
        assertEquals(0xFFFFF5F7FF.toInt(), LedInkColor.WHITE.rgb)
    }

    @Test
    fun storageValuesFallBackToDefaults() {
        assertEquals(LedMotion.STATIC, LedMotion.fromStorage(LedMotion.STATIC.name))
        assertEquals(LedMotion.SCROLL, LedMotion.fromStorage("missing"))
        assertEquals(LedSpeed.FAST, LedSpeed.fromStorage("FAST"))
        assertEquals(LedSpeed.STANDARD, LedSpeed.fromStorage(null))
        assertEquals(LedDensity.DENSE, LedDensity.fromStorage("DENSE"))
        assertEquals(LedDensity.STANDARD, LedDensity.fromStorage("unknown"))
        assertEquals(LedInkColor.CYAN, LedInkColor.fromStorage("CYAN"))
        assertEquals(LedInkColor.RED, LedInkColor.fromStorage("unknown"))
    }

    @Test
    fun redLedColorsAreDerivedFromItsBaseColor() {
        val colors = LedColorRendering.colorsFor(LedInkColor.RED.rgb)

        assertEquals(0xFFFF2D28.toInt(), colors.bodyArgb)
        assertEquals(0x30FF2D28, colors.glowArgb)
        assertEquals(0xFFFFBCBA.toInt(), colors.coreArgb)
        assertEquals(0xFF1A0808.toInt(), colors.dimArgb)
    }

    @Test
    fun everyPaletteColorHasABrighterCoreAndDimBaseDots() {
        LedInkColor.entries.forEach { color ->
            val rendered = LedColorRendering.colorsFor(color.rgb)
            val bodyRed = (rendered.bodyArgb shr 16) and 0xFF
            val coreRed = (rendered.coreArgb shr 16) and 0xFF
            val bodyGreen = (rendered.bodyArgb shr 8) and 0xFF
            val coreGreen = (rendered.coreArgb shr 8) and 0xFF
            val bodyBlue = rendered.bodyArgb and 0xFF
            val coreBlue = rendered.coreArgb and 0xFF
            val dimRed = (rendered.dimArgb shr 16) and 0xFF
            val dimGreen = (rendered.dimArgb shr 8) and 0xFF
            val dimBlue = rendered.dimArgb and 0xFF

            assertTrue(coreRed >= bodyRed && coreGreen >= bodyGreen && coreBlue >= bodyBlue)
            assertTrue(dimRed <= bodyRed && dimGreen <= bodyGreen && dimBlue <= bodyBlue)
            assertEquals(48, rendered.glowArgb ushr 24)
            assertEquals(255, rendered.bodyArgb ushr 24)
        }
    }
}
