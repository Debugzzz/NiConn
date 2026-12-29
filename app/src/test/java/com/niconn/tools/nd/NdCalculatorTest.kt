package com.niconn.tools.nd

import kotlin.math.log2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NdCalculatorTest {

    private fun success(rawSeconds: Double, multiplier: Double): NdExposure =
        when (val result = NdCalculator.calculate(rawSeconds, multiplier)) {
            is NdCalcResult.Success -> result.exposure
            is NdCalcResult.Invalid -> throw AssertionError("Expected Success, got $result")
        }

    private fun success(raw: ShutterSpeed, multiplier: Double): NdExposure =
        when (val result = NdCalculator.calculate(raw, multiplier)) {
            is NdCalcResult.Success -> result.exposure
            is NdCalcResult.Invalid -> throw AssertionError("Expected Success, got $result")
        }

    private fun success(raw: ShutterSpeed, preset: NdPreset): NdExposure =
        when (val result = NdCalculator.calculate(raw, preset)) {
            is NdCalcResult.Success -> result.exposure
            is NdCalcResult.Invalid -> throw AssertionError("Expected Success, got $result")
        }

    // ---------------- 预置数据 ----------------

    @Test
    fun `presets cover required shutter speeds and ND filters`() {
        val expectedShutters = listOf(
            "1/8000s", "1/4000s", "1/2000s", "1/1000s", "1/500s",
            "1/250s", "1/125s", "1/60s", "1/30s", "1/15s",
            "1/8s", "1/4s", "1/2s", "1s", "2s", "4s", "8s", "15s", "30s",
        )
        assertEquals(expectedShutters, NdCalculator.shutterPresets.map { it.label })
        assertEquals(19, NdCalculator.shutterPresets.size)
        assertEquals(ShutterSpeed(1, 125), NdCalculator.shutterPresets[6])
        assertEquals(ShutterSpeed(1, 125), NdCalculator.defaultRawShutter)
        assertTrue(NdCalculator.defaultRawShutter in NdCalculator.shutterPresets)
        assertEquals(0.008, NdCalculator.defaultRawShutter.seconds, 1e-12)

        val expectedNd = listOf(
            "ND2" to 2.0,
            "ND4" to 4.0,
            "ND8" to 8.0,
            "ND16" to 16.0,
            "ND32" to 32.0,
            "ND64" to 64.0,
            "ND128" to 128.0,
            "ND256" to 256.0,
            "ND512" to 512.0,
            "ND1000" to 1000.0,
        )
        assertEquals(10, NdCalculator.ndPresets.size)
        assertEquals(expectedNd.map { it.first }, NdCalculator.ndPresets.map { it.label })
        assertEquals(expectedNd.map { it.second }, NdCalculator.ndPresets.map { it.multiplier })
        assertEquals(NdPreset("ND1000", 1000.0), NdCalculator.defaultNdPreset)
        assertTrue(NdCalculator.defaultNdPreset in NdCalculator.ndPresets)
    }

    @Test
    fun `preset stops and labels follow log2 of multiplier`() {
        val exactStops = mapOf(
            "ND2" to 1.0,
            "ND4" to 2.0,
            "ND8" to 3.0,
            "ND16" to 4.0,
            "ND32" to 5.0,
            "ND64" to 6.0,
            "ND128" to 7.0,
            "ND256" to 8.0,
            "ND512" to 9.0,
        )
        NdCalculator.ndPresets.forEach { preset ->
            val expected = exactStops[preset.label] ?: log2(1000.0)
            assertEquals("stops for ${preset.label}", expected, preset.stops, 1e-9)
        }
        assertEquals(9.965784, NdCalculator.ndPresets.last().stops, 1e-5)
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"),
            NdCalculator.ndPresets.map { NdCalculator.formatStopsNumber(it.stops) },
        )
    }

    @Test
    fun `shutter speed labels and seconds are exact`() {
        assertEquals("1/8000s", ShutterSpeed(1, 8000).label)
        assertEquals("1/125s", ShutterSpeed(1, 125).label)
        assertEquals("1/2s", ShutterSpeed(1, 2).label)
        assertEquals("1s", ShutterSpeed(1, 1).label)
        assertEquals("8s", ShutterSpeed(8, 1).label)
        assertEquals("30s", ShutterSpeed(30, 1).label)
        assertEquals(1.0 / 8000.0, ShutterSpeed(1, 8000).seconds, 0.0)
        assertEquals(0.5, ShutterSpeed(1, 2).seconds, 0.0)
        assertEquals(15.0, ShutterSpeed(15, 1).seconds, 0.0)
    }

    // ---------------- 验收示例 ----------------

    @Test
    fun `nd1000 with 1-125s gives 8 seconds and 10 stops`() {
        val exposure = success(1.0 / 125.0, 1000.0)
        assertEquals(8.0, exposure.exposureSeconds, 1e-9)
        assertEquals(1000.0, exposure.multiplier, 0.0)
        assertEquals("8s", exposure.nearestStandard.label)
        assertFalse(exposure.bulbRequired)
        assertEquals(NdTimeDisplay.Seconds("8s"), NdCalculator.formatExposure(exposure.exposureSeconds))
        assertEquals("10", NdCalculator.formatStopsNumber(exposure.stops))
    }

    @Test
    fun `nd64 with 1-60s gives about 1_07 seconds and snaps to 1s`() {
        val exposure = success(1.0 / 60.0, 64.0)
        assertEquals(64.0 / 60.0, exposure.exposureSeconds, 1e-12)
        assertEquals(1.0667, exposure.exposureSeconds, 1e-4)
        assertEquals(NdTimeDisplay.Seconds("1.1s"), NdCalculator.formatExposure(exposure.exposureSeconds))
        assertEquals("1s", exposure.nearestStandard.label)
        assertFalse(exposure.bulbRequired)
        assertEquals(6.0, exposure.stops, 1e-9)
    }

    @Test
    fun `nd8 with 1s gives 8 seconds`() {
        val exposure = success(1.0, 8.0)
        assertEquals(8.0, exposure.exposureSeconds, 1e-12)
        assertEquals("8s", exposure.nearestStandard.label)
        assertEquals(NdTimeDisplay.Seconds("8s"), NdCalculator.formatExposure(exposure.exposureSeconds))
        assertEquals("3", NdCalculator.formatStopsNumber(exposure.stops))
    }

    @Test
    fun `preset overloads match raw seconds overload`() {
        val viaPresets = NdCalculator.calculate(
            NdCalculator.defaultRawShutter,
            NdCalculator.defaultNdPreset,
        )
        assertTrue(viaPresets is NdCalcResult.Success)
        val exposure = (viaPresets as NdCalcResult.Success).exposure
        assertEquals(8.0, exposure.exposureSeconds, 1e-9)
        assertEquals(1000.0, exposure.multiplier, 0.0)
        assertEquals("8s", exposure.nearestStandard.label)

        val nd64 = NdCalculator.ndPresets.first { it.label == "ND64" }
        val raw60 = NdCalculator.shutterPresets.first { it.label == "1/60s" }
        val viaNd = NdCalculator.calculate(raw60, nd64)
        assertEquals(
            64.0 / 60.0,
            (viaNd as NdCalcResult.Success).exposure.exposureSeconds,
            1e-12,
        )
        assertEquals(
            64.0 / 60.0,
            success(raw60, nd64).exposureSeconds,
            1e-12,
        )
        assertEquals(
            64.0 / 60.0,
            success(raw60, 64.0).exposureSeconds,
            1e-12,
        )
    }

    @Test
    fun `nd1000 with 1-8s gives 125s and needs bulb`() {
        val exposure = success(1.0 / 8.0, 1000.0)
        assertEquals(125.0, exposure.exposureSeconds, 1e-9)
        assertTrue(exposure.bulbRequired)
        assertEquals("30s", exposure.nearestStandard.label)
        assertEquals(NdTimeDisplay.MinutesSeconds(2, 5), NdCalculator.formatExposure(exposure.exposureSeconds))
    }

    @Test
    fun `bulb flag is set only above 30 seconds`() {
        val exactly30 = success(15.0, 2.0)
        assertEquals(30.0, exactly30.exposureSeconds, 1e-12)
        assertFalse(exactly30.bulbRequired)

        val under = success(1.0 / 8.0, 128.0) // 16s
        assertFalse(under.bulbRequired)

        val short = success(1.0 / 125.0, 1000.0) // 8s
        assertFalse(short.bulbRequired)

        val exactly60 = success(30.0, 2.0)
        assertTrue(exactly60.bulbRequired)
        assertEquals(NdTimeDisplay.Seconds("60s"), NdCalculator.formatExposure(exactly60.exposureSeconds))

        val long = success(1.0 / 2.0, 512.0) // 256s
        assertTrue(long.bulbRequired)
        assertEquals(NdTimeDisplay.MinutesSeconds(4, 16), NdCalculator.formatExposure(long.exposureSeconds))
    }

    // ---------------- 最接近标准快门 ----------------

    @Test
    fun `nearest standard shutter snaps to full stops by stop distance`() {
        assertEquals("8s", success(1.0 / 125.0, 1000.0).nearestStandard.label)
        assertEquals("1s", success(1.0 / 60.0, 64.0).nearestStandard.label)
        assertEquals("1/2s", success(1.0 / 125.0, 64.0).nearestStandard.label) // 0.512s
        assertEquals("1/8s", success(1.0 / 1000.0, 128.0).nearestStandard.label) // 0.128s
        assertEquals("1/15s", success(1.0 / 1000.0, 64.0).nearestStandard.label) // 0.064s
        assertEquals("4s", success(1.0 / 250.0, 1000.0).nearestStandard.label)
        assertEquals("2s", success(1.0 / 500.0, 1000.0).nearestStandard.label)
        assertEquals("1/2s", success(1.0 / 4.0, 2.0).nearestStandard.label)

        assertEquals(ShutterSpeed(15, 1), NdCalculator.nearestStandard(12.0))
        assertEquals(ShutterSpeed(4, 1), NdCalculator.nearestStandard(3.0))
        assertEquals(ShutterSpeed(8, 1), NdCalculator.nearestStandard(8.0))
        assertEquals(ShutterSpeed(1, 8000), NdCalculator.nearestStandard(0.00001))
        assertEquals(ShutterSpeed(30, 1), NdCalculator.nearestStandard(1000.0))
    }

    // ---------------- 自定义倍率 ----------------

    @Test
    fun `custom multipliers work like presets`() {
        val custom500 = success(1.0 / 125.0, 500.0)
        assertEquals(4.0, custom500.exposureSeconds, 1e-12)
        assertEquals("4s", custom500.nearestStandard.label)
        assertEquals("9", NdCalculator.formatStopsNumber(custom500.stops))
        assertFalse(custom500.bulbRequired)

        // 正的小数倍率同样合法（不要求必须 >= 1）
        val dimmer = success(1.0, 0.5)
        assertEquals(0.5, dimmer.exposureSeconds, 1e-12)
        assertFalse(dimmer.bulbRequired)
        assertEquals(NdTimeDisplay.Fraction("1/2s"), NdCalculator.formatExposure(dimmer.exposureSeconds))
        assertEquals("-1", NdCalculator.formatStopsNumber(dimmer.stops))
    }

    // ---------------- 非法输入 ----------------

    @Test
    fun `invalid multiplier is rejected explicitly`() {
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER),
            NdCalculator.calculate(1.0 / 125.0, 0.0),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER),
            NdCalculator.calculate(1.0 / 125.0, -64.0),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER),
            NdCalculator.calculate(1.0 / 125.0, Double.NaN),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER),
            NdCalculator.calculate(1.0 / 125.0, Double.POSITIVE_INFINITY),
        )
        // 倍率先于原始快门校验
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER),
            NdCalculator.calculate(-1.0, -2.0),
        )
    }

    @Test
    fun `invalid shutter is rejected explicitly`() {
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_SHUTTER),
            NdCalculator.calculate(0.0, 1000.0),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_SHUTTER),
            NdCalculator.calculate(-0.5, 1000.0),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_SHUTTER),
            NdCalculator.calculate(Double.NaN, 1000.0),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.INVALID_SHUTTER),
            NdCalculator.calculate(Double.POSITIVE_INFINITY, 1000.0),
        )
    }

    @Test
    fun `overflow is rejected as out of range`() {
        assertEquals(
            NdCalcResult.Invalid(NdInputError.OUT_OF_RANGE),
            NdCalculator.calculate(30.0, 1e308),
        )
        assertEquals(
            NdCalcResult.Invalid(NdInputError.OUT_OF_RANGE),
            NdCalculator.calculate(Double.MAX_VALUE, 2.0),
        )
    }

    // ---------------- 格式化边界 ----------------

    @Test
    fun `exposure formatting covers fractions seconds and minutes`() {
        // 小于 1 秒：分数
        assertEquals(NdTimeDisplay.Fraction("1/8000s"), NdCalculator.formatExposure(1.0 / 8000.0))
        assertEquals(NdTimeDisplay.Fraction("1/125s"), NdCalculator.formatExposure(1.0 / 125.0))
        assertEquals(NdTimeDisplay.Fraction("1/2s"), NdCalculator.formatExposure(0.5))
        assertEquals(NdTimeDisplay.Fraction("1/8s"), NdCalculator.formatExposure(0.125))
        assertEquals(NdTimeDisplay.Fraction("1/2s"), NdCalculator.formatExposure(0.512))
        assertEquals(NdTimeDisplay.Fraction("1/15.6s"), NdCalculator.formatExposure(0.064))
        assertEquals(NdTimeDisplay.Fraction("1/7.5s"), NdCalculator.formatExposure(2.0 / 15.0))
        assertEquals(NdTimeDisplay.Fraction("1/62.5s"), NdCalculator.formatExposure(0.016))
        assertEquals(NdTimeDisplay.Fraction("1/3.9s"), NdCalculator.formatExposure(1.0 / 125.0 * 32.0))

        // 1 ~ 60 秒：整数或一位小数
        assertEquals(NdTimeDisplay.Seconds("1s"), NdCalculator.formatExposure(0.95))
        assertEquals(NdTimeDisplay.Seconds("1s"), NdCalculator.formatExposure(0.999))
        assertEquals(NdTimeDisplay.Seconds("1s"), NdCalculator.formatExposure(1.0))
        assertEquals(NdTimeDisplay.Seconds("1s"), NdCalculator.formatExposure(1.04))
        assertEquals(NdTimeDisplay.Seconds("1.1s"), NdCalculator.formatExposure(1.0666666667))
        assertEquals(NdTimeDisplay.Seconds("8s"), NdCalculator.formatExposure(8.000000000000002))
        assertEquals(NdTimeDisplay.Seconds("30s"), NdCalculator.formatExposure(30.0))
        assertEquals(NdTimeDisplay.Seconds("59.9s"), NdCalculator.formatExposure(59.94))
        assertEquals(NdTimeDisplay.Seconds("60s"), NdCalculator.formatExposure(60.0))
        assertEquals(NdTimeDisplay.Seconds("60s"), NdCalculator.formatExposure(60.04))

        // 超过 60 秒：分 + 秒，四舍五入并自动进位
        assertEquals(NdTimeDisplay.MinutesSeconds(1, 0), NdCalculator.formatExposure(60.06))
        assertEquals(NdTimeDisplay.MinutesSeconds(1, 6), NdCalculator.formatExposure(65.5))
        assertEquals(NdTimeDisplay.MinutesSeconds(2, 0), NdCalculator.formatExposure(119.7))
        assertEquals(NdTimeDisplay.MinutesSeconds(2, 5), NdCalculator.formatExposure(125.0))
        assertEquals(NdTimeDisplay.MinutesSeconds(60, 0), NdCalculator.formatExposure(3599.6))
    }

    @Test
    fun `non-positive or non-finite seconds format as placeholder`() {
        assertEquals(NdTimeDisplay.Seconds("-"), NdCalculator.formatExposure(0.0))
        assertEquals(NdTimeDisplay.Seconds("-"), NdCalculator.formatExposure(-1.0))
        assertEquals(NdTimeDisplay.Seconds("-"), NdCalculator.formatExposure(Double.NaN))
        assertEquals(NdTimeDisplay.Seconds("-"), NdCalculator.formatExposure(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `stops formatting rounds to nearest tenth and trims integers`() {
        assertEquals("0", NdCalculator.formatStopsNumber(0.0))
        assertEquals("1", NdCalculator.formatStopsNumber(1.0))
        assertEquals("-1", NdCalculator.formatStopsNumber(-1.0))
        assertEquals("6.5", NdCalculator.formatStopsNumber(6.5))
        assertEquals("6.6", NdCalculator.formatStopsNumber(log2(100.0)))
        assertEquals("9", NdCalculator.formatStopsNumber(log2(500.0)))
        assertEquals("10", NdCalculator.formatStopsNumber(log2(1000.0)))
        assertEquals("3", NdCalculator.formatStopsNumber(3.04))
        assertEquals("3.1", NdCalculator.formatStopsNumber(3.06))
        assertEquals("0", NdCalculator.formatStopsNumber(Double.NaN))
    }
}
