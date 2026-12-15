package com.duquxian.toolbox.led

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedScrollMathTest {
    @Test
    fun shiftMovesWithElapsedTimeAndWrapsAtPeriod() {
        assertEquals(0f, LedScrollMath.shiftPx(0L, 100f, 1000f), 0f)
        assertEquals(250f, LedScrollMath.shiftPx(2500L, 100f, 1000f), 0f)
        assertEquals(50f, LedScrollMath.shiftPx(10500L, 100f, 1000f), 0f)
        assertEquals(0f, LedScrollMath.shiftPx(-1L, 100f, 1000f), 0f)
    }

    @Test
    fun copyRangeCoversViewportAsContentEnters() {
        assertEquals(-4..-1, LedScrollMath.copyRange(1000f, 0f, 300f))
        assertEquals(-3..0, LedScrollMath.copyRange(1000f, 100f, 300f))

        val range = LedScrollMath.copyRange(1080f, 137.5f, 420f)
        val firstLeft = 1080f - 137.5f + range.first * 420f
        val lastLeft = 1080f - 137.5f + range.last * 420f
        assertTrue(firstLeft <= 0f)
        assertTrue(firstLeft + 420f > 0f)
        assertTrue(lastLeft < 1080f)
        assertTrue(lastLeft + 420f >= 1080f)
    }
}
