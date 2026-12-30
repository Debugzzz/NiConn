package com.niconn.interval

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 间隔拍摄（相机内置）纯格式化 / 计算工具，不依赖 Android，便于 JVM 单测。
 */
object IntervalShootingFormat {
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

    /** 秒转时长文案，默认固定 HH:MM:SS（如相机总时长）。 */
    fun formatDurationSec(sec: Long, alwaysHours: Boolean = true): String =
        formatClockMs(sec.coerceAtLeast(0L) * 1000L, alwaysHours = alwaysHours)

    /** 秒转时长文案；未知（<= 0）时显示占位 --:--。 */
    fun formatDurationOrDash(sec: Long): String =
        if (sec > 0L) formatDurationSec(sec) else "--:--"

    /** 某时刻的本地时钟 HH:mm。 */
    fun formatClockOfDay(
        wallMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = wallMillis }
        return String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
        )
    }

    /**
     * 预计结束时刻 = 开始时刻 + 已用时间 + 预计剩余。
     * 开始时刻未知（<= 0）时返回 null。
     */
    fun estimateEndClock(
        startedAtWallMs: Long,
        elapsedMs: Long,
        remainingMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String? {
        if (startedAtWallMs <= 0L) return null
        val endWall = startedAtWallMs +
            elapsedMs.coerceAtLeast(0L) +
            remainingMs.coerceAtLeast(0L)
        return formatClockOfDay(endWall, timeZone)
    }

    /**
     * 进度比例（0..1）：
     * - COMPLETED（[completed] = true）固定为 1；
     * - 优先使用相机剩余时间：1 - remainingMs / (totalTimeSec * 1000)；
     * - 无剩余时间信息时回退到张数比例：shotsTaken / totalShots；
     * - 结果限制在 0..1。
     * [remainingMs] 传 null 表示相机未提供剩余时间信息。
     */
    fun progressFraction(
        totalTimeSec: Long,
        remainingMs: Long?,
        shotsTaken: Int,
        totalShots: Int,
        completed: Boolean = false,
    ): Float {
        if (completed) return 1f
        if (totalTimeSec > 0L && remainingMs != null) {
            val totalMs = totalTimeSec.toDouble() * 1000.0
            val fraction = 1.0 - remainingMs.toDouble() / totalMs
            if (!fraction.isNaN()) return fraction.toFloat().coerceIn(0f, 1f)
        }
        if (totalShots > 0) {
            return (shotsTaken.toDouble() / totalShots.toDouble()).toFloat().coerceIn(0f, 1f)
        }
        return 0f
    }
}

/**
 * 间隔拍摄主视觉：右侧快门光圈 + 间隔时间线点阵（纯 Compose Canvas 绘制）。
 * 默认深色机身质感，用作设置页头图背景与运行页顶部头图；
 * [light] 为 true 时切换暖白浅色版本，供工具页浅色模式卡片使用。
 */
@Composable
fun IntervalShootingHeroArt(modifier: Modifier = Modifier, light: Boolean = false) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 背景渐变：深色（炭黑 → 暖棕）/ 浅色（暖白 → 淡琥珀）
        drawRect(
            brush = if (light) {
                Brush.verticalGradient(
                    0f to Color(0xFFFFFFFF),
                    0.55f to Color(0xFFFFFBF2),
                    1f to Color(0xFFF7E8CD),
                )
            } else {
                Brush.verticalGradient(
                    0f to Color(0xFF0B0E13),
                    0.42f to Color(0xFF141922),
                    0.78f to Color(0xFF2A2118),
                    1f to Color(0xFF3E2A12),
                )
            },
            size = size,
        )

        // 右侧暖琥珀镜头光晕
        val cx = w * 0.78f
        val cy = h * 0.53f
        val glowRadius = h * 0.66f
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (light) {
                    listOf(
                        Color(0xFFFFC76A).copy(alpha = 0.42f),
                        Color(0xFFE0A030).copy(alpha = 0.15f),
                        Color.Transparent,
                    )
                } else {
                    listOf(
                        Color(0xFFFFD58A).copy(alpha = 0.42f),
                        Color(0xFFE0A030).copy(alpha = 0.16f),
                        Color.Transparent,
                    )
                },
                center = Offset(cx, cy),
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = Offset(cx, cy),
        )

        val tickMajor = if (light) Color(0xFF9A630B).copy(alpha = 0.34f) else Color.White.copy(alpha = 0.30f)
        val tickMinor = if (light) Color(0xFF9A630B).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.13f)
        val ringColor = if (light) Color(0xFF9A630B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.16f)
        val innerRingColor = if (light) Color(0xFFE0A030).copy(alpha = 0.62f) else Color(0xFFF2B64C).copy(alpha = 0.55f)
        val bladeColor = if (light) Color(0xFF9A630B).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.15f)
        val centerDotColor = if (light) Color(0xFFE0A030).copy(alpha = 0.92f) else Color(0xFFFFD58A).copy(alpha = 0.90f)
        val trackColor = if (light) Color(0xFF9A630B).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.12f)
        val dotMajorColor = if (light) Color(0xFFE0A030).copy(alpha = 0.92f) else Color(0xFFF2B64C).copy(alpha = 0.92f)
        val dotMinorColor = if (light) Color(0xFFE0A030).copy(alpha = 0.34f) else Color(0xFFF2B64C).copy(alpha = 0.34f)
        val dotTickColor = if (light) Color(0xFFE0A030).copy(alpha = 0.26f) else Color(0xFFF2B64C).copy(alpha = 0.28f)

        // 快门光圈环与刻度
        val ringRadius = h * 0.215f
        val tickCount = 24
        repeat(tickCount) { i ->
            val angle = (i * (360.0 / tickCount) - 90.0) * PI / 180.0
            val inner = ringRadius * 1.12f
            val outer = ringRadius * (if (i % 6 == 0) 1.30f else 1.21f)
            drawLine(
                color = if (i % 6 == 0) tickMajor else tickMinor,
                start = Offset(
                    cx + cos(angle).toFloat() * inner,
                    cy + sin(angle).toFloat() * inner,
                ),
                end = Offset(
                    cx + cos(angle).toFloat() * outer,
                    cy + sin(angle).toFloat() * outer,
                ),
                strokeWidth = (if (i % 6 == 0) 1.4.dp else 1.dp).toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = ringColor,
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.4.dp.toPx()),
        )
        drawCircle(
            color = innerRingColor,
            radius = ringRadius * 0.62f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.8.dp.toPx()),
        )

        // 六片快门叶片
        repeat(6) { i ->
            val angle = (i * 60.0 + 18.0) * PI / 180.0
            val inner = ringRadius * 0.30f
            val outer = ringRadius * 0.62f
            drawLine(
                color = bladeColor,
                start = Offset(
                    cx + cos(angle).toFloat() * inner,
                    cy + sin(angle).toFloat() * inner,
                ),
                end = Offset(
                    cx + cos(angle).toFloat() * outer,
                    cy + sin(angle).toFloat() * outer,
                ),
                strokeWidth = 1.1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // 中心快门亮芯
        drawCircle(
            color = centerDotColor,
            radius = ringRadius * 0.16f,
            center = Offset(cx, cy),
        )

        // 间隔时间线：右侧到左侧的点阵刻度（每个主刻度代表一次拍摄）
        val trackY = h * 0.28f
        val trackStartX = w * 0.46f
        val trackEndX = w * 0.96f
        drawLine(
            color = trackColor,
            start = Offset(trackStartX, trackY),
            end = Offset(trackEndX, trackY),
            strokeWidth = 1.dp.toPx(),
        )
        val dots = 13
        for (i in 0 until dots) {
            val t = i / (dots - 1f)
            val x = trackStartX + (trackEndX - trackStartX) * t
            val major = i % 3 == 0
            drawCircle(
                color = if (major) dotMajorColor else dotMinorColor,
                radius = (if (major) 2.4.dp else 1.4.dp).toPx(),
                center = Offset(x, trackY),
            )
            if (major) {
                drawLine(
                    color = dotTickColor,
                    start = Offset(x, trackY + 5.dp.toPx()),
                    end = Offset(x, trackY + 14.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // 右下角胶片画幅轮廓
        val frameW = w * 0.10f
        val frameH = h * 0.15f
        val frameGap = w * 0.022f
        for (i in 0 until 3) {
            val left = w * 0.60f + i * (frameW + frameGap)
            val top = h * 0.66f
            drawRoundRect(
                color = if (light) {
                    Color(0xFF9A630B).copy(alpha = 0.16f - i * 0.03f)
                } else {
                    Color.White.copy(alpha = 0.10f - i * 0.02f)
                },
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        // 左侧与底部渐隐，保证叠加标题可读
        drawRect(
            brush = if (light) {
                Brush.horizontalGradient(
                    0f to Color.White.copy(alpha = 0.92f),
                    0.55f to Color.White.copy(alpha = 0.38f),
                    1f to Color.Transparent,
                    startX = 0f,
                    endX = w * 0.80f,
                )
            } else {
                Brush.horizontalGradient(
                    0f to Color(0xFF06080C).copy(alpha = 0.86f),
                    0.55f to Color(0xFF06080C).copy(alpha = 0.32f),
                    1f to Color.Transparent,
                    startX = 0f,
                    endX = w * 0.80f,
                )
            },
            size = size,
        )
        drawRect(
            brush = if (light) {
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color(0xFFFFFBF2).copy(alpha = 0.86f),
                    startY = h * 0.46f,
                    endY = h,
                )
            } else {
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color(0xFF05070B).copy(alpha = 0.80f),
                    startY = h * 0.46f,
                    endY = h,
                )
            },
            topLeft = Offset(0f, h * 0.46f),
            size = Size(w, h * 0.54f),
        )
    }
}
