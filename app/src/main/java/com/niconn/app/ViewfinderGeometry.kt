package com.niconn.app

import kotlin.math.max
import kotlin.math.min

/** 屏幕坐标系中的矩形区域（单位：像素）。 */
data class ViewfinderRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** 网格线两端点（容器像素坐标）。 */
data class ViewfinderLine(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
)

/**
 * 取景图片在容器中的“完整显示矩形”，与 Compose Image 的 ContentScale 一致：
 * - landscape=true：Crop（取 max 缩放，铺满容器，矩形可能超出容器边界被裁剪）
 * - landscape=false：Fit（取 min 缩放，完整显示，矩形在容器内居中）
 * 任一尺寸 <= 0 时返回 null。
 */
internal fun viewfinderImageRect(
    containerWidth: Float,
    containerHeight: Float,
    bitmapWidth: Float,
    bitmapHeight: Float,
    landscape: Boolean,
): ViewfinderRect? {
    if (containerWidth <= 0f || containerHeight <= 0f ||
        bitmapWidth <= 0f || bitmapHeight <= 0f
    ) {
        return null
    }
    val scale = if (landscape) {
        max(containerWidth / bitmapWidth, containerHeight / bitmapHeight)
    } else {
        min(containerWidth / bitmapWidth, containerHeight / bitmapHeight)
    }
    val drawW = bitmapWidth * scale
    val drawH = bitmapHeight * scale
    val left = (containerWidth - drawW) / 2f
    val top = (containerHeight - drawH) / 2f
    return ViewfinderRect(
        left = left,
        top = top,
        right = left + drawW,
        bottom = top + drawH,
    )
}

/**
 * 三分构图线：以完整显示图片帧的 1/3、2/3 计算两条竖线+两条横线，
 * 然后裁剪到“容器 ∩ 显示图片矩形”的可见区域。
 * - 返回顺序：竖线 1、竖线 2、横线 1、横线 2（超出可见区域的线不返回）。
 * - 容器尺寸 <= 0 返回空列表。
 * - 位图尺寸无效（<=0，尚未出帧）时回退为容器三等分（旧行为），保持 4 条线。
 */
internal fun viewfinderGridLines(
    containerWidth: Float,
    containerHeight: Float,
    bitmapWidth: Float,
    bitmapHeight: Float,
    landscape: Boolean,
): List<ViewfinderLine> {
    if (containerWidth <= 0f || containerHeight <= 0f) return emptyList()

    val image = viewfinderImageRect(
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight,
        landscape = landscape,
    )
    if (image == null) {
        // 尚未出帧：回退为容器三等分
        val x1 = containerWidth / 3f
        val x2 = containerWidth * 2f / 3f
        val y1 = containerHeight / 3f
        val y2 = containerHeight * 2f / 3f
        return listOf(
            ViewfinderLine(x1, 0f, x1, containerHeight),
            ViewfinderLine(x2, 0f, x2, containerHeight),
            ViewfinderLine(0f, y1, containerWidth, y1),
            ViewfinderLine(0f, y2, containerWidth, y2),
        )
    }

    val visibleLeft = max(0f, image.left)
    val visibleTop = max(0f, image.top)
    val visibleRight = min(containerWidth, image.right)
    val visibleBottom = min(containerHeight, image.bottom)
    if (visibleRight <= visibleLeft || visibleBottom <= visibleTop) return emptyList()

    val lines = ArrayList<ViewfinderLine>(4)
    for (i in 1..2) {
        val x = image.left + image.width * i / 3f
        if (x >= visibleLeft && x <= visibleRight) {
            lines.add(ViewfinderLine(x, visibleTop, x, visibleBottom))
        }
    }
    for (i in 1..2) {
        val y = image.top + image.height * i / 3f
        if (y >= visibleTop && y <= visibleBottom) {
            lines.add(ViewfinderLine(visibleLeft, y, visibleRight, y))
        }
    }
    return lines
}
