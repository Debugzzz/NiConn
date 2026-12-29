package com.niconn.tools.storage

import java.util.Locale
import kotlin.math.roundToLong

/**
 * 存储 / 续航估算的纯 Kotlin 计算核心（不依赖 Android，便于 JVM 单测）。
 *
 * 口径（与界面显示一致）：
 * - 容量与单张大小按 1024 进制换算（1 GB = 1024 MB，1 MB = 1024 KB）；
 * - 可拍张数 = 可用容量 ÷ 单张大小，向下取整；
 * - 可拍时长 = 可拍张数 × 拍摄间隔（理论值，不含对焦与写入耗时）；
 * - 续航张数为粗略估算，假设见 [SHOTS_PER_BATTERY_PERCENT]。
 */
object StorageEstimator {
    const val BYTES_PER_KB = 1024L
    const val BYTES_PER_MB = 1024L * 1024L
    const val BYTES_PER_GB = 1024L * 1024L * 1024L

    const val DEFAULT_SHOT_MB = 30
    const val MIN_SHOT_MB = 5
    const val MAX_SHOT_MB = 80

    const val DEFAULT_CAPACITY_GB = 32
    /** 手动输入容量的上限（4 TB），避免极端输入产生无意义的超大数字。 */
    const val MAX_CAPACITY_GB = 4096.0

    const val DEFAULT_INTERVAL_SEC = 5
    val INTERVAL_OPTIONS_SEC: List<Int> = listOf(1, 2, 5, 10, 30, 60)

    /**
     * 续航估算假设：每 1% 电量约可拍 3 张（满电约 300 张）。
     *
     * 依据：Z50II 的 EN-EL25a 电池 CIPA 标称约 250（取景器）/ 320（屏幕）张，
     * 取中间量级并取整。实际张数受实时取景、回放、Wi-Fi 传输、屏幕亮度、温度
     * 与电池老化影响很大，这里只给出量级参考，不代表相机精确剩余张数。
     */
    const val SHOTS_PER_BATTERY_PERCENT = 3

    /** 满电（100%）时的估算张数。 */
    const val FULL_BATTERY_SHOTS = 100 * SHOTS_PER_BATTERY_PERCENT

    /** 图像格式及 Z50II 24MP 下的默认单张大小（MB）。 */
    enum class CaptureFormat(val label: String, val defaultShotMb: Int) {
        RAW_PLUS_JPG("RAW+JPG", 30),
        RAW("RAW", 24),
        JPG("JPG", 9);

        val defaultShotBytes: Long get() = defaultShotMb.toLong() * StorageEstimator.BYTES_PER_MB
    }

    /** 一次估算的完整结果；[shots] 向下取整，[usedBytes] = shots × bytesPerShot。 */
    data class StorageEstimate(
        val format: CaptureFormat,
        val bytesPerShot: Long,
        val capacityBytes: Long,
        val intervalSec: Int,
        val shots: Long,
        val durationSec: Long,
        val usedBytes: Long,
        val remainingBytes: Long,
        val usedFraction: Float,
        val fitsAtLeastOne: Boolean,
    )

    /** 时长拆解（供界面按语言拼接文案）。 */
    data class DurationParts(
        val hours: Long,
        val minutes: Int,
        val seconds: Int,
        val totalSeconds: Long,
    )

    /**
     * 核心估算。所有非法输入（容量 / 单张 / 间隔 <= 0）均安全归零处理，不会除零或崩溃。
     *
     * @param format 当前所选格式（仅随结果透传，便于界面引用）
     * @param bytesPerShot 单张占用字节数（用户微调后的实际值）
     * @param capacityBytes 可用容量字节数
     * @param intervalSec 拍摄间隔（秒），<= 0 时拍摄时长按 0 计
     */
    fun estimate(
        format: CaptureFormat,
        bytesPerShot: Long,
        capacityBytes: Long,
        intervalSec: Int = DEFAULT_INTERVAL_SEC,
    ): StorageEstimate {
        val capacity = capacityBytes.coerceAtLeast(0L)
        val shotBytes = bytesPerShot.coerceAtLeast(0L)
        val interval = intervalSec.coerceAtLeast(0)
        val shots = if (capacity > 0L && shotBytes > 0L) capacity / shotBytes else 0L
        // 向下取整保证 shots * shotBytes <= capacity，乘积不会溢出
        val used = if (shots > 0L) shots * shotBytes else 0L
        val remaining = (capacity - used).coerceAtLeast(0L)
        val duration = saturatingMultiply(shots, interval.toLong())
        val fraction = if (capacity > 0L) {
            (used.toDouble() / capacity.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        return StorageEstimate(
            format = format,
            bytesPerShot = shotBytes,
            capacityBytes = capacity,
            intervalSec = interval,
            shots = shots,
            durationSec = duration,
            usedBytes = used,
            remainingBytes = remaining,
            usedFraction = fraction,
            fitsAtLeastOne = shots >= 1L,
        )
    }

    // ---------------- 单位换算 ----------------

    fun mbToBytes(mb: Int): Long = mb.coerceAtLeast(0).toLong() * BYTES_PER_MB

    /** GB → 字节（1024 进制）；非正数 / NaN 返回 0，超过 [MAX_CAPACITY_GB] 按上限截断。 */
    fun gbToBytes(gb: Double): Long {
        if (gb.isNaN() || gb <= 0.0) return 0L
        val safe = gb.coerceAtMost(MAX_CAPACITY_GB)
        return (safe * BYTES_PER_GB.toDouble()).roundToLong().coerceAtLeast(0L)
    }

    fun bytesToGb(bytes: Long): Double = bytes.coerceAtLeast(0L).toDouble() / BYTES_PER_GB.toDouble()

    /**
     * 把相机剩余字节格式化为适合回填输入框的 GB 文本：
     * >= 10 GB 保留至多一位小数，< 10 GB 保留至多两位小数（避免小容量被四舍五入成 0），去掉末尾多余的 0。
     */
    fun formatGbInput(bytes: Long): String {
        if (bytes <= 0L) return "0"
        val gb = bytesToGb(bytes)
        val useTwoDecimals = gb < 10.0
        val rounded = if (useTwoDecimals) {
            (gb * 100.0).roundToLong() / 100.0
        } else {
            (gb * 10.0).roundToLong() / 10.0
        }
        val text = String.format(Locale.US, if (useTwoDecimals) "%.2f" else "%.1f", rounded)
        return trimDecimalZeros(text)
    }

    /** 解析容量输入（GB）；空串、非法文本或非正数返回 null。 */
    fun parseCapacityGb(text: String): Double? =
        text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }

    /**
     * 清洗容量输入框文本：仅保留数字与一个小数点，整数最多 4 位、小数最多 2 位。
     * 空串保持空串；仅有小数点时补成 "0."。
     */
    fun sanitizeCapacityInput(raw: String): String {
        val filtered = raw.filter { it in '0'..'9' || it == '.' }
        val firstDot = filtered.indexOf('.')
        val intRaw = if (firstDot >= 0) filtered.substring(0, firstDot) else filtered
        val fracRaw = if (firstDot >= 0) filtered.substring(firstDot + 1).filter { it in '0'..'9' } else ""
        val trimmedInt = intRaw.trimStart('0').take(4)
        val intPart = when {
            trimmedInt.isNotEmpty() -> trimmedInt
            intRaw.isNotEmpty() || firstDot >= 0 -> "0"
            else -> ""
        }
        val fracPart = fracRaw.take(2)
        return when {
            firstDot < 0 -> intPart
            fracPart.isEmpty() -> "$intPart."
            else -> "$intPart.$fracPart"
        }
    }

    // ---------------- 续航估算 ----------------

    /** 电量合法范围 0..100；越界或 null 视为无有效电量。 */
    fun normalizeBatteryPercent(value: Int?): Int? = value?.takeIf { it in 0..100 }

    /** 按 [SHOTS_PER_BATTERY_PERCENT] 粗算可拍张数；电量缺失或越界返回 null。 */
    fun batteryShots(value: Int?): Int? =
        normalizeBatteryPercent(value)?.let { it * SHOTS_PER_BATTERY_PERCENT }

    // ---------------- 格式化 ----------------

    /** 与工具页同风格的容量展示：>= 1 GB 保留一位小数，否则按整数 MB。 */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val gb = safe / BYTES_PER_GB.toDouble()
        return if (gb >= 1.0) {
            String.format(Locale.US, "%.1f GB", gb)
        } else {
            String.format(Locale.US, "%.0f MB", safe / BYTES_PER_MB.toDouble())
        }
    }

    /** 千分位张数，如 1,092。 */
    fun formatShots(shots: Long): String = String.format(Locale.US, "%,d", shots.coerceAtLeast(0L))

    fun durationParts(seconds: Long): DurationParts {
        val safe = seconds.coerceAtLeast(0L)
        return DurationParts(
            hours = safe / 3600L,
            minutes = ((safe % 3600L) / 60L).toInt(),
            seconds = (safe % 60L).toInt(),
            totalSeconds = safe,
        )
    }

    private fun trimDecimalZeros(text: String): String =
        if (!text.contains('.')) text else text.trimEnd('0').trimEnd('.')

    private fun saturatingMultiply(a: Long, b: Long): Long {
        if (a <= 0L || b <= 0L) return 0L
        return if (a > Long.MAX_VALUE / b) Long.MAX_VALUE else a * b
    }
}
