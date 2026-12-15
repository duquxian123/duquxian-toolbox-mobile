package com.duquxian.toolbox.led

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedDisplayFormatterTest {
    private val now = LocalDateTime.of(2026, 12, 15, 9, 5, 7)

    @Test
    fun normalizeMessageCollapsesWhitespace() {
        assertEquals("你好 LED 世界", LedDisplayFormatter.normalizeMessage("  你好\n\tLED\u3000  世界  "))
        assertEquals("", LedDisplayFormatter.normalizeMessage(" \n\t "))
    }

    @Test
    fun messageUsesNormalizedSingleScrollingLine() {
        val frame = LedDisplayFormatter.frame(LedMode.MESSAGE, "  欢迎\n来到  工具箱 ", now)

        assertEquals(listOf("欢迎 来到 工具箱"), frame.lines)
        assertTrue(frame.scrolling)
    }

    @Test
    fun timeTracksProvidedClockWithoutScrolling() {
        val frame = LedDisplayFormatter.frame(LedMode.TIME, "ignored", now)

        assertEquals(listOf("09:05:07"), frame.lines)
        assertFalse(frame.scrolling)
    }

    @Test
    fun dateTimeShowsDateAboveTime() {
        val frame = LedDisplayFormatter.frame(LedMode.DATE_TIME, "ignored", now)

        assertEquals(listOf("2026-12-15", "09:05:07"), frame.lines)
        assertFalse(frame.scrolling)
    }
}
