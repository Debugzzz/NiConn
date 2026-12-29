package com.niconn.tools.dof

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DofCalculatorTest {

    @Test
    fun `fx 50mm f8 at 3m matches thin lens formula`() {
        val result = DofCalculator.calculate(50.0, 8.0, 3.0, DofFormat.FX)
        assertNotNull(result)
        result!!

        // H = 50^2 / (8 * 0.030) + 50 = 10466.67 mm = 10.4667 m
        assertEquals(10.466667, result.hyperfocalM, 1e-4)
        // Dn = 3000 * (H - f) / (H + s - 2f) = 2.3379 m
        assertEquals(2.337905, result.nearLimitM, 1e-4)
        // Df = 3000 * (H - f) / (H - s) = 4.1853 m
        assertEquals(4.185268, result.farLimitM, 1e-4)
        // Total = Df - Dn = 1.8474 m
        assertEquals(1.847363, result.totalDepthM, 1e-4)

        assertFalse(result.farIsInfinite)
        assertFalse(result.isInfinite)
        assertTrue(result.nearLimitM < 3.0)
        assertTrue(result.farLimitM > 3.0)
        assertEquals(result.farLimitM - result.nearLimitM, result.totalDepthM, 1e-9)
    }

    @Test
    fun `focus at or beyond hyperfocal gives infinite far limit`() {
        val fx = DofFormat.FX
        val base = DofCalculator.calculate(50.0, 8.0, 3.0, fx)!!
        val hyperfocal = base.hyperfocalM

        // 对焦在 H 处：远界无穷，近界 = H / 2
        val atH = DofCalculator.calculate(50.0, 8.0, hyperfocal, fx)
        assertNotNull(atH)
        atH!!
        assertTrue(atH.farIsInfinite)
        assertTrue(atH.isInfinite)
        assertEquals(Double.POSITIVE_INFINITY, atH.farLimitM, 0.0)
        assertEquals(Double.POSITIVE_INFINITY, atH.totalDepthM, 0.0)
        assertEquals(hyperfocal / 2.0, atH.nearLimitM, 1e-4)

        // 对焦距离超过 H：远界仍为无穷
        val beyond = DofCalculator.calculate(50.0, 8.0, 20.0, fx)
        assertNotNull(beyond)
        beyond!!
        assertTrue(beyond.farIsInfinite)
        assertEquals(6.860593, beyond.nearLimitM, 1e-4)
        assertEquals(Double.POSITIVE_INFINITY, beyond.totalDepthM, 0.0)

        // 略小于 H 时远界仍为有限值
        val below = DofCalculator.calculate(50.0, 8.0, 10.0, fx)!!
        assertFalse(below.farIsInfinite)
        assertTrue(below.farLimitM.isFinite())
        assertTrue(below.totalDepthM.isFinite())
        assertTrue(below.totalDepthM >= 0.0)
    }

    @Test
    fun `dx uses smaller coc and differs from fx`() {
        assertEquals(0.030, DofFormat.FX.cocMm, 1e-12)
        assertEquals(0.020, DofFormat.DX.cocMm, 1e-12)

        val fx = DofCalculator.calculate(50.0, 8.0, 3.0, DofFormat.FX)!!
        val dx = DofCalculator.calculate(50.0, 8.0, 3.0, DofFormat.DX)!!
        val viaCoc = DofCalculator.calculate(50.0, 8.0, 3.0, 0.020)!!

        assertEquals(15.675, dx.hyperfocalM, 1e-4)
        assertEquals(2.523553, dx.nearLimitM, 1e-4)
        assertEquals(3.698225, dx.farLimitM, 1e-4)
        assertEquals(1.174672, dx.totalDepthM, 1e-4)
        assertEquals(dx, viaCoc)

        // 相同焦距/光圈/对焦距离下，DX 弥散圆更小 -> 超焦距更远、总景深更浅
        assertTrue(dx.hyperfocalM > fx.hyperfocalM)
        assertTrue(dx.nearLimitM > fx.nearLimitM)
        assertTrue(dx.farLimitM < fx.farLimitM)
        assertTrue(dx.totalDepthM < fx.totalDepthM)
        assertNotEquals(fx.nearLimitM, dx.nearLimitM)
        assertNotEquals(fx.farLimitM, dx.farLimitM)
    }

    @Test
    fun `invalid inputs return null without crashing`() {
        val fx = DofFormat.FX

        // 对焦距离等于或小于焦距（换算为 mm 比较）
        assertNull(DofCalculator.calculate(50.0, 8.0, 0.05, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, 0.03, fx))
        assertNull(DofCalculator.calculate(300.0, 8.0, 0.3, fx))
        assertNull(DofCalculator.calculate(85.0, 4.0, 0.08, fx))

        // 非正参数
        assertNull(DofCalculator.calculate(0.0, 8.0, 3.0, fx))
        assertNull(DofCalculator.calculate(-50.0, 8.0, 3.0, fx))
        assertNull(DofCalculator.calculate(50.0, 0.0, 3.0, fx))
        assertNull(DofCalculator.calculate(50.0, -8.0, 3.0, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, 0.0, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, -3.0, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, 3.0, 0.0))
        assertNull(DofCalculator.calculate(50.0, 8.0, 3.0, -0.03))

        // 非有限值
        assertNull(DofCalculator.calculate(Double.NaN, 8.0, 3.0, fx))
        assertNull(DofCalculator.calculate(50.0, Double.POSITIVE_INFINITY, 3.0, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, Double.NEGATIVE_INFINITY, fx))
        assertNull(DofCalculator.calculate(50.0, 8.0, 3.0, Double.NaN))

        // 极端但合法：300mm 对焦 0.31m 仍然有效且不产生负景深
        val edge = DofCalculator.calculate(300.0, 1.4, 0.31, fx)
        assertNotNull(edge)
        edge!!
        assertTrue(edge.nearLimitM > 0.0)
        assertTrue(edge.totalDepthM >= 0.0)
    }

    @Test
    fun `valid preset sweep never returns negative depth or out of order limits`() {
        var validCount = 0
        var invalidCount = 0
        for (format in DofFormat.entries) {
            for (focal in DofCalculator.focalPresetsMm) {
                for (aperture in DofCalculator.aperturePresets) {
                    for (focus in DofCalculator.focusPresetsM) {
                        val result = DofCalculator.calculate(focal, aperture, focus, format)
                        if (focus * 1000.0 <= focal) {
                            assertNull(result)
                            invalidCount++
                        } else {
                            assertNotNull(result)
                            result!!
                            validCount++
                            assertTrue(result.hyperfocalM > 0.0)
                            assertTrue(result.nearLimitM > 0.0)
                            assertTrue(result.nearLimitM <= focus + 1e-9)
                            assertTrue(result.totalDepthM >= 0.0)
                            if (result.farIsInfinite) {
                                assertTrue(result.totalDepthM.isInfinite())
                            } else {
                                assertTrue(result.farLimitM >= focus - 1e-9)
                                assertEquals(
                                    result.farLimitM - result.nearLimitM,
                                    result.totalDepthM,
                                    1e-9,
                                )
                            }
                        }
                    }
                }
            }
        }
        assertTrue(validCount > 0)
        assertTrue(invalidCount > 0) // 300mm 对焦 0.3m 的组合
    }

    @Test
    fun `hyperfocal follows f squared over n c plus f`() {
        val wide = DofCalculator.calculate(16.0, 22.0, 0.3, DofFormat.FX)!!
        assertEquals(0.403879, wide.hyperfocalM, 1e-5)
        assertEquals(0.173191, wide.nearLimitM, 1e-5)
        assertEquals(1.120187, wide.farLimitM, 1e-5)
        assertEquals(0.946995, wide.totalDepthM, 1e-5)

        val tele = DofCalculator.calculate(300.0, 1.4, 100.0, DofFormat.FX)!!
        assertEquals(2143.157143, tele.hyperfocalM, 1e-3)
        assertEquals(95.554182, tele.nearLimitM, 1e-4)
        assertEquals(104.879703, tele.farLimitM, 1e-4)
        assertEquals(9.325521, tele.totalDepthM, 1e-4)
    }

    @Test
    fun `distance formatting picks sensible units`() {
        assertEquals("∞", DofCalculator.formatDistance(Double.POSITIVE_INFINITY))
        assertEquals("—", DofCalculator.formatDistance(Double.NaN))
        assertEquals("—", DofCalculator.formatDistance(-1.0))
        assertEquals("5.0 cm", DofCalculator.formatDistance(0.05))
        assertEquals("45 cm", DofCalculator.formatDistance(0.45))
        assertEquals("2.34 m", DofCalculator.formatDistance(2.3379))
        assertEquals("9.99 m", DofCalculator.formatDistance(9.994))
        assertEquals("10.5 m", DofCalculator.formatDistance(10.4667))
        assertEquals("99.9 m", DofCalculator.formatDistance(99.94))
        assertEquals("123 m", DofCalculator.formatDistance(123.4))
        assertEquals("2143 m", DofCalculator.formatDistance(2143.157))

        assertEquals("3 m", DofCalculator.formatFocusMeters(3.0))
        assertEquals("0.3 m", DofCalculator.formatFocusMeters(0.3))
        assertEquals("0.35 m", DofCalculator.formatFocusMeters(0.35))
        assertEquals("2.5 m", DofCalculator.formatFocusMeters(2.5))
        assertEquals("30 m", DofCalculator.formatFocusMeters(30.0))
        assertEquals("—", DofCalculator.formatFocusMeters(Double.NaN))

        assertEquals("8", DofCalculator.formatAperture(8.0))
        assertEquals("2.8", DofCalculator.formatAperture(2.8))
        assertEquals("1.4", DofCalculator.formatAperture(1.4))
        assertEquals("50 mm", DofCalculator.formatFocalMm(50.0))
        assertEquals("0.030 mm", DofCalculator.formatCocMm(0.030))
    }

    @Test
    fun `focus slider is log scaled snapped and reversible for presets`() {
        assertEquals(0.3, DofCalculator.focusFromSlider(0.0), 1e-9)
        assertEquals(100.0, DofCalculator.focusFromSlider(1.0), 1e-9)
        assertEquals(0.3, DofCalculator.focusFromSlider(-1.0), 1e-9)
        assertEquals(100.0, DofCalculator.focusFromSlider(2.0), 1e-9)
        assertEquals(0.0, DofCalculator.focusToSlider(0.05), 1e-9)
        assertEquals(1.0, DofCalculator.focusToSlider(250.0), 1e-9)

        // 预设值可以无损往返
        for (preset in DofCalculator.focusPresetsM) {
            val t = DofCalculator.focusToSlider(preset)
            assertTrue(t in 0.0..1.0)
            assertEquals(preset, DofCalculator.focusFromSlider(t), 1e-9)
        }

        // 对数刻度：3m 应位于滑块中段偏左（而非 3% 处）
        val three = DofCalculator.focusToSlider(3.0)
        assertTrue(three > 0.3 && three < 0.5)

        // 吸附步进
        assertEquals(0.3, DofCalculator.snapFocusMeters(0.31), 1e-9)
        assertEquals(0.35, DofCalculator.snapFocusMeters(0.34), 1e-9)
        assertEquals(1.3, DofCalculator.snapFocusMeters(1.26), 1e-9)
        assertEquals(12.0, DofCalculator.snapFocusMeters(12.4), 1e-9)
        assertEquals(0.3, DofCalculator.snapFocusMeters(-5.0), 1e-9)
        assertEquals(100.0, DofCalculator.snapFocusMeters(999.0), 1e-9)

        // 单调递增
        var previous = 0.0
        for (i in 0..100) {
            val value = DofCalculator.focusFromSlider(i / 100.0)
            assertTrue(value >= previous)
            assertTrue(value in 0.3..100.0)
            previous = value
        }
    }
}
