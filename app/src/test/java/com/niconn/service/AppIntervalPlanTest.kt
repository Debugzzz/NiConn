package com.niconn.service

import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIntervalPlanTest {
    @Test
    fun `config defaults and derived durations`() {
        val defaults = AppIntervalConfig()
        assertEquals(5, defaults.intervalSec)
        assertEquals(720, defaults.totalShots)
        assertTrue(defaults.preFocus)
        assertTrue(defaults.guardEnabled)
        assertTrue(defaults.beepEnabled)
        assertEquals(5_000L, defaults.intervalMs)
        assertEquals(3_600L, defaults.shootingDurationSec)

        val custom = AppIntervalConfig(
            intervalSec = 3,
            totalShots = 50,
            preFocus = false,
            guardEnabled = false,
            beepEnabled = false,
        )
        assertEquals(3_000L, custom.intervalMs)
        assertEquals(150L, custom.shootingDurationSec)
        assertEquals(0L, AppIntervalConfig(intervalSec = 0, totalShots = 50).intervalMs)
    }

    @Test
    fun `plan constants and option lists`() {
        assertEquals(30L * 1024 * 1024, AppIntervalPlan.ESTIMATED_BYTES_PER_SHOT)
        assertEquals(
            listOf(1, 2, 3, 5, 10, 15, 30, 60, 120, 300, 600),
            AppIntervalPlan.intervalOptionsSec,
        )
        assertEquals(
            listOf(10, 20, 30, 50, 100, 150, 200, 300, 500, 720, 1000, 1500, 2000, 3000, 5000),
            AppIntervalPlan.shotPresets,
        )
        val minutes = listOf(10L, 15L, 20L, 30L, 45L, 60L, 90L, 120L, 180L, 240L, 360L, 480L, 720L, 1440L)
        assertEquals(minutes.map { it * 60L }, AppIntervalPlan.durationPresetsSec)
        assertEquals(AppIntervalPlan.durationPresetsSec.sorted(), AppIntervalPlan.durationPresetsSec)
    }

    @Test
    fun `shootingDurationSec multiplies shots and interval and clamps negatives`() {
        assertEquals(3_600L, AppIntervalPlan.shootingDurationSec(720, 5))
        assertEquals(3_600L, AppIntervalPlan.shootingDurationSec(1, 3600))
        assertEquals(0L, AppIntervalPlan.shootingDurationSec(0, 5))
        assertEquals(0L, AppIntervalPlan.shootingDurationSec(10, 0))
        assertEquals(0L, AppIntervalPlan.shootingDurationSec(-3, 5))
        assertEquals(0L, AppIntervalPlan.shootingDurationSec(5, -2))
    }

    @Test
    fun `shotsForDurationSec rounds and clamps to valid range`() {
        assertEquals(720, AppIntervalPlan.shotsForDurationSec(3_600L, 5))
        assertEquals(120, AppIntervalPlan.shotsForDurationSec(600L, 5))
        assertEquals(1, AppIntervalPlan.shotsForDurationSec(7L, 5))
        assertEquals(2, AppIntervalPlan.shotsForDurationSec(8L, 5))
        assertEquals(3, AppIntervalPlan.shotsForDurationSec(5L, 2))
        assertEquals(AppIntervalPlan.MIN_SHOTS, AppIntervalPlan.shotsForDurationSec(1L, 10))
        assertEquals(AppIntervalPlan.MIN_SHOTS, AppIntervalPlan.shotsForDurationSec(0L, 5))
        assertEquals(AppIntervalPlan.MIN_SHOTS, AppIntervalPlan.shotsForDurationSec(-100L, 5))
        assertEquals(
            AppIntervalPlan.MAX_SHOTS,
            AppIntervalPlan.shotsForDurationSec(10_000_000L, 1),
        )
        // intervalSec 非法时按 1 秒兜底。
        assertEquals(100, AppIntervalPlan.shotsForDurationSec(100L, 0))
    }

    @Test
    fun `nearestDurationPresetSec picks closest and prefers smaller on tie`() {
        assertEquals(600L, AppIntervalPlan.nearestDurationPresetSec(600L))
        assertEquals(900L, AppIntervalPlan.nearestDurationPresetSec(901L))
        assertEquals(600L, AppIntervalPlan.nearestDurationPresetSec(750L))
        assertEquals(1_200L, AppIntervalPlan.nearestDurationPresetSec(1_300L))
        assertEquals(86_400L, AppIntervalPlan.nearestDurationPresetSec(90_000L))
        assertEquals(600L, AppIntervalPlan.nearestDurationPresetSec(-5L))
    }

    @Test
    fun `shotWheelValues merges presets with custom current value`() {
        assertEquals(AppIntervalPlan.shotPresets, AppIntervalPlan.shotWheelValues(720))
        val custom = AppIntervalPlan.shotWheelValues(137)
        assertEquals(AppIntervalPlan.shotPresets.size + 1, custom.size)
        assertTrue(137 in custom)
        assertEquals(custom.sorted(), custom)
        assertEquals(custom.distinct(), custom)
        assertTrue(custom.indexOf(100) < custom.indexOf(137))
        assertTrue(custom.indexOf(137) < custom.indexOf(150))
    }

    @Test
    fun `progress fraction and percent are clamped`() {
        assertEquals(0f, AppIntervalPlan.progressFraction(0, 100), 0f)
        assertEquals(0.5f, AppIntervalPlan.progressFraction(50, 100), 0f)
        assertEquals(1f, AppIntervalPlan.progressFraction(100, 100), 0f)
        assertEquals(1f, AppIntervalPlan.progressFraction(150, 100), 0f)
        assertEquals(0f, AppIntervalPlan.progressFraction(-5, 100), 0f)
        assertEquals(0f, AppIntervalPlan.progressFraction(10, 0), 0f)

        assertEquals(0, AppIntervalPlan.percent(0, 100))
        assertEquals(33, AppIntervalPlan.percent(1, 3))
        assertEquals(67, AppIntervalPlan.percent(2, 3))
        assertEquals(50, AppIntervalPlan.percent(1, 2))
        assertEquals(100, AppIntervalPlan.percent(150, 100))
        assertEquals(0, AppIntervalPlan.percent(50, 0))
    }

    @Test
    fun `countdownFraction is remaining interval fraction clamped`() {
        assertEquals(0.5f, AppIntervalPlan.countdownFraction(5_000L, 10_000L), 1e-6f)
        assertEquals(1f, AppIntervalPlan.countdownFraction(10_000L, 10_000L), 0f)
        assertEquals(1f, AppIntervalPlan.countdownFraction(15_000L, 10_000L), 0f)
        assertEquals(0f, AppIntervalPlan.countdownFraction(0L, 10_000L), 0f)
        assertEquals(0f, AppIntervalPlan.countdownFraction(-100L, 10_000L), 0f)
        assertEquals(0f, AppIntervalPlan.countdownFraction(1_000L, 0L), 0f)
        assertEquals(0f, AppIntervalPlan.countdownFraction(1_000L, -5L), 0f)
    }

    @Test
    fun `estimateBytes and formatBytes`() {
        assertEquals(0L, AppIntervalPlan.estimateBytes(0))
        assertEquals(0L, AppIntervalPlan.estimateBytes(-3))
        assertEquals(30L * 1024 * 1024, AppIntervalPlan.estimateBytes(1))
        assertEquals(300L * 1024 * 1024, AppIntervalPlan.estimateBytes(10))

        assertEquals("0 MB", AppIntervalPlan.formatBytes(0L))
        assertEquals("0 MB", AppIntervalPlan.formatBytes(-1L))
        assertEquals("30 MB", AppIntervalPlan.formatBytes(30L * 1024 * 1024))
        assertEquals("512 MB", AppIntervalPlan.formatBytes(512L * 1024 * 1024))
        assertEquals("1.0 GB", AppIntervalPlan.formatBytes(1024L * 1024 * 1024))
        assertEquals("1.5 GB", AppIntervalPlan.formatBytes(1536L * 1024 * 1024))
        assertEquals("2.5 GB", AppIntervalPlan.formatBytes(2560L * 1024 * 1024))
    }

    @Test
    fun `intervalShort zh and en`() {
        assertEquals("5 秒", AppIntervalPlan.intervalShort(5, english = false))
        assertEquals("2 分", AppIntervalPlan.intervalShort(120, english = false))
        assertEquals("1 分 30 秒", AppIntervalPlan.intervalShort(90, english = false))
        assertEquals("1 小时", AppIntervalPlan.intervalShort(3600, english = false))
        assertEquals("1 小时 1 分 1 秒", AppIntervalPlan.intervalShort(3661, english = false))
        assertEquals("0 秒", AppIntervalPlan.intervalShort(0, english = false))
        assertEquals("0 秒", AppIntervalPlan.intervalShort(-5, english = false))

        assertEquals("5s", AppIntervalPlan.intervalShort(5, english = true))
        assertEquals("2m", AppIntervalPlan.intervalShort(120, english = true))
        assertEquals("1m 30s", AppIntervalPlan.intervalShort(90, english = true))
        assertEquals("10m", AppIntervalPlan.intervalShort(600, english = true))
        assertEquals("1h", AppIntervalPlan.intervalShort(3600, english = true))
        assertEquals("1h 1m 1s", AppIntervalPlan.intervalShort(3661, english = true))
        assertEquals("0s", AppIntervalPlan.intervalShort(0, english = true))
    }

    @Test
    fun `intervalCompact uses compact english units`() {
        assertEquals("5s", AppIntervalPlan.intervalCompact(5))
        assertEquals("2m", AppIntervalPlan.intervalCompact(120))
        assertEquals("1m 30s", AppIntervalPlan.intervalCompact(90))
        assertEquals("1h", AppIntervalPlan.intervalCompact(3600))
    }

    @Test
    fun `formatClockMs handles hours roundUp and negative values`() {
        assertEquals("00:00", AppIntervalPlan.formatClockMs(0L))
        assertEquals("00:01", AppIntervalPlan.formatClockMs(1_001L))
        assertEquals("00:59", AppIntervalPlan.formatClockMs(59_999L))
        assertEquals("01:00", AppIntervalPlan.formatClockMs(60_000L))
        assertEquals("59:59", AppIntervalPlan.formatClockMs(3_599_999L))
        assertEquals("01:00:00", AppIntervalPlan.formatClockMs(3_600_000L))
        assertEquals("01:01:01", AppIntervalPlan.formatClockMs(3_661_000L))
        assertEquals("00:01:05", AppIntervalPlan.formatClockMs(65_000L, alwaysHours = true))
        assertEquals("01:01", AppIntervalPlan.formatClockMs(61_001L))
        assertEquals("01:02", AppIntervalPlan.formatClockMs(61_001L, roundUp = true))
        assertEquals("01:01", AppIntervalPlan.formatClockMs(61_000L, roundUp = true))
        assertEquals("00:00", AppIntervalPlan.formatClockMs(0L, roundUp = true))
        assertEquals("01:00:00", AppIntervalPlan.formatClockMs(3_599_001L, roundUp = true))
        assertEquals("00:00", AppIntervalPlan.formatClockMs(-5_000L))
        assertEquals("00:00:00", AppIntervalPlan.formatClockMs(-5_000L, alwaysHours = true))
    }

    @Test
    fun `formatClockOfDay and formatEndClock use local time and clamp negative duration`() {
        val wall = 1_700_000_000_000L
        assertEquals(expectedClockOfDay(wall), AppIntervalPlan.formatClockOfDay(wall))

        val ninetyMinutes = 90L * 60L * 1000L
        assertEquals(
            expectedClockOfDay(wall + ninetyMinutes),
            AppIntervalPlan.formatEndClock(wall, ninetyMinutes),
        )
        assertEquals(
            expectedClockOfDay(wall),
            AppIntervalPlan.formatEndClock(wall, -60_000L),
        )
    }

    @Test
    fun `formatCountdown prints one decimal seconds`() {
        assertEquals("0.0", AppIntervalPlan.formatCountdown(0L))
        assertEquals("0.0", AppIntervalPlan.formatCountdown(-500L))
        assertEquals("0.5", AppIntervalPlan.formatCountdown(500L))
        assertEquals("1.0", AppIntervalPlan.formatCountdown(1_000L))
        assertEquals("12.3", AppIntervalPlan.formatCountdown(12_340L))
        assertEquals("60.0", AppIntervalPlan.formatCountdown(60_000L))
    }

    @Test
    fun `shotsLabel zh and en`() {
        assertEquals("720 张", AppIntervalPlan.shotsLabel(720, english = false))
        assertEquals("1 张", AppIntervalPlan.shotsLabel(1, english = false))
        assertEquals("0 张", AppIntervalPlan.shotsLabel(-2, english = false))
        assertEquals("720 shots", AppIntervalPlan.shotsLabel(720, english = true))
        assertEquals("1 shot", AppIntervalPlan.shotsLabel(1, english = true))
        assertEquals("0 shots", AppIntervalPlan.shotsLabel(0, english = true))
    }

    @Test
    fun `durationPresetLabel zh and en`() {
        assertEquals("10 分钟", AppIntervalPlan.durationPresetLabel(600L, english = false))
        assertEquals("30 分钟", AppIntervalPlan.durationPresetLabel(1_800L, english = false))
        assertEquals("90 分钟", AppIntervalPlan.durationPresetLabel(5_400L, english = false))
        assertEquals("1 小时", AppIntervalPlan.durationPresetLabel(3_600L, english = false))
        assertEquals("2 小时", AppIntervalPlan.durationPresetLabel(7_200L, english = false))
        assertEquals("24 小时", AppIntervalPlan.durationPresetLabel(86_400L, english = false))
        assertEquals("45 秒", AppIntervalPlan.durationPresetLabel(45L, english = false))

        assertEquals("10m", AppIntervalPlan.durationPresetLabel(600L, english = true))
        assertEquals("30m", AppIntervalPlan.durationPresetLabel(1_800L, english = true))
        assertEquals("90m", AppIntervalPlan.durationPresetLabel(5_400L, english = true))
        assertEquals("1h", AppIntervalPlan.durationPresetLabel(3_600L, english = true))
        assertEquals("2h", AppIntervalPlan.durationPresetLabel(7_200L, english = true))
        assertEquals("24h", AppIntervalPlan.durationPresetLabel(86_400L, english = true))
        assertEquals("45s", AppIntervalPlan.durationPresetLabel(45L, english = true))
    }

    @Test
    fun `config clip duration and fps calculations`() {
        val defaults = AppIntervalConfig()
        assertEquals(30, defaults.fps)
        assertEquals(24.0, defaults.clipDurationSec, 0.0001)
        assertEquals(listOf(24, 30, 60), AppIntervalPlan.fpsOptions)
        assertEquals(30.0, AppIntervalPlan.clipDurationSec(720, 24), 0.0001)
        assertEquals(12.0, AppIntervalPlan.clipDurationSec(720, 60), 0.0001)
        assertEquals(0.0, AppIntervalPlan.clipDurationSec(-5, 30), 0.0001)
        assertEquals(0.0, AppIntervalPlan.clipDurationSec(720, 0), 0.0001)
        assertEquals(720.0, AppIntervalConfig(totalShots = 720, fps = 1).clipDurationSec, 0.0001)
    }

    @Test
    fun `format clip duration zh and en`() {
        assertEquals("24.0 秒", AppIntervalPlan.formatClipDuration(24.0, english = false))
        assertEquals("24.0s", AppIntervalPlan.formatClipDuration(24.0, english = true))
        assertEquals("0.0 秒", AppIntervalPlan.formatClipDuration(-1.0, english = false))
        assertEquals("NaN-safe", "0.0s", AppIntervalPlan.formatClipDuration(Double.NaN, english = true))
        assertEquals("24.0s", AppIntervalPlan.formatClipCompact(24.0))
        assertEquals("0.0s", AppIntervalPlan.formatClipCompact(-3.0))
    }

    private fun expectedClockOfDay(wall: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = wall }
        return String.format(
            Locale.US,
            "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }
}
