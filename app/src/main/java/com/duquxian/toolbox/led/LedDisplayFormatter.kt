package com.duquxian.toolbox.led

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class LedMode {
    MESSAGE,
    TIME,
    DATE_TIME,
}

data class LedFrame(
    val lines: List<String>,
    val scrolling: Boolean,
)

object LedDisplayFormatter {
    private val collapsibleWhitespace = Regex("[\\s\\p{Z}]+")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    fun normalizeMessage(raw: String): String {
        return raw.replace(collapsibleWhitespace, " ").trim()
    }

    fun frame(
        mode: LedMode,
        message: String,
        now: LocalDateTime = LocalDateTime.now(),
    ): LedFrame {
        return when (mode) {
            LedMode.MESSAGE -> LedFrame(
                lines = normalizeMessage(message).takeIf(String::isNotEmpty)?.let(::listOf).orEmpty(),
                scrolling = true,
            )
            LedMode.TIME -> LedFrame(
                lines = listOf(timeFormatter.format(now)),
                scrolling = false,
            )
            LedMode.DATE_TIME -> LedFrame(
                lines = listOf(dateFormatter.format(now), timeFormatter.format(now)),
                scrolling = false,
            )
        }
    }
}
