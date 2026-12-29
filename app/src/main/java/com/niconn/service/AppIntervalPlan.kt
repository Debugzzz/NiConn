package com.niconn.service

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** App 控制间隔拍摄的配置（不修改相机菜单参数，仅由 App 逐张触发）。 */
data class AppIntervalConfig(
    val intervalSec: Int = AppIntervalPlan.DEFAULT_INTERVAL_SEC,
    val totalShots: Int = AppIntervalPlan.DEFAULT_SHOTS,
    val fps: Int = AppIntervalPlan.DEFAULT_FPS,
    val preFocus: Boolean = true,
    val guardEnabled: Boolean = true,
    val beepEnabled: Boolean = true,
    /** 拍摄期间通过相机静音模式启用电子快门，结束后恢复原设置。 */
    val electronicShutter: Boolean = false,
) {
    val intervalMs: Long get() = intervalSec.coerceAtLeast(0).toLong() * 1000L
    val shootingDurationSec: Long get() = AppIntervalPlan.shootingDurationSec(totalShots, intervalSec)
    /** 成片时长（秒）= 张数 ÷ fps；仅作成片预估，App 控制模式仍逐张拍摄照片。 */
    val clipDurationSec: Double get() = AppIntervalPlan.clipDurationSec(totalShots, fps)
}

/** App 控制间隔拍摄的纯计算 / 格式化工具，不依赖 Android，便于 JVM 单测。 */
object AppIntervalPlan {
    const val DEFAULT_INTERVAL_SEC = 5
    const val DEFAULT_SHOTS = 720
    const val DEFAULT_FPS = 30
    const val MIN_SHOTS = 1
    const val MAX_SHOTS = 99_999
    const val MIN_INTERVAL_SEC = 1
    const val MAX_INTERVAL_SEC = 3600
    const val ESTIMATED_BYTES_PER_SHOT = 30L * 1024 * 1024

    val intervalOptionsSec = listOf(1, 2, 3, 5, 10, 15, 30, 60, 120, 300, 600)
    val fpsOptions = listOf(24, 30, 60)
    val shotPresets = listOf(10, 20, 30, 50, 100, 150, 200, 300, 500, 720, 1000, 1500, 2000, 3000, 5000)
    val durationPresetsSec: List<Long> = listOf(
        10L * 60L,
        15L * 60L,
        20L * 60L,
        30L * 60L,
        45L * 60L,
        60L * 60L,
        90L * 60L,
        120L * 60L,
        180L * 60L,
        240L * 60L,
        360L * 60L,
        480L * 60L,
        720L * 60L,
        1440L * 60L,
    )

    fun shootingDurationSec(shots: Int, intervalSec: Int): Long =
        shots.coerceAtLeast(0).toLong() * intervalSec.coerceAtLeast(0).toLong()

    /** 成片时长（秒）= 张数 ÷ fps（与旧延时摄影计划口径一致）；fps <= 0 时返回 0。 */
    fun clipDurationSec(shots: Int, fps: Int): Double =
        if (fps <= 0) 0.0 else shots.coerceAtLeast(0).toDouble() / fps.toDouble()

    /** 成片时长文案，如 "24.0 秒" / "24.0s"。 */
    fun formatClipDuration(seconds: Double, english: Boolean): String {
        val safe = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
        val text = String.format(Locale.US, "%.1f", safe)
        return if (english) "${text}s" else "$text 秒"
    }

    /** 紧凑成片时长，如 "24.0s"。 */
    fun formatClipCompact(seconds: Double): String {
        val safe = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
        return String.format(Locale.US, "%.1fs", safe)
    }

    /** 由总时长反推张数：按间隔四舍五入，并限制在 [MIN_SHOTS]..[MAX_SHOTS]。 */
    fun shotsForDurationSec(durationSec: Long, intervalSec: Int): Int {
        val interval = intervalSec.coerceAtLeast(1).toLong()
        val raw = durationSec.coerceAtLeast(0L).toDouble() / interval.toDouble()
        return raw.roundToLong().coerceIn(MIN_SHOTS.toLong(), MAX_SHOTS.toLong()).toInt()
    }

    /** 距 [durationSec] 最近的时长预设；等距时取较小预设。 */
    fun nearestDurationPresetSec(durationSec: Long): Long {
        val target = durationSec.coerceAtLeast(0L)
        var best = durationPresetsSec.first()
        var bestDiff = Long.MAX_VALUE
        for (preset in durationPresetsSec) {
            val diff = abs(preset - target)
            if (diff < bestDiff) {
                bestDiff = diff
                best = preset
            }
        }
        return best
    }

    /** 张数滚轮候选项：预设 + 当前值，去重并升序排列。 */
    fun shotWheelValues(currentShots: Int): List<Int> =
        (shotPresets + currentShots).distinct().sorted()

    fun progressFraction(shotsTaken: Int, totalShots: Int): Float {
        if (totalShots <= 0) return 0f
        return (shotsTaken.toDouble() / totalShots.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun percent(shotsTaken: Int, totalShots: Int): Int {
        if (totalShots <= 0) return 0
        return (progressFraction(shotsTaken, totalShots) * 100f).roundToInt().coerceIn(0, 100)
    }

    /**
     * 下一次拍摄倒计时占整个间隔的比例（0..1），用于环形倒计时：
     * 刚进入等待时为 1，临近拍摄时趋近 0。
     */
    fun countdownFraction(msUntilNextShot: Long, intervalMs: Long): Float {
        if (intervalMs <= 0L) return 0f
        return (msUntilNextShot.toDouble() / intervalMs.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun estimateBytes(shots: Int): Long =
        shots.coerceAtLeast(0).toLong() * ESTIMATED_BYTES_PER_SHOT

    /** >= 1 GB 保留一位小数，否则按整数 MB。 */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val gb = safe.toDouble() / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format(Locale.US, "%.1f GB", gb)
        } else {
            String.format(Locale.US, "%.0f MB", safe.toDouble() / (1024.0 * 1024.0))
        }
    }

    /** 间隔文案，如 "5 秒"/"5s"、"2 分"/"2m"、"1 分 30 秒"/"1m 30s"。 */
    fun intervalShort(sec: Int, english: Boolean): String =
        formatDurationParts(sec.coerceAtLeast(0).toLong(), english)

    /** 环形中心用的紧凑英文间隔，如 "5s"、"2m"、"1m 30s"。 */
    fun intervalCompact(sec: Int): String =
        formatDurationParts(sec.coerceAtLeast(0).toLong(), english = true)

    /**
     * 毫秒转时钟文案。默认向下取整；[roundUp] 用于剩余时间，向上取整避免还剩一点时显示 00:00。
     * [alwaysHours] 为 true 时固定 HH:MM:SS，否则超过 1 小时才显示小时。
     */
    fun formatClockMs(ms: Long, alwaysHours: Boolean = false, roundUp: Boolean = false): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L + if (roundUp && safe % 1000L > 0L) 1L else 0L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (alwaysHours || hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /** 某时刻的本地时钟 HH:mm。 */
    fun formatClockOfDay(wallMillis: Long): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = wallMillis }
        return String.format(
            Locale.US,
            "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }

    /** 预计结束时刻 = 当前时刻 + 拍摄时长（负时长按 0 处理），格式本地 HH:mm。 */
    fun formatEndClock(nowMillis: Long, durationMs: Long): String =
        formatClockOfDay(nowMillis + durationMs.coerceAtLeast(0L))

    /** 倒计时秒数，保留一位小数，如 "1.5"。 */
    fun formatCountdown(ms: Long): String =
        String.format(Locale.US, "%.1f", ms.coerceAtLeast(0L) / 1000.0)

    /** 张数文案，如 "720 张" / "720 shots"；英文单数用 "1 shot"。 */
    fun shotsLabel(shots: Int, english: Boolean): String {
        val safe = shots.coerceAtLeast(0)
        return if (english) {
            if (safe == 1) "1 shot" else "$safe shots"
        } else {
            "$safe 张"
        }
    }

    /** 时长预设文案，如 "1 小时"/"1h"、"30 分钟"/"30m"、"90 分钟"/"90m"。 */
    fun durationPresetLabel(sec: Long, english: Boolean): String {
        val safe = sec.coerceAtLeast(0L)
        return when {
            safe > 0L && safe % 3600L == 0L -> {
                val hours = safe / 3600L
                if (english) "${hours}h" else "$hours 小时"
            }
            safe > 0L && safe % 60L == 0L -> {
                val minutes = safe / 60L
                if (english) "${minutes}m" else "$minutes 分钟"
            }
            else -> formatDurationParts(safe, english)
        }
    }

    private fun formatDurationParts(seconds: Long, english: Boolean): String {
        val total = seconds.coerceAtLeast(0L)
        if (total == 0L) return if (english) "0s" else "0 秒"
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val secs = total % 60L
        val parts = ArrayList<String>(3)
        if (hours > 0L) parts += if (english) "${hours}h" else "$hours 小时"
        if (minutes > 0L) parts += if (english) "${minutes}m" else "$minutes 分"
        if (secs > 0L) parts += if (english) "${secs}s" else "$secs 秒"
        return parts.joinToString(" ")
    }
}
