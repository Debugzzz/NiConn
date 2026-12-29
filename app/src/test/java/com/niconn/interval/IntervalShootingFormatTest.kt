package com.niconn.interval

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntervalShootingFormatTest {
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val gmt8: TimeZone = TimeZone.getTimeZone("GMT+8")

    // ---------------- formatClockMs ----------------

    @Test
    fun `formatClockMs shows MM SS under one hour and HH MM SS above`() {
        assertEquals("00:00", IntervalShootingFormat.formatClockMs(0L))
        assertEquals("00:59", IntervalShootingFormat.formatClockMs(59_999L))
        assertEquals("01:00", IntervalShootingFormat.formatClockMs(60_000L))
        assertEquals("59:59", IntervalShootingFormat.formatClockMs(3_599_999L))
        assertEquals("01:00:00", IntervalShootingFormat.formatClockMs(3_600_000L))
        assertEquals("01:01:01", IntervalShootingFormat.formatClockMs(3_661_000L))
    }

    @Test
    fun `formatClockMs supports alwaysHours roundUp and negative input`() {
        assertEquals("00:01:05", IntervalShootingFormat.formatClockMs(65_000L, alwaysHours = true))
        assertEquals("01:01", IntervalShootingFormat.formatClockMs(61_001L))
        assertEquals("01:02", IntervalShootingFormat.formatClockMs(61_001L, roundUp = true))
        assertEquals("00:00", IntervalShootingFormat.formatClockMs(0L, roundUp = true))
        assertEquals("00:00", IntervalShootingFormat.formatClockMs(-5_000L))
    }

    // ---------------- formatDurationSec / formatDurationOrDash ----------------

    @Test
    fun `formatDurationSec always shows hours minutes and seconds`() {
        assertEquals("00:00:00", IntervalShootingFormat.formatDurationSec(0L))
        assertEquals("00:01:05", IntervalShootingFormat.formatDurationSec(65L))
        assertEquals("01:01:01", IntervalShootingFormat.formatDurationSec(3_661L))
        assertEquals("00:00:00", IntervalShootingFormat.formatDurationSec(-3L))
    }

    @Test
    fun `formatDurationOrDash returns dash only when duration unknown`() {
        assertEquals("--:--", IntervalShootingFormat.formatDurationOrDash(0L))
        assertEquals("--:--", IntervalShootingFormat.formatDurationOrDash(-10L))
        assertEquals("00:00:05", IntervalShootingFormat.formatDurationOrDash(5L))
        assertEquals("00:10:00", IntervalShootingFormat.formatDurationOrDash(600L))
    }

    // ---------------- formatClockOfDay / estimateEndClock ----------------

    @Test
    fun `formatClockOfDay formats local hour and minute in given time zone`() {
        // 2023-11-14T22:13:20Z
        val wall = 1_700_000_000_000L
        assertEquals("22:13", IntervalShootingFormat.formatClockOfDay(wall, utc))
        assertEquals("06:13", IntervalShootingFormat.formatClockOfDay(wall, gmt8))
        assertEquals("00:00", IntervalShootingFormat.formatClockOfDay(30_000L, utc))
    }

    @Test
    fun `estimateEndClock adds elapsed and remaining to start wall time`() {
        val start = 1_700_000_000_000L // 22:13:20 UTC
        val elapsed = 10L * 60L * 1000L
        val remaining = 20L * 60L * 1000L
        assertEquals(
            "22:43",
            IntervalShootingFormat.estimateEndClock(start, elapsed, remaining, utc),
        )
        assertEquals(
            "06:43",
            IntervalShootingFormat.estimateEndClock(start, elapsed, remaining, gmt8),
        )
    }

    @Test
    fun `estimateEndClock returns null without start time and clamps negative offsets`() {
        assertNull(IntervalShootingFormat.estimateEndClock(0L, 60_000L, 60_000L, utc))
        assertNull(IntervalShootingFormat.estimateEndClock(-1L, 60_000L, 60_000L, utc))
        // 22:13:20 UTC + 0 + 0
        assertEquals(
            "22:13",
            IntervalShootingFormat.estimateEndClock(
                startedAtWallMs = 1_700_000_000_000L,
                elapsedMs = -5_000L,
                remainingMs = -1_000L,
                timeZone = utc,
            ),
        )
    }

    // ---------------- progressFraction ----------------

    @Test
    fun `progressFraction prefers remaining time and clamps to zero through one`() {
        assertEquals(
            0.75f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = 25_000L,
                shotsTaken = 0,
                totalShots = 100,
            ),
            1e-4f,
        )
        assertEquals(
            0f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = 120_000L,
                shotsTaken = 0,
                totalShots = 0,
            ),
            1e-4f,
        )
        assertEquals(
            1f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = -500L,
                shotsTaken = 0,
                totalShots = 0,
            ),
            1e-4f,
        )
        assertEquals(
            1f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = 0L,
                shotsTaken = 0,
                totalShots = 0,
            ),
            1e-4f,
        )
    }

    @Test
    fun `progressFraction time-based value wins over shots and falls back when time missing`() {
        assertEquals(
            0.25f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = 75_000L,
                shotsTaken = 90,
                totalShots = 100,
            ),
            1e-4f,
        )
        assertEquals(
            0.25f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = null,
                shotsTaken = 25,
                totalShots = 100,
            ),
            1e-4f,
        )
        assertEquals(
            0.3f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 0L,
                remainingMs = 50_000L,
                shotsTaken = 30,
                totalShots = 100,
            ),
            1e-4f,
        )
        assertEquals(
            1f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 0L,
                remainingMs = null,
                shotsTaken = 120,
                totalShots = 100,
            ),
            1e-4f,
        )
        assertEquals(
            0f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 0L,
                remainingMs = null,
                shotsTaken = 0,
                totalShots = 0,
            ),
            1e-4f,
        )
    }

    @Test
    fun `progressFraction completed is always one`() {
        assertEquals(
            1f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 100L,
                remainingMs = 90_000L,
                shotsTaken = 1,
                totalShots = 100,
                completed = true,
            ),
            1e-4f,
        )
        assertEquals(
            1f,
            IntervalShootingFormat.progressFraction(
                totalTimeSec = 0L,
                remainingMs = null,
                shotsTaken = 0,
                totalShots = 0,
                completed = true,
            ),
            1e-4f,
        )
    }
}
