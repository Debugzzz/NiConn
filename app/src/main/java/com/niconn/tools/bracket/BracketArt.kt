package com.niconn.tools.bracket

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * 自动包围运行页顶部主视觉：
 * 深色渐变（始终深色，深浅主题下都与页面形成沉浸对比）+ 琥珀光晕 +
 * 同心圆刻度 + 三张叠放的曝光帧（欠曝 / 基准 / 过曝）。纯 Canvas 绘制，无位图资源。
 */
@Composable
fun BracketHeroArt(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 深色渐变背景 #0D1626 → #0B0E13 → #17110A
        drawRect(
            brush = Brush.linearGradient(
                0f to Color(0xFF0D1626),
                0.46f to Color(0xFF0B0E13),
                1f to Color(0xFF17110A),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            size = size,
        )
        // 对角琥珀薄雾
        drawRect(
            brush = Brush.linearGradient(
                0f to Color(0xFFE0A030).copy(alpha = 0f),
                1f to Color(0xFFE0A030).copy(alpha = 0.14f),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            size = size,
        )

        // 右侧琥珀径向光晕
        val glowCenter = Offset(w * 0.86f, h * 0.50f)
        val glowRadius = w * 0.42f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE0A030).copy(alpha = 0.20f),
                    Color(0xFFE0A030).copy(alpha = 0.05f),
                    Color.Transparent,
                ),
                center = glowCenter,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = glowCenter,
        )

        // 以 390×142 的设计坐标等比映射，并随实际高度略微下移
        val s = w / 390f
        val artOffsetY = (h - 142f * s) * 0.40f
        fun dx(v: Float): Float = v * s
        fun dy(v: Float): Float = v * s + artOffsetY

        // 同心圆环
        val ringCenter = Offset(dx(312f), dy(74f))
        listOf(28f, 48f, 70f, 96f).forEach { r ->
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = r * s,
                center = ringCenter,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        // 琥珀虚线弧
        val dash = PathEffect.dashPathEffect(floatArrayOf(34f * s, 128f * s))
        fun dashedRing(radiusDp: Float, startAngle: Float, alpha: Float) {
            val r = radiusDp * s
            drawArc(
                color = Color(0xFFE0A030).copy(alpha = alpha),
                startAngle = startAngle,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(ringCenter.x - r, ringCenter.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
            )
        }
        dashedRing(48f, -64f, 0.42f)
        dashedRing(70f, 28f, 0.42f * 0.7f)

        // 三张叠放的曝光帧：欠曝（冷蓝）/ 基准（琥珀描边）/ 过曝（暖白）
        val corner = 13f * s
        drawHeroFrame(
            pivot = Offset(dx(268f), dy(78f)),
            degrees = -9f,
            left = dx(216f),
            top = dy(42f),
            width = 96f * s,
            height = 66f * s,
            corner = corner,
            fill = Color(0xFF0C1728),
            stroke = Color(0x6189B2FF),
            sunCenter = Offset(dx(252f), dy(72f)),
            sunRadius = 6f * s,
            sunColor = Color(0x57AAC8FF),
            mountainColor = Color(0x575A78AA),
        )
        drawHeroFrame(
            pivot = Offset(dx(300f), dy(84f)),
            degrees = 0f,
            left = dx(250f),
            top = dy(50f),
            width = 96f * s,
            height = 66f * s,
            corner = corner,
            fill = Color(0xFF2A200E),
            stroke = Color(0xFFE0A030),
            sunCenter = Offset(dx(288f), dy(80f)),
            sunRadius = 7f * s,
            sunColor = Color(0xEBFFD58A),
            mountainColor = Color(0xD16B4A22),
        )
        drawHeroFrame(
            pivot = Offset(dx(332f), dy(92f)),
            degrees = 8f,
            left = dx(282f),
            top = dy(58f),
            width = 94f * s,
            height = 64f * s,
            corner = corner,
            fill = Color(0xFF3A2A16),
            stroke = Color(0x8CFFE2B0),
            sunCenter = Offset(dx(320f), dy(86f)),
            sunRadius = 8f * s,
            sunColor = Color(0xE0FFF1D6),
            mountainColor = Color(0xC78A6638),
        )

        // 底部刻度与琥珀圆点
        val tickColor = Color.White.copy(alpha = 0.24f)
        val tickWidth = 1.dp.toPx()
        listOf(
            Triple(286f, 120f, 125f),
            Triple(302f, 116f, 125f),
            Triple(318f, 113f, 125f),
            Triple(334f, 116f, 125f),
            Triple(350f, 120f, 125f),
        ).forEach { (x, y1, y2) ->
            drawLine(
                color = tickColor,
                start = Offset(dx(x), dy(y1)),
                end = Offset(dx(x), dy(y2)),
                strokeWidth = tickWidth,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = Color(0xFFE0A030),
            radius = 2.2f * s,
            center = Offset(dx(318f), dy(127f)),
        )

        // 星点
        val sparkle = Color.White.copy(alpha = 0.36f)
        listOf(
            Triple(196f, 34f, 1f),
            Triple(238f, 24f, 0.9f),
            Triple(362f, 34f, 0.9f),
            Triple(176f, 58f, 0.7f),
            Triple(366f, 56f, 0.8f),
        ).forEach { (x, y, r) ->
            drawCircle(
                color = sparkle,
                radius = r * s,
                center = Offset(dx(x), dy(y)),
            )
        }
    }
}

private fun DrawScope.drawHeroFrame(
    pivot: Offset,
    degrees: Float,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    corner: Float,
    fill: Color,
    stroke: Color,
    sunCenter: Offset,
    sunRadius: Float,
    sunColor: Color,
    mountainColor: Color,
) {
    rotate(degrees = degrees, pivot = pivot) {
        drawRoundRect(
            color = fill,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(corner, corner),
        )
        drawRoundRect(
            color = stroke,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawCircle(
            color = sunColor,
            radius = sunRadius,
            center = sunCenter,
        )
        val mountain = Path().apply {
            moveTo(left, top + height * 0.82f)
            lineTo(left + width * 0.25f, top + height * 0.55f)
            lineTo(left + width * 0.46f, top + height * 0.76f)
            lineTo(left + width * 0.67f, top + height * 0.48f)
            lineTo(left + width, top + height * 0.82f)
            close()
        }
        drawPath(mountain, mountainColor)
    }
}

/**
 * 序列胶片条中的小场景图：渐变天空 / 太阳 / 山峦剪影，按序列项类型叠加效果：
 * - 曝光：正负 EV 的明暗 / 过曝白罩；
 * - 白平衡：冷 / 暖色罩；
 * - ADL：逐级提升暗部、压平反差（示意）。
 */
@Composable
fun BracketFilmArt(
    item: BracketSequenceItem,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val horizon = h * 0.63f
        // 天空
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF1B2B4D),
                0.57f to Color(0xFF3E4F78),
                0.86f to Color(0xFFB77A71),
                1f to Color(0xFFF0A45F),
                startY = 0f,
                endY = horizon,
            ),
            size = Size(w, horizon),
        )
        // 地面
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF2A2430),
                1f to Color(0xFF12141B),
                startY = horizon,
                endY = h,
            ),
            topLeft = Offset(0f, horizon),
            size = Size(w, h - horizon),
        )

        // 太阳（暖色光晕 + 亮核）
        val sunCenter = Offset(w * 0.66f, h * 0.43f)
        val sunR = minOf(w, h) * 0.085f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFE0AD),
                    Color(0xFFFFB36B).copy(alpha = 0.85f),
                    Color(0xFFFFB36B).copy(alpha = 0.25f),
                    Color.Transparent,
                ),
                center = sunCenter,
                radius = sunR * 2.6f,
            ),
            radius = sunR * 2.6f,
            center = sunCenter,
        )
        drawCircle(
            color = Color(0xFFFFE6BE),
            radius = sunR,
            center = sunCenter,
        )

        // 山峦剪影
        val mountain = Path().apply {
            moveTo(-w * 0.05f, h * 0.82f)
            lineTo(w * 0.18f, h * 0.68f)
            lineTo(w * 0.34f, h * 0.79f)
            lineTo(w * 0.52f, h * 0.63f)
            lineTo(w * 0.68f, h * 0.77f)
            lineTo(w * 0.84f, h * 0.67f)
            lineTo(w * 1.05f, h * 0.80f)
            lineTo(w * 1.05f, h)
            lineTo(-w * 0.05f, h)
            close()
        }
        drawPath(
            path = mountain,
            brush = Brush.verticalGradient(
                0f to Color(0xFF333A50),
                1f to Color(0xFF0B0D15),
                startY = h * 0.62f,
                endY = h,
            ),
        )

        // 按包围类型叠加效果
        when (item.kind) {
            BracketType.AE -> {
                val ev = item.evOffset ?: 0.0
                if (ev > 0.0) {
                    drawRect(
                        Color(0xFFFFF5E4).copy(
                            alpha = minOf(0.45f, (ev * 0.11).toFloat()),
                        ),
                    )
                } else if (ev < 0.0) {
                    drawRect(
                        Color(0xFF05070B).copy(
                            alpha = minOf(0.72f, (abs(ev) * 0.22).toFloat()),
                        ),
                    )
                }
            }

            BracketType.WB -> {
                val offset = item.wbOffset ?: 0
                if (offset < 0) {
                    drawRect(
                        Color(0xFF4680FF).copy(
                            alpha = (0.10f + 0.05f * abs(offset)).coerceAtMost(0.42f),
                        ),
                    )
                } else if (offset > 0) {
                    drawRect(
                        Color(0xFFFFA640).copy(
                            alpha = (0.12f + 0.05f * offset).coerceAtMost(0.45f),
                        ),
                    )
                }
            }

            BracketType.ADL -> {
                // adlLevel==5（2 张时的第二张）需按所选强度（自动/低/标准/高/极高）显示，
                // 与设置页预览保持一致。
                val strength = adlStrength(item).coerceIn(0f, 4f)
                if (strength > 0f) {
                    drawRect(
                        Color.White.copy(alpha = (0.025f * strength).coerceAtMost(0.2f)),
                    )
                }
                val crisp = ((4f - strength) * 0.015f).coerceIn(0f, 0.1f)
                if (crisp > 0f) {
                    drawRect(Color.Black.copy(alpha = crisp))
                }
            }
        }
    }
}

private fun adlStrength(item: BracketSequenceItem): Float {
    val label = item.shortLabel.ifBlank { item.label }
    val lower = label.lowercase()
    val byLabel = when {
        label.contains("关闭") || lower.contains("off") -> 0f
        label.contains("极高") || lower.contains("extra") -> 4f
        label.contains("标准") || lower.contains("normal") || lower.contains("standard") -> 2f
        label.contains("低") || lower.contains("low") -> 1f
        label.contains("高") || lower.contains("high") -> 3f
        label.contains("自动") || lower.contains("auto") -> 2f
        label.contains("用户") || lower.contains("user") || lower.contains("custom") -> 2f
        else -> -1f
    }
    if (byLabel >= 0f) return byLabel
    val level = item.adlLevel ?: 0
    return level.coerceIn(0, 4).toFloat()
}
