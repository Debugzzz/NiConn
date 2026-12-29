package com.niconn.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryDragSelectTest {
    // 3×3 网格：每格 100×100，格间距 10，起点 (0,0)
    private val cells: List<GalleryDragSelect.CellBounds> = buildList {
        var handle = 1
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                val left = col * 110f
                val top = row * 110f
                add(
                    GalleryDragSelect.CellBounds(
                        handle = handle++,
                        left = left,
                        top = top,
                        right = left + 100f,
                        bottom = top + 100f,
                    ),
                )
            }
        }
    }

    @Test
    fun `hitHandle finds cells by bounds and ignores gaps`() {
        assertEquals(1, GalleryDragSelect.hitHandle(cells, 50f, 50f))
        assertEquals(5, GalleryDragSelect.hitHandle(cells, 160f, 160f))
        assertEquals(9, GalleryDragSelect.hitHandle(cells, 320f, 320f))
        // 格子之间的间隙
        assertNull(GalleryDragSelect.hitHandle(cells, 105f, 50f))
        assertNull(GalleryDragSelect.hitHandle(cells, 50f, 105f))
        // 网格外
        assertNull(GalleryDragSelect.hitHandle(cells, -5f, 50f))
        assertNull(GalleryDragSelect.hitHandle(cells, 50f, 330f))
    }

    @Test
    fun `samplePoints covers endpoint and respects max step`() {
        val points = GalleryDragSelect.samplePoints(0f, 0f, 100f, 0f, step = 30f)
        assertEquals(4, points.size)
        assertEquals(100f to 0f, points.last())
        var prevX = 0f
        for ((x, _) in points) {
            assertTrue(x - prevX <= 30.01f)
            prevX = x
        }
    }

    @Test
    fun `samplePoints returns only endpoint for zero distance or invalid step`() {
        assertEquals(listOf(12f to 34f), GalleryDragSelect.samplePoints(12f, 34f, 12f, 34f, 8f))
        assertEquals(listOf(5f to 6f), GalleryDragSelect.samplePoints(0f, 0f, 5f, 6f, 0f))
        assertEquals(listOf(5f to 6f), GalleryDragSelect.samplePoints(0f, 0f, 5f, 6f, -3f))
    }

    @Test
    fun `horizontal swipe selects every crossed cell in order`() {
        val handles = GalleryDragSelect.handlesAlong(
            cells = cells,
            fromX = 50f, fromY = 50f,
            toX = 320f, toY = 50f,
            step = 16f,
        )
        assertEquals(listOf(1, 2, 3), handles)
    }

    @Test
    fun `reverse swipe yields first-visited order and skips gaps`() {
        val handles = GalleryDragSelect.handlesAlong(
            cells = cells,
            fromX = 320f, fromY = 320f,
            toX = 160f, toY = 160f,
            step = 12f,
        )
        assertEquals(9, handles.first())
        assertEquals(5, handles.last())
        assertTrue(handles.distinct().size == handles.size)
        assertTrue(handles.none { it in setOf(1, 2, 3, 4, 6, 7, 8) })
    }

    @Test
    fun `fast swipe with coarse events still hits all three cells`() {
        // 模拟一次触摸事件就跨越整行（起点 → 终点 270px，采样步长 20px）
        val handles = GalleryDragSelect.handlesAlong(
            cells = cells,
            fromX = 50f, fromY = 50f,
            toX = 320f, toY = 50f,
            step = 20f,
        )
        assertEquals(listOf(1, 2, 3), handles)
    }

    @Test
    fun `swipe entirely inside gap selects nothing`() {
        val handles = GalleryDragSelect.handlesAlong(
            cells = cells,
            fromX = 104f, fromY = 10f,
            toX = 104f, toY = 320f,
            step = 8f,
        )
        assertTrue(handles.isEmpty())
    }
}
