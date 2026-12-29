package com.niconn.tools.nd

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** 相机快门速度（分子 / 分母，单位秒），标签如 "1/125s"、"8s"。 */
data class ShutterSpeed(val numerator: Int, val denominator: Int) {
    val seconds: Double get() = numerator.toDouble() / denominator.toDouble()

    val label: String
        get() = if (denominator == 1) "${numerator}s" else "$numerator/${denominator}s"
}

/** ND 减光镜预设：展示标签（如 ND1000）与倍率。 */
data class NdPreset(val label: String, val multiplier: Double) {
    /** 减光档数 = log2(倍率)。ND1000 标称 10 档，实际约为 9.97 档。 */
    val stops: Double get() = NdCalculator.stopsForMultiplier(multiplier)
}

/** 输入非法时的原因，便于界面给出明确提示。 */
enum class NdInputError {
    INVALID_MULTIPLIER,
    INVALID_SHUTTER,
    OUT_OF_RANGE,
}

/** 一次成功的 ND 长曝光换算结果。 */
data class NdExposure(
    val rawSeconds: Double,
    val multiplier: Double,
    /** 减光档数 = log2(multiplier)。 */
    val stops: Double,
    /** 加镜后的准确快门时间（秒）。 */
    val exposureSeconds: Double,
    /** 最接近的整档标准快门（1/8000s ~ 30s）；长曝光时落在 30s。 */
    val nearestStandard: ShutterSpeed,
    /** 曝光时间超过 30 秒，需要 B 门。 */
    val bulbRequired: Boolean,
)

/** 换算结果：成功或带原因的非法输入。 */
sealed interface NdCalcResult {
    data class Success(val exposure: NdExposure) : NdCalcResult
    data class Invalid(val error: NdInputError) : NdCalcResult
}

/** 曝光时长的展示口径（单位符号由界面按语言拼装）。 */
sealed interface NdTimeDisplay {
    /** 小于 1 秒：分数形式，如 "1/125s"、"1/15.6s"。 */
    data class Fraction(val text: String) : NdTimeDisplay

    /** 1 ~ 60 秒：整数或一位小数，如 "8s"、"1.1s"、"60s"。 */
    data class Seconds(val text: String) : NdTimeDisplay

    /** 超过 60 秒：分 + 秒（四舍五入到整秒，自动进位）。 */
    data class MinutesSeconds(val minutes: Long, val seconds: Int) : NdTimeDisplay
}

/**
 * ND 长曝光计算器（纯 Kotlin，不依赖 Android，便于 JVM 单测）。
 *
 * 口径：
 * - 新快门 = 原始快门 × ND 倍率（ND 倍率 = 2^档数）；
 * - 结果 > 30 秒时标记需要 B 门；
 * - 「最接近标准快门」在整档快门表中按档位距离 |log2(候选 / 结果)| 取最近项，
 *   结果超过 30 秒时自然落在 30s。
 */
object NdCalculator {
    const val BULB_THRESHOLD_SECONDS = 30.0

    private const val EPSILON = 1e-9
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_MINUTE_TENTHS = 600

    /** 常用 ND 减光镜快捷倍率。 */
    val ndPresets: List<NdPreset> = listOf(
        NdPreset("ND2", 2.0),
        NdPreset("ND4", 4.0),
        NdPreset("ND8", 8.0),
        NdPreset("ND16", 16.0),
        NdPreset("ND32", 32.0),
        NdPreset("ND64", 64.0),
        NdPreset("ND128", 128.0),
        NdPreset("ND256", 256.0),
        NdPreset("ND512", 512.0),
        NdPreset("ND1000", 1000.0),
    )

    /** 常用整档快门速度（1/8000s ~ 30s），同时作为「最接近标准快门」的候选表。 */
    val shutterPresets: List<ShutterSpeed> = listOf(
        ShutterSpeed(1, 8000),
        ShutterSpeed(1, 4000),
        ShutterSpeed(1, 2000),
        ShutterSpeed(1, 1000),
        ShutterSpeed(1, 500),
        ShutterSpeed(1, 250),
        ShutterSpeed(1, 125),
        ShutterSpeed(1, 60),
        ShutterSpeed(1, 30),
        ShutterSpeed(1, 15),
        ShutterSpeed(1, 8),
        ShutterSpeed(1, 4),
        ShutterSpeed(1, 2),
        ShutterSpeed(1, 1),
        ShutterSpeed(2, 1),
        ShutterSpeed(4, 1),
        ShutterSpeed(8, 1),
        ShutterSpeed(15, 1),
        ShutterSpeed(30, 1),
    )

    /** 默认原始快门：1/125s。 */
    val defaultRawShutter: ShutterSpeed get() = ShutterSpeed(1, 125)

    /** 默认 ND 预设：ND1000（配合 1/125s 得 8s）。 */
    val defaultNdPreset: NdPreset get() = ndPresets.first { it.label == "ND1000" }

    /** 减光档数 = log2(倍率)。 */
    fun stopsForMultiplier(multiplier: Double): Double = log2(multiplier)

    /**
     * 计算加镜后的快门。
     *
     * 校验顺序：倍率（必须为有限正数）→ 原始快门（必须为有限正数）→ 乘积是否溢出。
     */
    fun calculate(rawSeconds: Double, multiplier: Double): NdCalcResult {
        if (!multiplier.isFinite() || multiplier <= 0.0) {
            return NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER)
        }
        if (!rawSeconds.isFinite() || rawSeconds <= 0.0) {
            return NdCalcResult.Invalid(NdInputError.INVALID_SHUTTER)
        }
        val exposure = rawSeconds * multiplier
        if (!exposure.isFinite() || exposure <= 0.0) {
            return NdCalcResult.Invalid(NdInputError.OUT_OF_RANGE)
        }
        return NdCalcResult.Success(
            NdExposure(
                rawSeconds = rawSeconds,
                multiplier = multiplier,
                stops = stopsForMultiplier(multiplier),
                exposureSeconds = exposure,
                nearestStandard = nearestStandard(exposure),
                bulbRequired = exposure > BULB_THRESHOLD_SECONDS + EPSILON,
            ),
        )
    }

    fun calculate(raw: ShutterSpeed, multiplier: Double): NdCalcResult =
        calculate(raw.seconds, multiplier)

    fun calculate(raw: ShutterSpeed, preset: NdPreset): NdCalcResult =
        calculate(raw.seconds, preset.multiplier)

    /**
     * 按档位距离找最接近的标准整档快门。
     * 入参应来自合法换算结果（正有限数）；非法值防御性返回 30s。
     */
    fun nearestStandard(exposureSeconds: Double): ShutterSpeed {
        if (!exposureSeconds.isFinite() || exposureSeconds <= 0.0) return shutterPresets.last()
        val target = log2(exposureSeconds)
        return shutterPresets.minByOrNull { abs(log2(it.seconds) - target) } ?: shutterPresets.last()
    }

    // ---------------- 格式化 ----------------

    /**
     * 档数文案（不含单位）：四舍五入到一位小数，整数省去 ".0"。
     * 例：9.9658 → "10"；6.5 → "6.5"；6.6439 → "6.6"。
     */
    fun formatStopsNumber(stops: Double): String {
        if (!stops.isFinite()) return "0"
        val tenths = (stops * 10.0).roundToInt()
        return if (tenths % 10 == 0) {
            (tenths / 10).toString()
        } else {
            String.format(Locale.US, "%.1f", tenths / 10.0)
        }
    }

    /**
     * 曝光时长展示：
     * - 按一位小数四舍五入后 < 1s → 分数（"1/125s"、"1/15.6s"，分母 ≥ 100 取整，否则保留一位小数）；
     * - 1s ~ 60s → 整数或一位小数（"8s"、"1.1s"、"60s"）；
     * - > 60s → 分 + 秒（秒四舍五入到整数，自动进位）。
     * 非法入参（≤ 0 / NaN / ∞）防御性返回 "-"。
     */
    fun formatExposure(seconds: Double): NdTimeDisplay {
        if (!seconds.isFinite() || seconds <= 0.0) return NdTimeDisplay.Seconds("-")
        val tenths = (seconds * 10.0).roundToInt()
        return when {
            tenths < 10 -> NdTimeDisplay.Fraction(fractionText(seconds))
            tenths <= SECONDS_PER_MINUTE_TENTHS -> {
                val text = if (tenths % 10 == 0) {
                    "${tenths / 10}s"
                } else {
                    String.format(Locale.US, "%.1fs", tenths / 10.0)
                }
                NdTimeDisplay.Seconds(text)
            }
            else -> {
                val totalSeconds = seconds.roundToLong().coerceAtLeast(0L)
                NdTimeDisplay.MinutesSeconds(
                    minutes = totalSeconds / SECONDS_PER_MINUTE,
                    seconds = (totalSeconds % SECONDS_PER_MINUTE).toInt(),
                )
            }
        }
    }

    /** 小于 1 秒的分数表示：1 / 分母。 */
    private fun fractionText(seconds: Double): String {
        val denominator = 1.0 / seconds
        return if (denominator >= 100.0) {
            "1/${denominator.roundToLong()}s"
        } else {
            val tenths = (denominator * 10.0).roundToInt()
            val formatted = if (tenths % 10 == 0) {
                (tenths / 10).toString()
            } else {
                String.format(Locale.US, "%.1f", tenths / 10.0)
            }
            "1/${formatted}s"
        }
    }
}
