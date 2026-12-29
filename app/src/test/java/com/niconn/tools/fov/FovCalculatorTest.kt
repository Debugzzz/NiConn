package com.niconn.tools.fov

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class FovCalculatorTest {

    @Test
    fun `sensor dimensions match Nikon FX and DX specs`() {
        assertEquals(1.0, SensorFormat.FX.cropFactor, 1e-9)
        assertEquals(36.0, SensorFormat.FX.widthMm, 1e-9)
        assertEquals(24.0, SensorFormat.FX.heightMm, 1e-9)
        // FX 对角线 = sqrt(36² + 24²) ≈ 43.2666 mm
        assertEquals(43.2666, SensorFormat.FX.diagonalMm, 1e-3)

        assertEquals(1.5, SensorFormat.DX.cropFactor, 1e-9)
        assertEquals(23.5, SensorFormat.DX.widthMm, 1e-9)
        assertEquals(15.7, SensorFormat.DX.heightMm, 1e-9)
        // DX 对角线 = sqrt(23.5² + 15.7²) ≈ 28.2620 mm
        assertEquals(28.2620, SensorFormat.DX.diagonalMm, 1e-3)
        assertEquals(hypot(23.5, 15.7), SensorFormat.DX.diagonalMm, 1e-9)
        assertEquals(hypot(36.0, 24.0), SensorFormat.FX.diagonalMm, 1e-9)
    }

    @Test
    fun `DX 16mm gives 24mm equivalent and expected field of view`() {
        val result = FovCalculator.calculate(SensorFormat.DX, 16.0)
        assertNotNull(result)
        result!!
        assertEquals(SensorFormat.DX, result.format)
        assertEquals(16.0, result.focalLengthMm, 1e-9)
        assertEquals(24.0, result.equivalentFocalLengthMm, 1e-9)

        // 按 23.5 × 15.7 mm（对角线 ≈ 28.2620 mm）与公式 FOV = 2·atan(d / 2f)：
        // 水平 = 2·atan(23.5 / 32) ≈ 72.5853°
        // 垂直 = 2·atan(15.7 / 32) ≈ 52.2674°
        // 对角线 = 2·atan(28.2620 / 32) ≈ 82.9011°
        assertEquals(72.6, result.horizontalFovDeg, 0.1)
        assertEquals(52.3, result.verticalFovDeg, 0.1)
        assertEquals(82.9, result.diagonalFovDeg, 0.1)
        assertEquals(72.5853, result.horizontalFovDeg, 1e-3)
        assertEquals(52.2674, result.verticalFovDeg, 1e-3)
        assertEquals(82.9011, result.diagonalFovDeg, 1e-3)
    }

    @Test
    fun `FX 50mm stays 50mm equivalent with expected field of view`() {
        val result = FovCalculator.calculate(SensorFormat.FX, 50.0)
        assertNotNull(result)
        result!!
        assertEquals(SensorFormat.FX, result.format)
        assertEquals(50.0, result.equivalentFocalLengthMm, 1e-9)

        // FX 36 × 24 mm（对角线 ≈ 43.2666 mm），50mm：
        // 水平 = 2·atan(36 / 100) ≈ 39.5978°
        // 垂直 = 2·atan(24 / 100) ≈ 26.9915°
        // 对角线 = 2·atan(43.2666 / 100) ≈ 46.7930°
        assertEquals(39.6, result.horizontalFovDeg, 0.1)
        assertEquals(27.0, result.verticalFovDeg, 0.1)
        assertEquals(46.8, result.diagonalFovDeg, 0.1)
        assertEquals(39.5978, result.horizontalFovDeg, 1e-3)
        assertEquals(26.9915, result.verticalFovDeg, 1e-3)
        assertEquals(46.7930, result.diagonalFovDeg, 1e-3)
    }

    @Test
    fun `equivalent focal length applies DX crop factor and leaves FX unchanged`() {
        assertEquals(
            24.0,
            FovCalculator.calculate(SensorFormat.DX, 16.0)!!.equivalentFocalLengthMm,
            1e-9,
        )
        assertEquals(
            52.5,
            FovCalculator.calculate(SensorFormat.DX, 35.0)!!.equivalentFocalLengthMm,
            1e-9,
        )
        assertEquals(
            202.5,
            FovCalculator.calculate(SensorFormat.DX, 135.0)!!.equivalentFocalLengthMm,
            1e-9,
        )
        assertEquals(
            35.0,
            FovCalculator.calculate(SensorFormat.FX, 35.0)!!.equivalentFocalLengthMm,
            1e-9,
        )
        assertEquals(24.0, FovCalculator.equivalentFocalLengthMm(16.0, SensorFormat.DX), 1e-9)
        assertEquals(50.0, FovCalculator.equivalentFocalLengthMm(50.0, SensorFormat.FX), 1e-9)
    }

    @Test
    fun `invalid focal lengths return null without throwing`() {
        assertNull(FovCalculator.calculate(SensorFormat.DX, 0.0))
        assertNull(FovCalculator.calculate(SensorFormat.DX, -0.0))
        assertNull(FovCalculator.calculate(SensorFormat.DX, -1.0))
        assertNull(FovCalculator.calculate(SensorFormat.FX, -50.0))
        assertNull(FovCalculator.calculate(SensorFormat.FX, Double.NaN))
        assertNull(FovCalculator.calculate(SensorFormat.FX, Double.POSITIVE_INFINITY))
        assertNull(FovCalculator.calculate(SensorFormat.FX, Double.NEGATIVE_INFINITY))
        assertNull(FovCalculator.calculate(SensorFormat.DX, Double.NaN))
    }

    @Test
    fun `field of view helper matches direct formula and guards invalid input`() {
        val expected = 2.0 * Math.atan(36.0 / (2.0 * 24.0)) * 180.0 / Math.PI
        assertEquals(expected, FovCalculator.fieldOfViewDeg(36.0, 24.0), 1e-9)

        assertEquals(0.0, FovCalculator.fieldOfViewDeg(36.0, 0.0), 0.0)
        assertEquals(0.0, FovCalculator.fieldOfViewDeg(36.0, -24.0), 0.0)
        assertEquals(0.0, FovCalculator.fieldOfViewDeg(-36.0, 24.0), 0.0)
        assertEquals(0.0, FovCalculator.fieldOfViewDeg(0.0, 24.0), 0.0)
        assertEquals(0.0, FovCalculator.fieldOfViewDeg(36.0, Double.NaN), 0.0)
        assertEquals(0.0, FovCalculator.fieldOfViewDeg(Double.POSITIVE_INFINITY, 24.0), 0.0)
    }

    @Test
    fun `field of view ordering and monotonicity hold`() {
        val wide = FovCalculator.calculate(SensorFormat.DX, 16.0)!!
        assertTrue(wide.horizontalFovDeg > wide.verticalFovDeg)
        assertTrue(wide.diagonalFovDeg > wide.horizontalFovDeg)
        assertTrue(wide.diagonalFovDeg < 180.0)

        val longer = FovCalculator.calculate(SensorFormat.DX, 32.0)!!
        assertTrue(longer.horizontalFovDeg < wide.horizontalFovDeg)
        assertTrue(longer.verticalFovDeg < wide.verticalFovDeg)
        assertTrue(longer.diagonalFovDeg < wide.diagonalFovDeg)

        // 同一物理焦距下，DX 视角小于 FX
        val dx24 = FovCalculator.calculate(SensorFormat.DX, 24.0)!!
        val fx24 = FovCalculator.calculate(SensorFormat.FX, 24.0)!!
        assertTrue(dx24.horizontalFovDeg < fx24.horizontalFovDeg)
        assertTrue(dx24.verticalFovDeg < fx24.verticalFovDeg)
        assertTrue(dx24.diagonalFovDeg < fx24.diagonalFovDeg)

        // 极长焦视角趋近 0 但不为负
        val tele = FovCalculator.calculate(SensorFormat.FX, 600.0)!!
        assertTrue(tele.horizontalFovDeg > 0.0 && tele.horizontalFovDeg < 5.0)
    }

    @Test
    fun `focal category follows full-frame equivalent ranges`() {
        assertEquals(FocalCategory.ULTRA_WIDE, FovCalculator.categoryFor(16.0))
        assertEquals(FocalCategory.ULTRA_WIDE, FovCalculator.categoryFor(20.0))
        assertEquals(FocalCategory.WIDE, FovCalculator.categoryFor(24.0))
        assertEquals(FocalCategory.WIDE, FovCalculator.categoryFor(28.0))
        assertEquals(FocalCategory.STANDARD, FovCalculator.categoryFor(50.0))
        assertEquals(FocalCategory.SHORT_TELE, FovCalculator.categoryFor(85.0))
        assertEquals(FocalCategory.TELE, FovCalculator.categoryFor(135.0))
        assertEquals(FocalCategory.TELE, FovCalculator.categoryFor(200.0))
        assertEquals(FocalCategory.SUPER_TELE, FovCalculator.categoryFor(300.0))
        assertEquals(FocalCategory.SUPER_TELE, FovCalculator.categoryFor(600.0))

        // DX 16mm ≈ FX 24mm 广角；DX 35mm ≈ FX 52.5mm 标准
        val dx16 = FovCalculator.calculate(SensorFormat.DX, 16.0)!!
        assertEquals(FocalCategory.WIDE, FovCalculator.categoryFor(dx16.equivalentFocalLengthMm))
        val dx35 = FovCalculator.calculate(SensorFormat.DX, 35.0)!!
        assertEquals(FocalCategory.STANDARD, FovCalculator.categoryFor(dx35.equivalentFocalLengthMm))
    }

    @Test
    fun `formatting trims focal decimals and keeps one decimal for degrees`() {
        assertEquals("24", FovCalculator.formatFocal(24.0))
        assertEquals("52.5", FovCalculator.formatFocal(52.5))
        assertEquals("202.5", FovCalculator.formatFocal(202.5))
        assertEquals("16", FovCalculator.formatFocal(16.04))
        assertEquals("16.1", FovCalculator.formatFocal(16.06))

        assertEquals("72.6°", FovCalculator.formatDegrees(72.5853))
        assertEquals("52.3°", FovCalculator.formatDegrees(52.2674))
        assertEquals("82.9°", FovCalculator.formatDegrees(82.9011))
        assertEquals("39.6°", FovCalculator.formatDegrees(39.5978))
        assertEquals("27.0°", FovCalculator.formatDegrees(26.9915))
        assertEquals("46.8°", FovCalculator.formatDegrees(46.7930))

        assertEquals("28.3", FovCalculator.formatOneDecimal(SensorFormat.DX.diagonalMm))
        assertEquals("43.3", FovCalculator.formatOneDecimal(SensorFormat.FX.diagonalMm))
        assertEquals("23.5", FovCalculator.formatCompact(23.5))
        assertEquals("36", FovCalculator.formatCompact(36.0))
        assertEquals("24", FovCalculator.formatCompact(24.0))
    }

    @Test
    fun `presets and clamping stay inside adjustable range`() {
        assertEquals(16, FovCalculator.DEFAULT_FOCAL_MM)

        val dxPresets = FovCalculator.focalPresets(SensorFormat.DX)
        val fxPresets = FovCalculator.focalPresets(SensorFormat.FX)
        assertTrue(dxPresets.isNotEmpty())
        assertTrue(fxPresets.isNotEmpty())
        assertTrue(dxPresets.contains(16))
        assertTrue(fxPresets.contains(24))
        (dxPresets + fxPresets).forEach {
            assertTrue(it in FovCalculator.MIN_FOCAL_MM..FovCalculator.MAX_FOCAL_MM)
        }

        assertEquals(FovCalculator.MIN_FOCAL_MM, FovCalculator.clampFocalMm(1))
        assertEquals(FovCalculator.MIN_FOCAL_MM, FovCalculator.clampFocalMm(-100))
        assertEquals(FovCalculator.MAX_FOCAL_MM, FovCalculator.clampFocalMm(9999))
        assertEquals(50, FovCalculator.clampFocalMm(50))

        // 默认参数合法且可计算
        assertNotNull(
            FovCalculator.calculate(SensorFormat.DX, FovCalculator.DEFAULT_FOCAL_MM.toDouble()),
        )
    }
}
