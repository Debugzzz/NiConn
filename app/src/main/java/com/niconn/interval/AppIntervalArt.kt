package com.niconn.interval

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap

/**
 * App 控制间隔拍摄设置页主视觉：深蓝星空、右侧暖色落日、层叠山影与水面倒影。
 * 纯 Compose Canvas 绘制，不依赖位图资源。
 */
@Composable
fun AppIntervalHeroArt(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 深蓝夜空渐变
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF040A18),
                0.28f to Color(0xFF08152D),
                0.52f to Color(0xFF122344),
                0.70f to Color(0xFF24304C),
                0.82f to Color(0xFF4A3A3F),
                1f to Color(0xFF0A111F),
            ),
            size = size,
        )

        // 太阳位置：右侧居中（73% 宽，52% 高）
        val sunX = w * 0.73f
        val sunY = h * 0.52f

        // 大范围暖色光晕
        val haloRadius = h * 0.64f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFCF80).copy(alpha = 0.50f),
                    Color(0xFFFF9A4A).copy(alpha = 0.26f),
                    Color(0xFFFF7B34).copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = Offset(sunX, sunY),
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = Offset(sunX, sunY),
        )

        // 小星星
        repeat(46) { i ->
            val fx = ((i * 37 + 11) % 103) / 103f
            val fy = ((i * 47 + 7) % 44) / 100f
            val twinkle = 0.28f + (i % 5) * 0.11f
            val radius = h * (0.0014f + (i % 3) * 0.0009f)
            drawCircle(
                color = Color(0xFFEAF2FF).copy(alpha = twinkle),
                radius = radius,
                center = Offset(w * fx, h * fy),
            )
        }

        // 几颗十字星芒
        val sparkles = listOf(
            0.11f to 0.18f,
            0.24f to 0.10f,
            0.39f to 0.22f,
            0.53f to 0.13f,
            0.86f to 0.20f,
            0.94f to 0.34f,
            0.61f to 0.32f,
        )
        sparkles.forEach { (fx, fy) ->
            val cx = w * fx
            val cy = h * fy
            val arm = h * 0.018f
            val color = Color(0xFFF4F8FF).copy(alpha = 0.64f)
            drawLine(
                color = color,
                start = Offset(cx - arm, cy),
                end = Offset(cx + arm, cy),
                strokeWidth = h * 0.0022f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(cx, cy - arm),
                end = Offset(cx, cy + arm),
                strokeWidth = h * 0.0022f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = color,
                radius = h * 0.0036f,
                center = Offset(cx, cy),
            )
        }

        // 大而柔和的太阳：奶油色核心 + 橙色光晕
        val sunRadius = h * 0.19f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF8E3).copy(alpha = 0.98f),
                    Color(0xFFFFE3A6).copy(alpha = 0.92f),
                    Color(0xFFFFC56C).copy(alpha = 0.72f),
                    Color(0xFFFF9B45).copy(alpha = 0.34f),
                    Color(0xFFFF7A2F).copy(alpha = 0.0f),
                ),
                center = Offset(sunX, sunY),
                radius = sunRadius,
            ),
            radius = sunRadius,
            center = Offset(sunX, sunY),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFDF2).copy(alpha = 0.95f),
                    Color(0xFFFFEAB8).copy(alpha = 0.55f),
                    Color.Transparent,
                ),
                center = Offset(sunX, sunY),
                radius = h * 0.095f,
            ),
            radius = h * 0.095f,
            center = Offset(sunX, sunY),
        )

        // 远山（深蓝）
        val backRidge = Path().apply {
            moveTo(0f, h * 0.64f)
            lineTo(w * 0.10f, h * 0.52f)
            lineTo(w * 0.20f, h * 0.60f)
            lineTo(w * 0.31f, h * 0.47f)
            lineTo(w * 0.43f, h * 0.61f)
            lineTo(w * 0.55f, h * 0.55f)
            lineTo(w * 0.67f, h * 0.65f)
            lineTo(w * 0.79f, h * 0.63f)
            lineTo(w * 0.90f, h * 0.50f)
            lineTo(w, h * 0.58f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = backRidge,
            brush = Brush.verticalGradient(
                0f to Color(0xFF203253),
                1f to Color(0xFF0E1930),
                startY = h * 0.45f,
                endY = h * 0.86f,
            ),
        )

        // 中景山影
        val midRidge = Path().apply {
            moveTo(0f, h * 0.72f)
            lineTo(w * 0.08f, h * 0.62f)
            lineTo(w * 0.18f, h * 0.69f)
            lineTo(w * 0.29f, h * 0.60f)
            lineTo(w * 0.40f, h * 0.70f)
            lineTo(w * 0.52f, h * 0.64f)
            lineTo(w * 0.64f, h * 0.73f)
            lineTo(w * 0.76f, h * 0.67f)
            lineTo(w * 0.86f, h * 0.70f)
            lineTo(w * 0.94f, h * 0.62f)
            lineTo(w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = midRidge,
            brush = Brush.verticalGradient(
                0f to Color(0xFF121F38),
                1f to Color(0xFF070D1B),
                startY = h * 0.58f,
                endY = h * 0.88f,
            ),
        )

        // 近景山脊
        val frontRidge = Path().apply {
            moveTo(0f, h * 0.83f)
            lineTo(w * 0.13f, h * 0.77f)
            lineTo(w * 0.26f, h * 0.83f)
            lineTo(w * 0.40f, h * 0.76f)
            lineTo(w * 0.54f, h * 0.84f)
            lineTo(w * 0.68f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.83f)
            lineTo(w * 0.93f, h * 0.78f)
            lineTo(w, h * 0.81f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = frontRidge, color = Color(0xFF050913))

        // 底部水面 + 太阳下方垂直暖色倒影
        val waterTop = h * 0.82f
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF0B1528).copy(alpha = 0.96f),
                1f to Color(0xFF03060E),
                startY = waterTop,
                endY = h,
            ),
            topLeft = Offset(0f, waterTop),
            size = Size(w, h - waterTop),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFC46B).copy(alpha = 0.34f),
                    Color(0xFFFF8A3C).copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = Offset(sunX, waterTop),
                radius = w * 0.24f,
            ),
            radius = w * 0.24f,
            center = Offset(sunX, waterTop),
        )
        repeat(8) { i ->
            val t = i / 7f
            val y = h * (0.835f + t * 0.165f)
            val halfWidth = w * (0.022f + t * 0.050f) * (0.75f + (i % 3) * 0.16f)
            val alpha = (0.46f - t * 0.30f).coerceAtLeast(0.07f)
            val thickness = h * (0.005f + t * 0.004f)
            drawLine(
                color = Color(0xFFFFC46B).copy(alpha = alpha),
                start = Offset(sunX - halfWidth, y),
                end = Offset(sunX + halfWidth, y),
                strokeWidth = thickness,
                cap = StrokeCap.Round,
            )
        }

        // 左侧与底部压暗，保证叠加文字与统计卡可读
        drawRect(
            brush = Brush.horizontalGradient(
                0f to Color(0xFF02050C).copy(alpha = 0.74f),
                0.52f to Color(0xFF02050C).copy(alpha = 0.26f),
                1f to Color.Transparent,
                startX = 0f,
                endX = w * 0.88f,
            ),
            size = size,
        )
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF030710).copy(alpha = 0.30f),
                0.30f to Color.Transparent,
                0.60f to Color.Transparent,
                1f to Color(0xFF02050B).copy(alpha = 0.68f),
            ),
            size = size,
        )
    }
}
