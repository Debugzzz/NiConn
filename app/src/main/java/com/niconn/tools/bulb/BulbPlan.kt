package com.niconn.tools.bulb

/** 长曝光计时相关的纯逻辑计划/决策。 */
object BulbPlan {
    /** 目标时长限制在 1..3600 秒。 */
    fun clampTargetSeconds(seconds: Long): Long =
        seconds.coerceIn(BulbFormat.MIN_TARGET_SECONDS, BulbFormat.MAX_TARGET_SECONDS)

    /**
     * 「同步相机」的目标时长决策：
     * 1. 相机剩余曝光秒数 > 0 时优先采用；
     * 2. 否则取当前 ExposureTime 的数值快门（非 Bulb/Time 且 ≥ 1 秒）；
     * 3. 否则返回 null（调用方提示「相机当前快门不是长曝光」）。
     */
    fun syncTargetSeconds(remainingExposureSec: Long?, shutterRaw: Long?): Long? {
        val remaining = remainingExposureSec?.takeIf { it > 0L }
        if (remaining != null) return clampTargetSeconds(remaining)
        val seconds = BulbFormat.numericShutterSeconds(shutterRaw) ?: return null
        return clampTargetSeconds(seconds)
    }

    fun isLongExposureShutter(shutterRaw: Long?): Boolean =
        BulbFormat.numericShutterSeconds(shutterRaw) != null
}
