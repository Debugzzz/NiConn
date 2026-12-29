package com.niconn.tools.bulb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BulbFormatTest {
    @Test
    fun `formatClock renders mm ss tenths and clamps negatives`() {
        assertEquals("00:00.0", BulbFormat.formatClock(0L))
        assertEquals("00:30.0", BulbFormat.formatClock(30_000L))
        assertEquals("00:30.5", BulbFormat.formatClock(30_500L))
        assertEquals("02:05.9", BulbFormat.formatClock(125_999L))
        assertEquals("60:00.0", BulbFormat.formatClock(3_600_000L))
        assertEquals("00:00.0", BulbFormat.formatClock(-100L))
    }

    @Test
    fun `formatExposure renders seconds and minutes`() {
        assertEquals("0.0s", BulbFormat.formatExposure(0L))
        assertEquals("30.5s", BulbFormat.formatExposure(30_500L))
        assertEquals("1.2s", BulbFormat.formatExposure(1_200L))
        assertEquals("1m 00.0s", BulbFormat.formatExposure(60_000L))
        assertEquals("1m 30.5s", BulbFormat.formatExposure(90_500L))
        assertEquals("0.0s", BulbFormat.formatExposure(-500L))
    }

    @Test
    fun `preset labels compact minutes and seconds`() {
        assertEquals("5s", BulbFormat.presetLabel(5L))
        assertEquals("30s", BulbFormat.presetLabel(30L))
        assertEquals("1m", BulbFormat.presetLabel(60L))
        assertEquals("2m", BulbFormat.presetLabel(120L))
        assertEquals("5m", BulbFormat.presetLabel(300L))
        assertEquals("90s", BulbFormat.presetLabel(90L))
        assertEquals(listOf(5L, 10L, 15L, 30L, 60L, 120L, 300L), BulbFormat.PRESET_SECONDS)
    }

    @Test
    fun `mode labels map known codes and fallback to dashes`() {
        assertEquals("M", BulbFormat.modeLabel(0x0001L))
        assertEquals("P", BulbFormat.modeLabel(0x0002L))
        assertEquals("A", BulbFormat.modeLabel(0x0003L))
        assertEquals("S", BulbFormat.modeLabel(0x0004L))
        assertEquals("AUTO", BulbFormat.modeLabel(0x8010L))
        assertEquals("SCENE", BulbFormat.modeLabel(0x8018L))
        assertEquals("U1", BulbFormat.modeLabel(0x8050L))
        assertEquals("U2", BulbFormat.modeLabel(0x8051L))
        assertEquals("U3", BulbFormat.modeLabel(0x8052L))
        assertEquals("--", BulbFormat.modeLabel(null))
        assertEquals("--", BulbFormat.modeLabel(0x1234L))
    }

    @Test
    fun `shutter labels match camera style formatting`() {
        assertEquals("--", BulbFormat.shutterLabel(null))
        assertEquals("--", BulbFormat.shutterLabel(0L))
        assertEquals("Bulb", BulbFormat.shutterLabel(0xFFFFFFFFL))
        assertEquals("Time", BulbFormat.shutterLabel(0xFFFFFFFDL))
        assertEquals("1s", BulbFormat.shutterLabel(10_000L))
        assertEquals("1.3s", BulbFormat.shutterLabel(13_000L))
        assertEquals("30s", BulbFormat.shutterLabel(300_000L))
        assertEquals("1/250s", BulbFormat.shutterLabel(40L))
        assertEquals("1/60s", BulbFormat.shutterLabel(166L))
        assertEquals("1/2.5s", BulbFormat.shutterLabel(4_000L))
        assertEquals("1/1.3s", BulbFormat.shutterLabel(7_692L))
        assertEquals("1/4000s", BulbFormat.shutterLabel(1L))
        assertEquals("1/8000s", BulbFormat.shutterLabel(1L, supportsUltraFast = true))
    }

    @Test
    fun `shutter type checks and numeric long exposure seconds`() {
        assertTrue(BulbFormat.isBulbShutter(BulbFormat.BULB_RAW))
        assertFalse(BulbFormat.isBulbShutter(BulbFormat.TIME_RAW))
        assertTrue(BulbFormat.isTimeShutter(BulbFormat.TIME_RAW))
        assertFalse(BulbFormat.isTimeShutter(null))

        assertEquals(30L, BulbFormat.numericShutterSeconds(300_000L))
        assertEquals(1L, BulbFormat.numericShutterSeconds(10_000L))
        assertEquals(1L, BulbFormat.numericShutterSeconds(13_000L))
        assertEquals(3L, BulbFormat.numericShutterSeconds(25_000L))
        assertNull(BulbFormat.numericShutterSeconds(5_000L))
        assertNull(BulbFormat.numericShutterSeconds(9_999L))
        assertNull(BulbFormat.numericShutterSeconds(BulbFormat.BULB_RAW))
        assertNull(BulbFormat.numericShutterSeconds(BulbFormat.TIME_RAW))
        assertNull(BulbFormat.numericShutterSeconds(null))
        assertNull(BulbFormat.numericShutterSeconds(0L))
    }

    @Test
    fun `sync plan prefers remaining exposure then numeric shutter`() {
        assertEquals(12L, BulbPlan.syncTargetSeconds(12L, null))
        assertEquals(12L, BulbPlan.syncTargetSeconds(12L, 5_000L))
        assertEquals(30L, BulbPlan.syncTargetSeconds(0L, 300_000L))
        assertEquals(25L, BulbPlan.syncTargetSeconds(null, 250_000L))
        assertNull(BulbPlan.syncTargetSeconds(0L, 5_000L))
        assertNull(BulbPlan.syncTargetSeconds(0L, BulbFormat.BULB_RAW))
        assertNull(BulbPlan.syncTargetSeconds(0L, BulbFormat.TIME_RAW))
        assertNull(BulbPlan.syncTargetSeconds(null, null))
        assertEquals(3600L, BulbPlan.syncTargetSeconds(5_000L, null))
        assertEquals(3600L, BulbPlan.syncTargetSeconds(null, 40_000_000L))
    }

    @Test
    fun `target clamp and long exposure check`() {
        assertEquals(1L, BulbPlan.clampTargetSeconds(0L))
        assertEquals(1L, BulbPlan.clampTargetSeconds(-10L))
        assertEquals(30L, BulbPlan.clampTargetSeconds(30L))
        assertEquals(3600L, BulbPlan.clampTargetSeconds(3600L))
        assertEquals(3600L, BulbPlan.clampTargetSeconds(9999L))

        assertTrue(BulbPlan.isLongExposureShutter(10_000L))
        assertTrue(BulbPlan.isLongExposureShutter(300_000L))
        assertFalse(BulbPlan.isLongExposureShutter(9_999L))
        assertFalse(BulbPlan.isLongExposureShutter(BulbFormat.BULB_RAW))
        assertFalse(BulbPlan.isLongExposureShutter(null))
    }
}
