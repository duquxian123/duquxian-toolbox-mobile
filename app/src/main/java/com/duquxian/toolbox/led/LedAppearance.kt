package com.duquxian.toolbox.led

import kotlin.math.max
import kotlin.math.roundToInt

enum class LedMotion {
    SCROLL,
    STATIC,
    ;

    companion object {
        fun fromStorage(value: String?, fallback: LedMotion = SCROLL): LedMotion {
            return entries.firstOrNull { it.name == value } ?: fallback
        }
    }
}

enum class LedSpeed(val multiplier: Float) {
    VERY_SLOW(0.5f),
    SLOW(0.75f),
    STANDARD(1f),
    FAST(1.5f),
    VERY_FAST(2f),
    ;

    val percent: Int get() = (multiplier * 100f).roundToInt()

    companion object {
        fun fromStorage(value: String?, fallback: LedSpeed = STANDARD): LedSpeed {
            return entries.firstOrNull { it.name == value } ?: fallback
        }
    }
}

enum class LedDensity(val multiplier: Float) {
    VERY_SPARSE(0.6f),
    SPARSE(0.8f),
    STANDARD(1f),
    DENSE(1.25f),
    VERY_DENSE(1.5f),
    ;

    val percent: Int get() = (multiplier * 100f).roundToInt()

    companion object {
        fun fromStorage(value: String?, fallback: LedDensity = STANDARD): LedDensity {
            return entries.firstOrNull { it.name == value } ?: fallback
        }
    }
}

enum class LedInkColor(val rgb: Int) {
    RED(0xFFFF2D28.toInt()),
    ORANGE(0xFFFF7A1A.toInt()),
    AMBER(0xFFFFB000.toInt()),
    GREEN(0xFF2DE36B.toInt()),
    CYAN(0xFF22D3EE.toInt()),
    BLUE(0xFF3D8BFF.toInt()),
    PURPLE(0xFFA855F7.toInt()),
    WHITE(0xFFF5F7FF.toInt()),
    ;

    companion object {
        fun fromStorage(value: String?, fallback: LedInkColor = RED): LedInkColor {
            return entries.firstOrNull { it.name == value } ?: fallback
        }
    }
}

data class LedDisplayConfig(
    val motion: LedMotion = LedMotion.SCROLL,
    val speed: LedSpeed = LedSpeed.STANDARD,
    val density: LedDensity = LedDensity.STANDARD,
    val color: LedInkColor = LedInkColor.RED,
    val borderEnabled: Boolean = false,
)

data class LedRenderedColors(
    val bodyArgb: Int,
    val glowArgb: Int,
    val coreArgb: Int,
    val dimArgb: Int,
)

object LedColorRendering {
    private const val GLOW_ALPHA = 48
    private const val CORE_WHITE_MIX = 0.68f
    private const val DIM_SCALE = 0.10f
    private const val MIN_DIM_CHANNEL = 8

    fun colorsFor(rgb: Int): LedRenderedColors {
        val red = (rgb shr 16) and 0xFF
        val green = (rgb shr 8) and 0xFF
        val blue = rgb and 0xFF
        return LedRenderedColors(
            bodyArgb = argb(0xFF, red, green, blue),
            glowArgb = argb(GLOW_ALPHA, red, green, blue),
            coreArgb = argb(
                0xFF,
                mixWithWhite(red),
                mixWithWhite(green),
                mixWithWhite(blue),
            ),
            dimArgb = argb(0xFF, dim(red), dim(green), dim(blue)),
        )
    }

    private fun mixWithWhite(channel: Int): Int {
        return (channel + (255 - channel) * CORE_WHITE_MIX).roundToInt()
    }

    private fun dim(channel: Int): Int {
        return minOf(channel, max(MIN_DIM_CHANNEL, (channel * DIM_SCALE).roundToInt()))
    }

    private fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int {
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }
}
