package com.duquxian.toolbox.led

import org.junit.Assert.assertEquals
import org.junit.Test

class LedLayoutMathTest {
    @Test
    fun shortStaticTextKeepsDesiredSize() {
        val size = LedLayoutMath.fitToWidth(
            desiredSize = 44f,
            availableColumns = 100,
            widestTextAtProbe = 150f,
            probeSize = 100f,
        )

        assertEquals(44f, size, 0.001f)
    }

    @Test
    fun longStaticTextShrinksToAvailableColumns() {
        val size = LedLayoutMath.fitToWidth(
            desiredSize = 44f,
            availableColumns = 60,
            widestTextAtProbe = 6000f,
            probeSize = 100f,
        )

        assertEquals(1f, size, 0.001f)
    }

    @Test
    fun veryLongStaticTextCanShrinkBelowOneDotPerGlyph() {
        val size = LedLayoutMath.fitToWidth(
            desiredSize = 44f,
            availableColumns = 96,
            widestTextAtProbe = 12000f,
            probeSize = 100f,
        )

        assertEquals(0.8f, size, 0.001f)
    }

    @Test
    fun multilineClockRespectsVerticalBudget() {
        val size = LedLayoutMath.fitHeightForLines(
            desiredSize = 44f,
            rows = 50,
            budgetRatio = 0.86f,
            lineCount = 2,
            metricHeightRatio = 1.17f,
            lineGapRatio = 0.12f,
        )

        assertEquals(50f * 0.86f / (2f * 1.17f + 0.12f), size, 0.001f)
    }

    @Test
    fun singleLineKeepsDesiredSizeWhenHeightIsAmple() {
        val size = LedLayoutMath.fitHeightForLines(
            desiredSize = 44f,
            rows = 60,
            budgetRatio = 0.86f,
            lineCount = 1,
            metricHeightRatio = 1.17f,
            lineGapRatio = 0.12f,
        )

        assertEquals(44f, size, 0.001f)
    }
}
