package com.niconn.tools.dof

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round

/** 画幅与对应的允许弥散圆直径（mm）。Nikon DX 约 1.5× 裁切。 */
enum class DofFormat(val cocMm: Double) {
    FX(0.030),
    DX(0.020),
}

/**
 * 景深计算结果（距离单位均为米）。
 * 远界为 [Double.POSITIVE_INFINITY] 表示景深延伸到无穷远，此时总景深同样为无穷大。
 */
data class DofResult(
    val hyperfocalM: Double,
    val nearLimitM: Double,
    val farLimitM: Double,
    val totalDepthM: Double,
) {
    val farIsInfinite: Boolean get() = farLimitM.isInfinite()
    val isInfinite: Boolean get() = totalDepthM.isInfinite()
}

/**
 * 景深 / 超焦距计算（薄透镜近似，纯 Kotlin，不依赖 Android，便于 JVM 单测）。
 *
 * 公式（f、c 单位 mm，s 为对焦距离换算为 mm）：
 * - 超焦距 H = f² / (N × c) + f
 * - 近界 Dn = s × (H - f) / (H + s - 2f)
 * - 远界 Df = s × (H - f) / (H - s)，当 s >= H 时为无穷远
 * - 总景深 = Df - Dn（远界无穷时总景深为无穷）
 */
object DofCalculator {
    const val FX_COC_MM = 0.030
    const val DX_COC_MM = 0.020
    const val MIN_FOCAL_MM = 16.0
    const val MAX_FOCAL_MM = 300.0
    const val MIN_FOCUS_M = 0.3
    const val MAX_FOCUS_M = 100.0
    const val DEFAULT_FOCAL_MM = 50.0
    const val DEFAULT_APERTURE = 8.0
    const val DEFAULT_FOCUS_M = 3.0

    val focalPresetsMm: List<Double> = listOf(16.0, 24.0, 35.0, 50.0, 85.0, 135.0, 200.0, 300.0)
    val aperturePresets: List<Double> = listOf(1.4, 2.0, 2.8, 4.0, 5.6, 8.0, 11.0, 16.0, 22.0)
    val focusPresetsM: List<Double> = listOf(0.3, 0.5, 1.0, 2.0, 3.0, 5.0, 10.0, 30.0, 100.0)

    /** 按画幅计算景深；参数非法（非正、非有限、对焦距离不大于焦距）时返回 null。 */
    fun calculate(
        focalMm: Double,
        aperture: Double,
        focusDistanceM: Double,
        format: DofFormat,
    ): DofResult? = calculate(focalMm, aperture, focusDistanceM, format.cocMm)

    /**
     * 按指定弥散圆计算景深。
     * 非法或极端输入（对焦距离 <= 焦距、非正参数、非有限值等）返回 null，
     * 保证不崩溃、不产生负景深。
     */
    fun calculate(
        focalMm: Double,
        aperture: Double,
        focusDistanceM: Double,
        cocMm: Double,
    ): DofResult? {
        if (!focalMm.isFinite() || !aperture.isFinite() || !focusDistanceM.isFinite() || !cocMm.isFinite()) {
            return null
        }
        if (focalMm <= 0.0 || aperture <= 0.0 || focusDistanceM <= 0.0 || cocMm <= 0.0) return null

        val focusMm = focusDistanceM * 1000.0
        if (!focusMm.isFinite() || focusMm <= focalMm) return null

        val hyperfocalMm = (focalMm * focalMm) / (aperture * cocMm) + focalMm
        if (!hyperfocalMm.isFinite() || hyperfocalMm <= focalMm) return null

        val nearMm = focusMm * (hyperfocalMm - focalMm) /
            (hyperfocalMm + focusMm - 2.0 * focalMm)
        val farDenominator = hyperfocalMm - focusMm
        val farInfinite = focusMm >= hyperfocalMm || farDenominator <= 0.0
        val farMm = if (farInfinite) {
            Double.POSITIVE_INFINITY
        } else {
            focusMm * (hyperfocalMm - focalMm) / farDenominator
        }

        if (!nearMm.isFinite() || nearMm <= 0.0) return null
        if (!farInfinite && (!farMm.isFinite() || farMm < nearMm)) return null

        val nearM = nearMm / 1000.0
        val farM = if (farInfinite) Double.POSITIVE_INFINITY else farMm / 1000.0
        val totalM = if (farInfinite) Double.POSITIVE_INFINITY else (farM - nearM).coerceAtLeast(0.0)

        return DofResult(
            hyperfocalM = hyperfocalMm / 1000.0,
            nearLimitM = nearM,
            farLimitM = farM,
            totalDepthM = totalM,
        )
    }

    // ---------------- 对焦距离滑块（近似对数刻度） ----------------

    /** 对焦距离（米）映射到 0..1 滑块位置。 */
    fun focusToSlider(distanceM: Double): Double {
        if (!distanceM.isFinite()) return 0.0
        val clamped = distanceM.coerceIn(MIN_FOCUS_M, MAX_FOCUS_M)
        return (ln(clamped / MIN_FOCUS_M) / ln(MAX_FOCUS_M / MIN_FOCUS_M)).coerceIn(0.0, 1.0)
    }

    /** 0..1 滑块位置映射回对焦距离（米），并按步进吸附。 */
    fun focusFromSlider(fraction: Double): Double {
        val safe = if (fraction.isFinite()) fraction else 0.0
        val t = safe.coerceIn(0.0, 1.0)
        val raw = MIN_FOCUS_M * exp(ln(MAX_FOCUS_M / MIN_FOCUS_M) * t)
        return snapFocusMeters(raw)
    }

    /**
     * 对焦距离吸附：< 1m 用 0.05m 步进，1m~10m 用 0.1m 步进，> 10m 用 1m 步进。
     */
    fun snapFocusMeters(raw: Double): Double {
        if (!raw.isFinite()) return MIN_FOCUS_M
        val clamped = raw.coerceIn(MIN_FOCUS_M, MAX_FOCUS_M)
        val step = when {
            clamped < 1.0 -> 0.05
            clamped < 10.0 -> 0.1
            else -> 1.0
        }
        val snapped = round(clamped / step) * step
        val cleaned = round(snapped * 1000.0) / 1000.0
        return cleaned.coerceIn(MIN_FOCUS_M, MAX_FOCUS_M)
    }

    // ---------------- 格式化（只输出数字与单位符号） ----------------

    /**
     * 结果距离格式化：< 1m 用 cm，< 10m 保留两位小数 m，< 100m 保留一位小数 m，
     * >= 100m 取整 m；无穷远输出 ∞；NaN/负数输出占位符。
     */
    fun formatDistance(meters: Double): String {
        if (meters.isNaN()) return "—"
        if (meters.isInfinite()) return if (meters > 0.0) "∞" else "—"
        if (meters < 0.0) return "—"
        return when {
            meters < 0.1 -> String.format(Locale.US, "%.1f cm", meters * 100.0)
            meters < 1.0 -> String.format(Locale.US, "%.0f cm", meters * 100.0)
            meters < 10.0 -> String.format(Locale.US, "%.2f m", meters)
            meters < 100.0 -> String.format(Locale.US, "%.1f m", meters)
            else -> String.format(Locale.US, "%.0f m", meters)
        }
    }

    /** 对焦距离读数（输入参数），去掉多余小数，例如 3 m / 0.3 m / 2.5 m。 */
    fun formatFocusMeters(meters: Double): String {
        if (!meters.isFinite() || meters < 0.0) return "—"
        val rounded = when {
            meters < 1.0 -> round(meters * 100.0) / 100.0
            meters < 10.0 -> round(meters * 10.0) / 10.0
            else -> round(meters)
        }
        return "${trimDecimal(rounded)} m"
    }

    fun formatAperture(aperture: Double): String {
        if (!aperture.isFinite() || aperture <= 0.0) return "—"
        return trimDecimal(round(aperture * 100.0) / 100.0)
    }

    fun formatFocalMm(focalMm: Double): String {
        if (!focalMm.isFinite() || focalMm <= 0.0) return "—"
        return "${trimDecimal(round(focalMm * 10.0) / 10.0)} mm"
    }

    fun formatCocMm(cocMm: Double): String {
        if (!cocMm.isFinite() || cocMm <= 0.0) return "—"
        return String.format(Locale.US, "%.3f mm", cocMm)
    }

    private fun trimDecimal(value: Double): String {
        val fixed = String.format(Locale.US, "%.3f", value)
        val trimmed = fixed.trimEnd('0').trimEnd('.')
        return if (trimmed.isEmpty() || trimmed == "-0") "0" else trimmed
    }
}
