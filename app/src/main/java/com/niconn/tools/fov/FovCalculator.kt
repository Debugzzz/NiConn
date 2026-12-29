package com.niconn.tools.fov

import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 传感器画幅规格（单位 mm）。
 *
 * - FX 全画幅：36 × 24 mm，对角线 √(36² + 24²) ≈ 43.27 mm，裁切系数 1.0×。
 * - Nikon DX（Z50II / Z fc / Z30 等）：23.5 × 15.7 mm，对角线 ≈ 28.26 mm，裁切系数 1.5×。
 */
enum class SensorFormat(
    val cropFactor: Double,
    val widthMm: Double,
    val heightMm: Double,
) {
    FX(cropFactor = 1.0, widthMm = 36.0, heightMm = 24.0),
    DX(cropFactor = 1.5, widthMm = 23.5, heightMm = 15.7);

    /** 传感器对角线（勾股定理）。 */
    val diagonalMm: Double get() = hypot(widthMm, heightMm)
}

/** 以 35mm 全画幅等效焦距划分的视角类型（经验阈值，仅用于直观提示）。 */
enum class FocalCategory {
    ULTRA_WIDE,
    WIDE,
    STANDARD,
    SHORT_TELE,
    TELE,
    SUPER_TELE,
}

/** 一次等效焦距 / 视角换算的完整结果（角度单位为度）。 */
data class FovResult(
    val format: SensorFormat,
    val focalLengthMm: Double,
    val equivalentFocalLengthMm: Double,
    val horizontalFovDeg: Double,
    val verticalFovDeg: Double,
    val diagonalFovDeg: Double,
)

/**
 * 等效焦距 / 视场角计算（纯 Kotlin，不依赖 Android，便于 JVM 单测）。
 *
 * 口径：
 * - 35mm 等效焦距 = 物理焦距 × 裁切系数（DX 1.5×，FX 1.0×）；
 * - 视场角 FOV = 2 × atan(传感器尺寸 / (2 × 焦距))，分别代入宽度、高度、对角线；
 * - 焦距 <= 0、NaN、Infinity 等非法输入返回 null，不抛异常。
 */
object FovCalculator {
    const val MIN_FOCAL_MM = 8
    const val MAX_FOCAL_MM = 600
    const val DEFAULT_FOCAL_MM = 16

    /** DX 常用物理焦距（mm）。 */
    val dxFocalPresetsMm: List<Int> = listOf(16, 18, 24, 35, 50, 85, 135)

    /** FX 常用物理焦距（mm）。 */
    val fxFocalPresetsMm: List<Int> = listOf(14, 16, 24, 35, 50, 85, 135, 200)

    fun focalPresets(format: SensorFormat): List<Int> =
        if (format == SensorFormat.DX) dxFocalPresetsMm else fxFocalPresetsMm

    /** 把焦距限制在可调范围内（mm，整数）。 */
    fun clampFocalMm(focalMm: Int): Int = focalMm.coerceIn(MIN_FOCAL_MM, MAX_FOCAL_MM)

    /** 35mm 等效焦距 = 物理焦距 × 画幅裁切系数。 */
    fun equivalentFocalLengthMm(focalLengthMm: Double, format: SensorFormat): Double =
        focalLengthMm * format.cropFactor

    /**
     * 视场角（度）：FOV = 2 × atan(sensorDimension / (2 × focalLength))。
     * 非法尺寸或焦距返回 0.0，避免产生 NaN / 负数。
     */
    fun fieldOfViewDeg(sensorDimensionMm: Double, focalLengthMm: Double): Double {
        if (!sensorDimensionMm.isFinite() || !focalLengthMm.isFinite()) return 0.0
        if (sensorDimensionMm <= 0.0 || focalLengthMm <= 0.0) return 0.0
        return 2.0 * atan(sensorDimensionMm / (2.0 * focalLengthMm)) * 180.0 / PI
    }

    /** 计算等效焦距与水平 / 垂直 / 对角线视场角；非法焦距返回 null。 */
    fun calculate(format: SensorFormat, focalLengthMm: Double): FovResult? {
        if (!focalLengthMm.isFinite() || focalLengthMm <= 0.0) return null
        return FovResult(
            format = format,
            focalLengthMm = focalLengthMm,
            equivalentFocalLengthMm = equivalentFocalLengthMm(focalLengthMm, format),
            horizontalFovDeg = fieldOfViewDeg(format.widthMm, focalLengthMm),
            verticalFovDeg = fieldOfViewDeg(format.heightMm, focalLengthMm),
            diagonalFovDeg = fieldOfViewDeg(format.diagonalMm, focalLengthMm),
        )
    }

    /** 按全画幅等效焦距给出直观视角分类（经验阈值）。 */
    fun categoryFor(equivalentFocalLengthMm: Double): FocalCategory = when {
        equivalentFocalLengthMm <= 20.0 -> FocalCategory.ULTRA_WIDE
        equivalentFocalLengthMm < 35.0 -> FocalCategory.WIDE
        equivalentFocalLengthMm < 70.0 -> FocalCategory.STANDARD
        equivalentFocalLengthMm < 135.0 -> FocalCategory.SHORT_TELE
        equivalentFocalLengthMm < 300.0 -> FocalCategory.TELE
        else -> FocalCategory.SUPER_TELE
    }

    // ---------------- 格式化 ----------------

    /** 去掉无意义的小数尾巴：24.0 -> "24"，23.5 -> "23.5"。 */
    fun formatCompact(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

    /** 保留一位小数：43.2666 -> "43.3"。 */
    fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    /** 焦距展示：最多保留 1 位小数并去掉 .0：24.0 -> "24"，52.5 -> "52.5"。 */
    fun formatFocal(value: Double): String =
        formatCompact((value * 10.0).roundToInt() / 10.0)

    /** 角度展示：保留 1 位小数并带度符号：72.5853 -> "72.6°"。 */
    fun formatDegrees(degrees: Double): String = String.format(Locale.US, "%.1f°", degrees)
}
