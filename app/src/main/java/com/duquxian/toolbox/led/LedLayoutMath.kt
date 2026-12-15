package com.duquxian.toolbox.led

import kotlin.math.min

object LedLayoutMath {
    fun fitToWidth(
        desiredSize: Float,
        availableColumns: Int,
        widestTextAtProbe: Float,
        probeSize: Float,
    ): Float {
        if (desiredSize <= 0f) return 0f
        if (availableColumns <= 0 || widestTextAtProbe <= 0f || probeSize <= 0f) return desiredSize
        return min(desiredSize, availableColumns * probeSize / widestTextAtProbe)
    }

    fun fitHeightForLines(
        desiredSize: Float,
        rows: Int,
        budgetRatio: Float,
        lineCount: Int,
        metricHeightRatio: Float,
        lineGapRatio: Float,
    ): Float {
        if (desiredSize <= 0f) return 0f
        if (rows <= 0 || lineCount <= 0 || metricHeightRatio <= 0f) return desiredSize
        val heightPerTextSize = lineCount * metricHeightRatio + maxOf(0, lineCount - 1) * lineGapRatio
        if (heightPerTextSize <= 0f) return desiredSize
        return min(desiredSize, rows * budgetRatio / heightPerTextSize)
    }
}
