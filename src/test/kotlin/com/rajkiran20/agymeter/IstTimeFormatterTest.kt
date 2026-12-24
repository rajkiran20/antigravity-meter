package com.rajkiran20.agymeter

import com.rajkiran20.agymeter.model.IstTimeFormatter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

class IstTimeFormatterTest {

    @Test
    fun `converts UTC timestamp to IST accurately`() {
        val epochMs = Instant.parse("2026-12-24T21:45:00Z").toEpochMilli()
        assertEquals("25 Dec, 03:15 AM IST", IstTimeFormatter.formatResetTime(epochMs))
    }

    @Test
    fun `formats multi-day and sub-day countdowns`() {
        val now = Instant.parse("2026-12-24T10:00:00Z").toEpochMilli()
        val in4h42m = now + (4 * 60 + 42) * 60_000L
        val in3d4h = now + ((3 * 24 + 4) * 60) * 60_000L

        assertEquals("in 4h 42m", IstTimeFormatter.formatCountdown(in4h42m, now))
        assertEquals("in 3d 4h 0m", IstTimeFormatter.formatCountdown(in3d4h, now))
    }
}
