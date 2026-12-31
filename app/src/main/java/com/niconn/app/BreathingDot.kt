package com.niconn.app

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 呼吸状态点：实心核心点 + 向外扩散并淡出的柔和光晕。
 * 仅用于绿色 / 活动状态；灰、琥珀、警示色保持静态。
 * 核心点叠加轻微缩放与透明度呼吸，光晕加速扩张并提高初始亮度，整体更醒目；
 * 所有动画只做图层缩放与透明度变化，不参与布局，外框始终等于 [size]，避免行内元素抖动。
 */
@Composable
internal fun BreathingDot(
    color: Color,
    size: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "breathingDot")
    // 核心点呼吸：1.0 → 1.18 放大并略微变淡，再平滑回弹，保证核心始终清晰可读
    val coreScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = Motion.easeOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingDotCoreScale",
    )
    val coreAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = Motion.easeOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingDotCoreAlpha",
    )
    // 外圈光晕：从 0.8 倍快速扩散到 2.6 倍并淡出，初始透明度更高，循环重启衔接自然
    val haloScale by transition.animateFloat(
        initialValue = 0.8f,
        targetValue = 2.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = Motion.easeOut),
            repeatMode = RepeatMode.Restart,
        ),
        label = "breathingDotHaloScale",
    )
    val haloAlpha by transition.animateFloat(
        initialValue = 0.68f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = Motion.easeOut),
            repeatMode = RepeatMode.Restart,
        ),
        label = "breathingDotHaloAlpha",
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(color),
        )
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = coreScale
                    scaleY = coreScale
                    alpha = coreAlpha
                }
                .clip(CircleShape)
                .background(color),
        )
    }
}
