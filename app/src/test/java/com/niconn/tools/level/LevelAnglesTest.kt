package com.niconn.tools.level

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelAnglesTest {

    private fun raw(degrees: Double): Long =
        Math.round(degrees * LevelAngles.FIXED_POINT_SCALE)

    // ---------------- 16.16 定点转换与无效值 ----------------

    @Test
    fun `raw 16_16 fixed point converts to degrees`() {
        assertEquals(0.0, LevelAngles.rawToDegrees(0L)!!, 0.0)
        assertEquals(0.25, LevelAngles.rawToDegrees(16384L)!!, 0.0)
        assertEquals(0.5, LevelAngles.rawToDegrees(32768L)!!, 0.0)
        assertEquals(1.0, LevelAngles.rawToDegrees(65536L)!!, 0.0)
        assertEquals(90.0, LevelAngles.rawToDegrees(90L * 65536L)!!, 0.0)
        assertEquals(359.6, LevelAngles.rawToDegrees(raw(359.6))!!, 1e-4)
        assertEquals(0.1, LevelAngles.rawToDegrees(raw(0.1))!!, 1e-4)
    }

    @Test
    fun `null and negative raw values are invalid`() {
        assertNull(LevelAngles.rawToDegrees(null))
        assertNull(LevelAngles.rawToDegrees(-1L))
        assertNull(LevelAngles.rawToDegrees(-2L))
        assertNull(LevelAngles.rawToDegrees(-65536L))
        // 0xFFFFFFFF 按无符号传入时同样无效
        assertNull(LevelAngles.rawToDegrees(0xFFFFFFFFL))
    }

    // ---------------- Roll 最短有符号角 ----------------

    @Test
    fun `roll normalizes to shortest signed angle`() {
        assertEquals(0.0, LevelAngles.normalizeRoll(0.0), 1e-9)
        assertEquals(0.8, LevelAngles.normalizeRoll(0.8), 1e-9)
        assertEquals(90.0, LevelAngles.normalizeRoll(90.0), 1e-9)
        assertEquals(180.0, LevelAngles.normalizeRoll(180.0), 1e-9)
        assertEquals(-179.9, LevelAngles.normalizeRoll(180.1), 1e-9)
        assertEquals(-90.0, LevelAngles.normalizeRoll(270.0), 1e-9)
        assertEquals(-0.8, LevelAngles.normalizeRoll(359.2), 1e-9)
        assertEquals(-0.4, LevelAngles.normalizeRoll(359.6), 1e-9)
        assertEquals(0.0, LevelAngles.normalizeRoll(360.0), 1e-9)
        assertEquals(10.0, LevelAngles.normalizeRoll(370.0), 1e-9)
        assertEquals(0.5, LevelAngles.normalizeRoll(720.5), 1e-9)
        assertEquals(-10.0, LevelAngles.normalizeRoll(-10.0), 1e-9)
        assertEquals(180.0, LevelAngles.normalizeRoll(-180.0), 1e-9)
        assertEquals(170.0, LevelAngles.normalizeRoll(-190.0), 1e-9)
    }

    @Test
    fun `roll raw values across 360 boundary normalize around zero`() {
        assertEquals(-0.4, LevelAngles.normalizeRoll(LevelAngles.rawToDegrees(raw(359.6))!!), 1e-4)
        assertEquals(-0.8, LevelAngles.normalizeRoll(LevelAngles.rawToDegrees(raw(359.2))!!), 1e-4)
        assertEquals(-0.1, LevelAngles.normalizeRoll(LevelAngles.rawToDegrees(raw(359.9))!!), 1e-4)
        assertEquals(-90.0, LevelAngles.normalizeRoll(LevelAngles.rawToDegrees(raw(270.0))!!), 1e-4)
    }

    // ---------------- Pitch / Yaw 归一化（0 / 180 / 跨 360） ----------------

    @Test
    fun `pitch and yaw normalize relative to horizontal baselines 0 and 180`() {
        assertEquals(0.0, LevelAngles.normalizeTilt(0.0), 1e-9)
        assertEquals(0.0, LevelAngles.normalizeTilt(180.0), 1e-9)
        assertEquals(0.0, LevelAngles.normalizeTilt(360.0), 1e-9)
        assertEquals(0.0, LevelAngles.normalizeTilt(540.0), 1e-9)

        // 向上 0 -> 60；向下 0 -> 300（-60）
        assertEquals(60.0, LevelAngles.normalizeTilt(60.0), 1e-9)
        assertEquals(-60.0, LevelAngles.normalizeTilt(300.0), 1e-9)

        // 倒置基准（180 附近）：180 -> 120 与 180 -> 240 分别折叠为 -60 / +60
        assertEquals(-60.0, LevelAngles.normalizeTilt(120.0), 1e-9)
        assertEquals(60.0, LevelAngles.normalizeTilt(240.0), 1e-9)

        // 跨 360：356.5 视为 -3.5
        assertEquals(-3.5, LevelAngles.normalizeTilt(356.5), 1e-9)
        assertEquals(3.5, LevelAngles.normalizeTilt(3.5), 1e-9)
        assertEquals(-0.5, LevelAngles.normalizeTilt(179.5), 1e-9)
        assertEquals(0.5, LevelAngles.normalizeTilt(180.5), 1e-9)
        assertEquals(-0.5, LevelAngles.normalizeTilt(359.5), 1e-9)
        assertEquals(90.0, LevelAngles.normalizeTilt(90.0), 1e-9)
        assertEquals(90.0, LevelAngles.normalizeTilt(270.0), 1e-9)
        assertEquals(-89.9, LevelAngles.normalizeTilt(270.1), 1e-9)
        assertEquals(-3.5, LevelAngles.normalizeTilt(-3.5), 1e-9)
    }

    @Test
    fun `pitch raw values fold into minus 90 to 90 range`() {
        val samples = listOf(0.0, 0.49, 45.0, 90.0, 120.0, 179.5, 180.0, 240.0, 300.0, 356.5, 359.6)
        samples.forEach { degrees ->
            val normalized = LevelAngles.normalizeTilt(
                LevelAngles.rawToDegrees(raw(degrees))!!,
            )
            assertTrue("$degrees -> $normalized", normalized >= -90.0 - 1e-9 && normalized <= 90.0 + 1e-9)
        }
        assertEquals(-3.5, LevelAngles.normalizeTilt(LevelAngles.rawToDegrees(raw(356.5))!!), 1e-4)
        assertEquals(-60.0, LevelAngles.normalizeTilt(LevelAngles.rawToDegrees(raw(120.0))!!), 1e-4)
        assertEquals(60.0, LevelAngles.normalizeTilt(LevelAngles.rawToDegrees(raw(240.0))!!), 1e-4)
    }

    // ---------------- 相机绿色 +0.5 截断规则 ----------------

    @Test
    fun `roll green rule uses angle plus 0_5 truncation around multiples of 90`() {
        // 基准点附近：+0.5 截断后落在 0 / 90 / 180 / 270 / 360
        assertTrue(LevelAngles.isRollAligned(0.0))
        assertTrue(LevelAngles.isRollAligned(0.49))
        assertTrue(LevelAngles.isRollAligned(89.5))
        assertTrue(LevelAngles.isRollAligned(90.0))
        assertTrue(LevelAngles.isRollAligned(90.49))
        assertTrue(LevelAngles.isRollAligned(179.5))
        assertTrue(LevelAngles.isRollAligned(180.0))
        assertTrue(LevelAngles.isRollAligned(180.49))
        assertTrue(LevelAngles.isRollAligned(269.5))
        assertTrue(LevelAngles.isRollAligned(270.0))
        assertTrue(LevelAngles.isRollAligned(270.49))
        // 跨 360：359.5 / 359.6 均在 0° 的绿色窗口内
        assertTrue(LevelAngles.isRollAligned(359.5))
        assertTrue(LevelAngles.isRollAligned(359.6))
        assertTrue(LevelAngles.isRollAligned(359.99))
        assertTrue(LevelAngles.isRollAligned(360.0))

        // 正方向 0.5° 起离开绿色窗口
        assertFalse(LevelAngles.isRollAligned(0.5))
        assertFalse(LevelAngles.isRollAligned(0.51))
        assertFalse(LevelAngles.isRollAligned(89.49))
        assertFalse(LevelAngles.isRollAligned(90.5))
        assertFalse(LevelAngles.isRollAligned(179.49))
        assertFalse(LevelAngles.isRollAligned(180.5))
        assertFalse(LevelAngles.isRollAligned(269.49))
        assertFalse(LevelAngles.isRollAligned(270.5))
        assertFalse(LevelAngles.isRollAligned(359.4))
        assertFalse(LevelAngles.isRollAligned(359.49))
        assertFalse(LevelAngles.isRollAligned(45.0))
        assertFalse(LevelAngles.isRollAligned(135.0))
    }

    @Test
    fun `tilt green rule uses angle plus 0_5 truncation around multiples of 180`() {
        assertTrue(LevelAngles.isTiltAligned(0.0))
        assertTrue(LevelAngles.isTiltAligned(0.49))
        assertTrue(LevelAngles.isTiltAligned(179.5))
        assertTrue(LevelAngles.isTiltAligned(179.99))
        assertTrue(LevelAngles.isTiltAligned(180.0))
        assertTrue(LevelAngles.isTiltAligned(180.49))
        // 跨 360：359.5 / 359.6 靠近 0°，属于绿色
        assertTrue(LevelAngles.isTiltAligned(359.5))
        assertTrue(LevelAngles.isTiltAligned(359.6))
        assertTrue(LevelAngles.isTiltAligned(359.99))
        assertTrue(LevelAngles.isTiltAligned(360.0))

        assertFalse(LevelAngles.isTiltAligned(0.5))
        assertFalse(LevelAngles.isTiltAligned(3.5))
        assertFalse(LevelAngles.isTiltAligned(89.5))
        assertFalse(LevelAngles.isTiltAligned(90.0))
        assertFalse(LevelAngles.isTiltAligned(179.49))
        assertFalse(LevelAngles.isTiltAligned(180.5))
        assertFalse(LevelAngles.isTiltAligned(240.0))
        assertFalse(LevelAngles.isTiltAligned(356.5))
        assertFalse(LevelAngles.isTiltAligned(359.4))
        assertFalse(LevelAngles.isTiltAligned(359.49))
    }

    @Test
    fun `green rule matches raw fixed point values`() {
        assertTrue(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(0.49))!!))
        assertFalse(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(0.5))!!))
        assertTrue(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(89.5))!!))
        assertFalse(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(89.49))!!))
        assertTrue(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(359.6))!!))
        assertFalse(LevelAngles.isRollAligned(LevelAngles.rawToDegrees(raw(359.4))!!))

        assertTrue(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(0.49))!!))
        assertFalse(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(0.5))!!))
        assertTrue(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(179.5))!!))
        assertTrue(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(359.6))!!))
        assertFalse(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(356.5))!!))
        assertFalse(LevelAngles.isTiltAligned(LevelAngles.rawToDegrees(raw(180.5))!!))
    }

    // ---------------- 横拍 / 竖拍与 Roll 对齐分类 ----------------

    @Test
    fun `roll orientation picks nearest 90 degree turn`() {
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(0.0))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(44.9))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(45.0))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(89.9))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(90.0))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(134.9))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(135.0))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(180.0))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(224.9))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(225.0))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(270.0))
        assertEquals(CameraOrientation.PORTRAIT, LevelAngles.rollOrientation(314.9))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(315.0))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(359.9))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(360.0))
        assertEquals(CameraOrientation.LANDSCAPE, LevelAngles.rollOrientation(370.0))
    }

    @Test
    fun `roll alignment separates horizontal vertical and tilted`() {
        assertEquals(RollAlignment.HORIZONTAL, LevelAngles.rollAlignment(0.0))
        assertEquals(RollAlignment.HORIZONTAL, LevelAngles.rollAlignment(0.49))
        assertEquals(RollAlignment.HORIZONTAL, LevelAngles.rollAlignment(180.49))
        assertEquals(RollAlignment.HORIZONTAL, LevelAngles.rollAlignment(359.6))

        assertEquals(RollAlignment.VERTICAL, LevelAngles.rollAlignment(89.5))
        assertEquals(RollAlignment.VERTICAL, LevelAngles.rollAlignment(90.0))
        assertEquals(RollAlignment.VERTICAL, LevelAngles.rollAlignment(270.49))

        assertEquals(RollAlignment.TILTED, LevelAngles.rollAlignment(0.5))
        assertEquals(RollAlignment.TILTED, LevelAngles.rollAlignment(45.0))
        assertEquals(RollAlignment.TILTED, LevelAngles.rollAlignment(90.5))
        assertEquals(RollAlignment.TILTED, LevelAngles.rollAlignment(180.5))
        assertEquals(RollAlignment.TILTED, LevelAngles.rollAlignment(359.4))
    }

    // ---------------- 方向与格式化 ----------------

    @Test
    fun `tilt direction uses normalized sign`() {
        assertEquals(TiltDirection.FLAT, LevelAngles.tiltDirection(0.0))
        assertEquals(TiltDirection.UP, LevelAngles.tiltDirection(0.1))
        assertEquals(TiltDirection.UP, LevelAngles.tiltDirection(60.0))
        assertEquals(TiltDirection.DOWN, LevelAngles.tiltDirection(-0.1))
        assertEquals(TiltDirection.DOWN, LevelAngles.tiltDirection(-60.0))
    }

    @Test
    fun `angle formatting keeps one decimal and handles sign and placeholders`() {
        assertEquals("--", LevelAngles.formatAngle(null))
        assertEquals("—", LevelAngles.formatAngle(null, placeholder = "—"))
        assertEquals("0.0°", LevelAngles.formatAngle(0.0))
        assertEquals("0.0°", LevelAngles.formatAngle(-0.04))
        assertEquals("0.0°", LevelAngles.formatAngle(-0.04, signed = true))
        assertEquals("0.0°", LevelAngles.formatAngle(0.0, signed = true))
        assertEquals("-0.8°", LevelAngles.formatAngle(-0.8))
        assertEquals("-0.8°", LevelAngles.formatAngle(-0.8, signed = true))
        assertEquals("0.8°", LevelAngles.formatAngle(0.8))
        assertEquals("+0.8°", LevelAngles.formatAngle(0.8, signed = true))
        assertEquals("12.3°", LevelAngles.formatAngle(12.34))
        assertEquals("12.4°", LevelAngles.formatAngle(12.36))
        assertEquals("-3.5°", LevelAngles.formatAngle(-3.5, signed = true))
        assertEquals("--", LevelAngles.formatAngle(Double.NaN))
        assertEquals("--", LevelAngles.formatAngle(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `raw invalid values yield no angles or green state`() {
        assertNull(LevelAngles.rawToDegrees(-1L))
        assertNull(LevelAngles.rawToDegrees(0xFFFFFFFFL))
        assertFalse(LevelAngles.isRollAligned(Double.NaN))
        assertFalse(LevelAngles.isTiltAligned(Double.NaN))
    }
}
