package com.duquxian.toolbox.led

import kotlin.math.ceil
import kotlin.math.floor

object LedScrollMath {
    fun shiftPx(elapsedMillis: Long, speedPxPerSecond: Float, periodPx: Float): Float {
        if (elapsedMillis <= 0L || speedPxPerSecond <= 0f || periodPx <= 0f) {
            return 0f
        }
        val distance = elapsedMillis / 1000f * speedPxPerSecond
        return distance % periodPx
    }

    fun copyRange(viewportWidthPx: Float, shiftPx: Float, periodPx: Float): IntRange {
        if (viewportWidthPx <= 0f || periodPx <= 0f) {
            return IntRange.EMPTY
        }
        val firstCopyLeft = viewportWidthPx - shiftPx
        val first = floor(-firstCopyLeft / periodPx).toInt()
        val last = ceil((viewportWidthPx - firstCopyLeft) / periodPx).toInt() - 1
        return first..last
    }
}
