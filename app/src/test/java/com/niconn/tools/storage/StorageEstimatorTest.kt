package com.niconn.tools.storage

import com.niconn.tools.storage.StorageEstimator.CaptureFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageEstimatorTest {
    private val mb = StorageEstimator.BYTES_PER_MB
    private val gb = StorageEstimator.BYTES_PER_GB

    // ---------------- 核心示例 ----------------

    @Test
    fun `32gb raw plus jpg 30mb yields 1092 shots and 5460 seconds at 5s interval`() {
        val est = StorageEstimator.estimate(
            format = CaptureFormat.RAW_PLUS_JPG,
            bytesPerShot = 30L * mb,
            capacityBytes = 32L * gb,
            intervalSec = 5,
        )
        assertEquals(1092L, est.shots)
        assertEquals(5460L, est.durationSec)
        assertEquals(1092L * 30L * mb, est.usedBytes)
        assertEquals(8L * mb, est.remainingBytes)
        assertTrue(est.fitsAtLeastOne)
        assertEquals(32760f / 32768f, est.usedFraction, 1e-6f)

        val parts = StorageEstimator.durationParts(est.durationSec)
        assertEquals(1L, parts.hours)
        assertEquals(31, parts.minutes)
        assertEquals(0, parts.seconds)
        assertEquals(5460L, parts.totalSeconds)
    }

    @Test
    fun `format defaults are 30 24 9 mb and switching formats changes shots`() {
        assertEquals(30, CaptureFormat.RAW_PLUS_JPG.defaultShotMb)
        assertEquals(24, CaptureFormat.RAW.defaultShotMb)
        assertEquals(9, CaptureFormat.JPG.defaultShotMb)
        assertEquals(30L * mb, CaptureFormat.RAW_PLUS_JPG.defaultShotBytes)
        assertEquals(24L * mb, CaptureFormat.RAW.defaultShotBytes)
        assertEquals(9L * mb, CaptureFormat.JPG.defaultShotBytes)

        val capacity = 32L * gb
        val raw = StorageEstimator.estimate(CaptureFormat.RAW, CaptureFormat.RAW.defaultShotBytes, capacity, 5)
        val jpg = StorageEstimator.estimate(CaptureFormat.JPG, CaptureFormat.JPG.defaultShotBytes, capacity, 5)

        // 32768 / 24 = 1365.33 -> 1365；32768 / 9 = 3640.88 -> 3640
        assertEquals(1365L, raw.shots)
        assertEquals(3640L, jpg.shots)
        assertEquals(1365L * 24L * mb, raw.usedBytes)
        assertEquals(3640L * 9L * mb, jpg.usedBytes)
        assertTrue(jpg.shots > 1092L)
        assertTrue(raw.shots > 1092L)
        assertTrue(jpg.shots > raw.shots)

        // 切换间隔只影响时长，不影响张数
        val slower = StorageEstimator.estimate(
            CaptureFormat.RAW,
            24L * mb,
            capacity,
            intervalSec = 30,
        )
        assertEquals(raw.shots, slower.shots)
        assertEquals(1365L * 30L, slower.durationSec)
        val slowerParts = StorageEstimator.durationParts(slower.durationSec)
        assertEquals(11L, slowerParts.hours)
        assertEquals(22, slowerParts.minutes)
        assertEquals(30, slowerParts.seconds)
    }

    @Test
    fun `custom shot size is respected and truncated downward`() {
        val est = StorageEstimator.estimate(
            format = CaptureFormat.RAW_PLUS_JPG,
            bytesPerShot = 80L * mb,
            capacityBytes = 1L * gb,
            intervalSec = 10,
        )
        assertEquals(12L, est.shots) // 1024 / 80 = 12.8 -> 12
        assertEquals(960L * mb, est.usedBytes)
        assertEquals(64L * mb, est.remainingBytes)
        assertEquals(120L, est.durationSec)
        assertTrue(est.fitsAtLeastOne)
        assertTrue(est.usedFraction in 0.93f..0.94f)
    }

    // ---------------- 非法输入 / 空状态 ----------------

    @Test
    fun `zero or negative capacity yields empty result without crash`() {
        listOf(0L, -1L, Long.MIN_VALUE).forEach { capacity ->
            val est = StorageEstimator.estimate(CaptureFormat.RAW_PLUS_JPG, 30L * mb, capacity, 5)
            assertEquals(0L, est.capacityBytes)
            assertEquals(0L, est.shots)
            assertEquals(0L, est.durationSec)
            assertEquals(0L, est.usedBytes)
            assertEquals(0L, est.remainingBytes)
            assertEquals(0f, est.usedFraction, 0f)
            assertFalse(est.fitsAtLeastOne)
        }
    }

    @Test
    fun `capacity smaller than one shot fits nothing but keeps remainder`() {
        val est = StorageEstimator.estimate(CaptureFormat.RAW_PLUS_JPG, 30L * mb, 10L * mb, 5)
        assertEquals(0L, est.shots)
        assertEquals(0L, est.durationSec)
        assertEquals(0L, est.usedBytes)
        assertEquals(10L * mb, est.remainingBytes)
        assertEquals(0f, est.usedFraction, 0f)
        assertFalse(est.fitsAtLeastOne)

        val almost = StorageEstimator.estimate(CaptureFormat.RAW_PLUS_JPG, 30L * mb, 30L * mb - 1L, 5)
        assertEquals(0L, almost.shots)
        assertFalse(almost.fitsAtLeastOne)

        val exact = StorageEstimator.estimate(CaptureFormat.RAW_PLUS_JPG, 30L * mb, 30L * mb, 5)
        assertEquals(1L, exact.shots)
        assertEquals(0L, exact.remainingBytes)
        assertEquals(1f, exact.usedFraction, 1e-6f)
        assertTrue(exact.fitsAtLeastOne)
    }

    @Test
    fun `invalid shot size and interval are handled safely`() {
        val zeroShot = StorageEstimator.estimate(CaptureFormat.RAW, 0L, 32L * gb, 5)
        assertEquals(0L, zeroShot.shots)
        assertEquals(0L, zeroShot.usedBytes)
        assertEquals(32L * gb, zeroShot.remainingBytes)
        assertEquals(0f, zeroShot.usedFraction, 0f)
        assertFalse(zeroShot.fitsAtLeastOne)

        val negativeShot = StorageEstimator.estimate(CaptureFormat.RAW, -5L, 32L * gb, 5)
        assertEquals(0L, negativeShot.bytesPerShot)
        assertEquals(0L, negativeShot.shots)
        assertFalse(negativeShot.fitsAtLeastOne)

        val zeroInterval = StorageEstimator.estimate(CaptureFormat.JPG, 9L * mb, 32L * gb, 0)
        assertEquals(3640L, zeroInterval.shots)
        assertEquals(0L, zeroInterval.durationSec)

        val negativeInterval = StorageEstimator.estimate(CaptureFormat.JPG, 9L * mb, 32L * gb, -10)
        assertEquals(3640L, negativeInterval.shots)
        assertEquals(0, negativeInterval.intervalSec)
        assertEquals(0L, negativeInterval.durationSec)
    }

    @Test
    fun `extreme capacity and long duration saturate without overflow`() {
        val est = StorageEstimator.estimate(CaptureFormat.JPG, 1L, Long.MAX_VALUE, 60)
        assertEquals(Long.MAX_VALUE, est.shots)
        assertEquals(Long.MAX_VALUE, est.usedBytes)
        assertEquals(0L, est.remainingBytes)
        assertEquals(Long.MAX_VALUE, est.durationSec)
        assertEquals(1f, est.usedFraction, 0f)
        assertTrue(est.fitsAtLeastOne)
    }

    // ---------------- 续航估算 ----------------

    @Test
    fun `battery values outside 0 to 100 are rejected and null is safe`() {
        assertNull(StorageEstimator.normalizeBatteryPercent(null))
        assertNull(StorageEstimator.normalizeBatteryPercent(-1))
        assertNull(StorageEstimator.normalizeBatteryPercent(101))
        assertNull(StorageEstimator.normalizeBatteryPercent(Int.MIN_VALUE))
        assertNull(StorageEstimator.normalizeBatteryPercent(Int.MAX_VALUE))
        assertEquals(0, StorageEstimator.normalizeBatteryPercent(0))
        assertEquals(100, StorageEstimator.normalizeBatteryPercent(100))
        assertEquals(82, StorageEstimator.normalizeBatteryPercent(82))
    }

    @Test
    fun `battery shots follow documented assumption and handle missing values`() {
        assertNull(StorageEstimator.batteryShots(null))
        assertNull(StorageEstimator.batteryShots(-1))
        assertNull(StorageEstimator.batteryShots(101))
        assertEquals(0, StorageEstimator.batteryShots(0))
        assertEquals(
            82 * StorageEstimator.SHOTS_PER_BATTERY_PERCENT,
            StorageEstimator.batteryShots(82),
        )
        assertEquals(246, StorageEstimator.batteryShots(82))
        assertEquals(
            StorageEstimator.FULL_BATTERY_SHOTS,
            StorageEstimator.batteryShots(100),
        )
        assertEquals(300, StorageEstimator.FULL_BATTERY_SHOTS)
        assertEquals(StorageEstimator.SHOTS_PER_BATTERY_PERCENT * 100, StorageEstimator.FULL_BATTERY_SHOTS)
    }

    // ---------------- 单位换算 / 输入清洗 ----------------

    @Test
    fun `gb and mb conversions use binary units and clamp invalid input`() {
        assertEquals(32L * gb, StorageEstimator.gbToBytes(32.0))
        assertEquals(0L, StorageEstimator.gbToBytes(0.0))
        assertEquals(0L, StorageEstimator.gbToBytes(-8.0))
        assertEquals(0L, StorageEstimator.gbToBytes(Double.NaN))
        assertEquals(0L, StorageEstimator.gbToBytes(Double.NEGATIVE_INFINITY))
        assertEquals(
            (StorageEstimator.MAX_CAPACITY_GB * gb).toLong(),
            StorageEstimator.gbToBytes(999_999.0),
        )
        assertEquals(0L, StorageEstimator.mbToBytes(-3))
        assertEquals(30L * mb, StorageEstimator.mbToBytes(30))
        assertEquals(32.0, StorageEstimator.bytesToGb(32L * gb), 1e-9)
        assertEquals(0.0, StorageEstimator.bytesToGb(-1L), 0.0)
    }

    @Test
    fun `gb input formatting keeps precision and trims zeros`() {
        assertEquals("32", StorageEstimator.formatGbInput(32L * gb))
        assertEquals("119.2", StorageEstimator.formatGbInput((119.24 * gb).toLong()))
        assertEquals("0.5", StorageEstimator.formatGbInput(gb / 2))
        assertEquals("0.05", StorageEstimator.formatGbInput(50L * mb))
        assertEquals("1", StorageEstimator.formatGbInput(gb))
        assertEquals("0", StorageEstimator.formatGbInput(0L))
        assertEquals("0", StorageEstimator.formatGbInput(-100L))
    }

    @Test
    fun `capacity input parsing and sanitizing reject invalid text`() {
        assertEquals(32.0, StorageEstimator.parseCapacityGb("32"))
        assertEquals(32.5, StorageEstimator.parseCapacityGb(" 32.5 "))
        assertEquals(0.5, StorageEstimator.parseCapacityGb("0.5"))
        assertNull(StorageEstimator.parseCapacityGb(""))
        assertNull(StorageEstimator.parseCapacityGb("   "))
        assertNull(StorageEstimator.parseCapacityGb("abc"))
        assertNull(StorageEstimator.parseCapacityGb("0"))
        assertNull(StorageEstimator.parseCapacityGb("0.00"))
        assertNull(StorageEstimator.parseCapacityGb("-5"))
        assertNull(StorageEstimator.parseCapacityGb("Infinity"))
        assertNull(StorageEstimator.parseCapacityGb("NaN"))

        assertEquals("12.34", StorageEstimator.sanitizeCapacityInput("12.345"))
        assertEquals("12.3", StorageEstimator.sanitizeCapacityInput("a1b2.3"))
        assertEquals("0.", StorageEstimator.sanitizeCapacityInput("."))
        assertEquals("12.3", StorageEstimator.sanitizeCapacityInput("12..3"))
        assertEquals("1234", StorageEstimator.sanitizeCapacityInput("123456"))
        assertEquals("1234.78", StorageEstimator.sanitizeCapacityInput("123456.789"))
        assertEquals("", StorageEstimator.sanitizeCapacityInput(""))
        assertEquals("5", StorageEstimator.sanitizeCapacityInput("05"))
        assertEquals("5", StorageEstimator.sanitizeCapacityInput("-5"))
        assertEquals("32", StorageEstimator.sanitizeCapacityInput("32"))
    }

    // ---------------- 展示格式化 ----------------

    @Test
    fun `byte formatting matches tools style`() {
        assertEquals("32.0 GB", StorageEstimator.formatBytes(32L * gb))
        assertEquals("21.1 GB", StorageEstimator.formatBytes(720L * 30L * mb))
        assertEquals("512 MB", StorageEstimator.formatBytes(512L * mb))
        assertEquals("0 MB", StorageEstimator.formatBytes(0L))
        assertEquals("0 MB", StorageEstimator.formatBytes(-5L))
        assertEquals("8 MB", StorageEstimator.formatBytes(8L * mb))
    }

    @Test
    fun `shot count formatting adds thousands separators`() {
        assertEquals("1,092", StorageEstimator.formatShots(1092L))
        assertEquals("0", StorageEstimator.formatShots(0L))
        assertEquals("0", StorageEstimator.formatShots(-10L))
        assertEquals("1,234,567", StorageEstimator.formatShots(1_234_567L))
    }

    @Test
    fun `duration parts split hours minutes and seconds`() {
        val zero = StorageEstimator.durationParts(0L)
        assertEquals(0L, zero.hours)
        assertEquals(0, zero.minutes)
        assertEquals(0, zero.seconds)

        val negative = StorageEstimator.durationParts(-99L)
        assertEquals(0L, negative.totalSeconds)
        assertEquals(0, negative.seconds)

        val short = StorageEstimator.durationParts(59L)
        assertEquals(0L, short.hours)
        assertEquals(0, short.minutes)
        assertEquals(59, short.seconds)

        val minute = StorageEstimator.durationParts(60L)
        assertEquals(0L, minute.hours)
        assertEquals(1, minute.minutes)
        assertEquals(0, minute.seconds)

        val mixed = StorageEstimator.durationParts(3661L)
        assertEquals(1L, mixed.hours)
        assertEquals(1, mixed.minutes)
        assertEquals(1, mixed.seconds)

        val twoHours = StorageEstimator.durationParts(7200L)
        assertEquals(2L, twoHours.hours)
        assertEquals(0, twoHours.minutes)
        assertEquals(0, twoHours.seconds)
    }
}
