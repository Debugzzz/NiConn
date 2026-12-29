package com.niconn.tools.level

import java.util.Locale
import kotlin.math.abs

/** 相机姿态方向：由 Roll 最近 90° 判断横拍或竖拍。 */
enum class CameraOrientation {
    LANDSCAPE,
    PORTRAIT,
}

/** 相机口径的 Roll 对齐状态（绿色判定）。 */
enum class RollAlignment {
    HORIZONTAL,
    VERTICAL,
    TILTED,
}

/** 俯仰 / 竖拍倾斜方向（相对水平，正值为上仰或正向偏移）。 */
enum class TiltDirection {
    UP,
    DOWN,
    FLAT,
}

/**
 * 尼康水平仪属性的纯逻辑换算（0xD067 / 0xD07D / 0xD07E）：
 * - 原始值为有符号 INT32 的 16.16 定点角度（低 16 位小数），角度 = raw / 65536.0；
 * - 0xFFFFFFFF 经有符号解码为 -1，按 raw < 0 判为无效；
 * - 相机绿色判定：角度 + 0.5 后截断小数，结果为 0 或 90 / 180 的倍数。
 *
 * 本文件不依赖 Android framework，便于 JVM 单测。
 */
object LevelAngles {
    /** 16.16 定点角度的缩放因子。 */
    const val FIXED_POINT_SCALE = 65536.0

    /** 相机无法提供 / 不可靠的原始值（有符号 INT32 下为 -1）。 */
    const val INVALID_RAW = -1L

    /**
     * 16.16 定点原始值转角度（度）。
     * null、负值（含 0xFFFFFFFF 解码得到的 -1）或按无符号表示的 0xFFFFFFFF 均视为无效。
     */
    fun rawToDegrees(raw: Long?): Double? {
        if (raw == null || raw < 0L || raw == 0xFFFFFFFFL) return null
        return raw.toDouble() / FIXED_POINT_SCALE
    }

    /**
     * Roll（0–360°）归一化为最短有符号角，范围 (-180, 180]。
     * 相机逆时针旋转角度增大，因此正值为逆时针偏移。
     */
    fun normalizeRoll(rawDegrees: Double): Double {
        if (!rawDegrees.isFinite()) return 0.0
        val wrapped = wrap(rawDegrees, 360.0)
        val signed = if (wrapped > 180.0) wrapped - 360.0 else wrapped
        return withoutNegativeZero(signed)
    }

    /**
     * Pitch / Yaw（0–360°，0° 与 180° 均为水平基准）归一化为相对水平的俯仰角，范围 [-90, 90]。
     * 例如 0° / 180° / 360° -> 0°，60° -> +60°，300° -> -60°，
     * 120°（倒置基准附近）-> -60°，356.5° -> -3.5°。
     */
    fun normalizeTilt(rawDegrees: Double): Double {
        if (!rawDegrees.isFinite()) return 0.0
        val wrapped = wrap(rawDegrees, 180.0)
        val signed = if (wrapped > 90.0) wrapped - 180.0 else wrapped
        return withoutNegativeZero(signed)
    }

    /**
     * Roll 的相机绿色判定：raw + 0.5 截断后为 90 的倍数（0 / 90 / 180 / 270）。
     * 对应各基准点 [k - 0.5, k + 0.5) 区间；跨 360 时 359.5–360 同样为绿色。
     * 例：0.49 绿、0.5 不绿、89.5 绿、359.6 绿、359.4 不绿。
     */
    fun isRollAligned(rawDegrees: Double): Boolean {
        if (!rawDegrees.isFinite()) return false
        val wrapped = wrap(rawDegrees, 360.0)
        val rounded = floorToLong(wrapped + 0.5)
        return rounded % 90L == 0L
    }

    /**
     * Pitch / Yaw 的相机绿色判定：raw + 0.5 截断后为 180 的倍数（0 / 180 / 360）。
     * 例：359.6 绿（靠近 0）、179.5 绿（靠近 180）、180.5 不绿、356.5 不绿。
     */
    fun isTiltAligned(rawDegrees: Double): Boolean {
        if (!rawDegrees.isFinite()) return false
        val wrapped = wrap(rawDegrees, 360.0)
        val rounded = floorToLong(wrapped + 0.5)
        return rounded % 180L == 0L
    }

    /**
     * 按 Roll 最近 90° 判断横拍 / 竖拍：
     * 0° / 180° 附近为横拍，90° / 270° 附近为竖拍。
     */
    fun rollOrientation(rawDegrees: Double): CameraOrientation {
        if (!rawDegrees.isFinite()) return CameraOrientation.LANDSCAPE
        val wrapped = wrap(rawDegrees, 360.0)
        val quarterTurn = floorToLong((wrapped + 45.0) / 90.0).toInt() % 4
        return if (quarterTurn % 2 == 0) CameraOrientation.LANDSCAPE else CameraOrientation.PORTRAIT
    }

    /** Roll 绿色判定与水平 / 垂直分类；未落入绿色范围返回 [RollAlignment.TILTED]。 */
    fun rollAlignment(rawDegrees: Double): RollAlignment {
        if (!isRollAligned(rawDegrees)) return RollAlignment.TILTED
        return if (rollOrientation(rawDegrees) == CameraOrientation.LANDSCAPE) {
            RollAlignment.HORIZONTAL
        } else {
            RollAlignment.VERTICAL
        }
    }

    /** 归一化俯仰角的方向：正值上仰，负值下俯，精确为 0 视为水平。 */
    fun tiltDirection(normalizedDegrees: Double): TiltDirection = when {
        !normalizedDegrees.isFinite() || normalizedDegrees == 0.0 -> TiltDirection.FLAT
        normalizedDegrees > 0.0 -> TiltDirection.UP
        else -> TiltDirection.DOWN
    }

    /**
     * 角度文案：保留 1 位小数并附 °；无效 / null 返回占位符。
     * signed=true 时非零正值带 + 号；接近 0 的负值统一显示为 0.0，避免出现 -0.0°。
     */
    fun formatAngle(
        degrees: Double?,
        signed: Boolean = false,
        placeholder: String = "--",
    ): String {
        if (degrees == null || !degrees.isFinite()) return placeholder
        val roundedTenths = Math.round(degrees * 10.0)
        val value = roundedTenths / 10.0
        val pattern = if (signed && value > 0.0) "+%.1f°" else "%.1f°"
        return String.format(Locale.US, pattern, value)
    }

    private fun wrap(degrees: Double, period: Double): Double {
        val remainder = degrees % period
        return if (remainder < 0.0) remainder + period else remainder
    }

    private fun floorToLong(value: Double): Long = kotlin.math.floor(value).toLong()

    private fun withoutNegativeZero(value: Double): Double = if (abs(value) == 0.0) 0.0 else value
}
