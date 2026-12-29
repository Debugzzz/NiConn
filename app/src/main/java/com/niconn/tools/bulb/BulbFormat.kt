package com.niconn.tools.bulb

import java.util.Locale
import kotlin.math.roundToLong

/**
 * B 门 / 长曝光计时相关的纯 Kotlin 格式化与解析工具（不依赖 Android framework）。
 */
object BulbFormat {
    /** ExposureTime / ShutterSpeed 的 B 门（Bulb）枚举值。 */
    const val BULB_RAW = 0xFFFFFFFFL
    /** ExposureTime / ShutterSpeed 的 Time 枚举值。 */
    const val TIME_RAW = 0xFFFFFFFDL

    // 曝光模式（EXPOSURE_MODE 0x500E）枚举值
    const val MODE_M = 0x0001L
    const val MODE_P = 0x0002L
    const val MODE_A = 0x0003L
    const val MODE_S = 0x0004L
    const val MODE_AUTO = 0x8010L
    const val MODE_SCENE = 0x8018L
    const val MODE_U1 = 0x8050L
    const val MODE_U2 = 0x8051L
    const val MODE_U3 = 0x8052L

    const val MIN_TARGET_SECONDS = 1L
    const val MAX_TARGET_SECONDS = 3600L
    const val DEFAULT_TARGET_SECONDS = 30L
    val PRESET_SECONDS: List<Long> = listOf(5L, 10L, 15L, 30L, 60L, 120L, 300L)

    /** 计时主读数：mm:ss.t（十分之一秒，向下取整，负数按 0 处理）。 */
    fun formatClock(ms: Long): String {
        val tenths = ms.coerceAtLeast(0L) / 100L
        val minutes = tenths / 600L
        val seconds = (tenths / 10L) % 60L
        val tenth = tenths % 10L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenth)
    }

    /** 曝光时长展示：60 秒内为 "x.xs"，超过 1 分钟为 "Xm XX.Xs"。 */
    fun formatExposure(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000.0
        val minutes = (totalSeconds / 60.0).toLong()
        val seconds = totalSeconds - minutes * 60.0
        return if (minutes > 0L) {
            String.format(Locale.US, "%dm %04.1fs", minutes, seconds)
        } else {
            String.format(Locale.US, "%.1fs", seconds)
        }
    }

    /** 预设 / 目标时长标签：整分钟显示 "2m"，其余显示 "30s"。 */
    fun presetLabel(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        return if (safe > 0L && safe % 60L == 0L) {
            "${safe / 60L}m"
        } else {
            "${safe}s"
        }
    }

    /** 曝光模式原始值 → 标签（M/P/A/S/AUTO/SCENE/U1..U3，未知为 "--"）。 */
    fun modeLabel(raw: Long?): String = when (raw) {
        null -> "--"
        MODE_M -> "M"
        MODE_P -> "P"
        MODE_A -> "A"
        MODE_S -> "S"
        MODE_AUTO -> "AUTO"
        MODE_SCENE -> "SCENE"
        MODE_U1 -> "U1"
        MODE_U2 -> "U2"
        MODE_U3 -> "U3"
        else -> "--"
    }

    fun isBulbShutter(raw: Long?): Boolean = raw == BULB_RAW

    fun isTimeShutter(raw: Long?): Boolean = raw == TIME_RAW

    /**
     * 快门速度（ExposureTime 0x500D，单位 1/10000 秒）→ 相机风格文本：
     * Bulb/Time、"30s"、"1.3s"、"1/250s" 等；枚举按 1/3 档分组，分数快门吸附到最近标准档。
     */
    fun shutterLabel(raw: Long?, supportsUltraFast: Boolean = false): String {
        if (raw == null) return "--"
        if (raw == BULB_RAW) return "Bulb"
        if (raw == TIME_RAW) return "Time"
        if (raw <= 0L) return "--"
        if (raw >= 10_000L) {
            val sec = raw / 10_000.0
            return "${trimNumber(sec)}s"
        }
        val rawDenom = 10_000.0 / raw
        val standard = standardDenominators(supportsUltraFast)
        val snapped = standard.firstOrNull { it <= rawDenom + 0.01 } ?: standard.last()
        return "1/${trimNumber(snapped)}s"
    }

    /**
     * 数值快门（非 Bulb/Time）且曝光时间 ≥ 1 秒时返回四舍五入后的秒数，否则返回 null。
     * 用于「同步相机」把当前快门设为倒计时目标。
     */
    fun numericShutterSeconds(raw: Long?): Long? {
        if (raw == null || raw <= 0L) return null
        if (raw == BULB_RAW || raw == TIME_RAW) return null
        val seconds = raw / 10_000.0
        if (seconds < 1.0) return null
        return seconds.roundToLong().coerceAtLeast(1L)
    }

    private fun standardDenominators(ultraFast: Boolean): List<Double> =
        if (ultraFast) {
            listOf(
                8000.0, 6400.0, 5000.0, 4000.0, 3200.0, 2500.0, 2000.0, 1600.0, 1250.0, 1000.0,
                800.0, 640.0, 500.0, 400.0, 320.0, 250.0, 200.0, 160.0, 125.0, 100.0,
                80.0, 60.0, 50.0, 40.0, 30.0, 25.0, 20.0, 15.0, 13.0, 10.0,
                8.0, 6.0, 5.0, 4.0, 3.0, 2.5, 2.0, 1.6, 1.3,
            )
        } else {
            listOf(
                4000.0, 3200.0, 2500.0, 2000.0, 1600.0, 1250.0, 1000.0,
                800.0, 640.0, 500.0, 400.0, 320.0, 250.0, 200.0, 160.0, 125.0, 100.0,
                80.0, 60.0, 50.0, 40.0, 30.0, 25.0, 20.0, 15.0, 13.0, 10.0,
                8.0, 6.0, 5.0, 4.0, 3.0, 2.5, 2.0, 1.6, 1.3,
            )
        }

    private fun trimNumber(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
}
