package com.niconn.app

import kotlin.math.ceil
import kotlin.math.hypot

/**
 * 相册「长按后滑动多选」的命中与路径采样工具（纯 Kotlin，便于 JVM 单测）。
 *
 * 手指快速划过网格时，相邻两次触摸事件的坐标可能跨越多个格子；
 * 这里按最大步长 [step] 在两点之间采样并逐个命中格子，避免漏选。
 */
internal object GalleryDragSelect {
    data class CellBounds(
        val handle: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        fun contains(x: Float, y: Float): Boolean =
            x >= left && x <= right && y >= top && y <= bottom
    }

    fun hitHandle(cells: List<CellBounds>, x: Float, y: Float): Int? =
        cells.firstOrNull { it.contains(x, y) }?.handle

    /** 从起点（不含）到终点（含）按最大步长采样；[step] 非法时只返回终点。 */
    fun samplePoints(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        step: Float,
    ): List<Pair<Float, Float>> {
        if (!step.isFinite() || step <= 0f) return listOf(toX to toY)
        val dx = toX - fromX
        val dy = toY - fromY
        val distance = hypot(dx, dy)
        if (!distance.isFinite() || distance <= 0f) return listOf(toX to toY)
        val segments = ceil(distance / step).toInt().coerceAtLeast(1)
        if (distance <= step) return listOf(toX to toY)
        return (1..segments).map { index ->
            if (index == segments) {
                toX to toY
            } else {
                val t = index.toFloat() / segments.toFloat()
                (fromX + dx * t) to (fromY + dy * t)
            }
        }
    }

    /** 返回线段经过的格子句柄（按首次经过顺序去重，不含空格子）。 */
    fun handlesAlong(
        cells: List<CellBounds>,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        step: Float,
    ): List<Int> {
        if (cells.isEmpty()) return emptyList()
        val result = LinkedHashSet<Int>()
        for ((x, y) in samplePoints(fromX, fromY, toX, toY, step)) {
            hitHandle(cells, x, y)?.let { result.add(it) }
        }
        return result.toList()
    }
}
