package com.niconn.app

import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewfinderGeometryTest {

    private val eps = 0.05f

    private fun assertRect(
        rect: ViewfinderRect,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        assertEquals("left", left, rect.left, eps)
        assertEquals("top", top, rect.top, eps)
        assertEquals("right", right, rect.right, eps)
        assertEquals("bottom", bottom, rect.bottom, eps)
    }

    // 1. 竖屏 Fit
    @Test
    fun `portrait fit image rect and grid lines`() {
        val rect = viewfinderImageRect(1200f, 1742f, 640f, 424f, landscape = false)
        assertNotNull(rect)
        assertRect(rect!!, 0f, 473.5f, 1200f, 1268.5f)

        val lines = viewfinderGridLines(1200f, 1742f, 640f, 424f, landscape = false)
        assertEquals(4, lines.size)

        // 竖线 1、2
        assertEquals(400f, lines[0].startX, eps)
        assertEquals(473.5f, lines[0].startY, eps)
        assertEquals(400f, lines[0].endX, eps)
        assertEquals(1268.5f, lines[0].endY, eps)

        assertEquals(800f, lines[1].startX, eps)
        assertEquals(473.5f, lines[1].startY, eps)
        assertEquals(800f, lines[1].endX, eps)
        assertEquals(1268.5f, lines[1].endY, eps)

        // 横线 1、2
        assertEquals(0f, lines[2].startX, eps)
        assertEquals(738.5f, lines[2].startY, eps)
        assertEquals(1200f, lines[2].endX, eps)
        assertEquals(738.5f, lines[2].endY, eps)

        assertEquals(0f, lines[3].startX, eps)
        assertEquals(1003.5f, lines[3].startY, eps)
        assertEquals(1200f, lines[3].endX, eps)
        assertEquals(1003.5f, lines[3].endY, eps)
    }

    // 2. 横屏自绘 Crop（当前真机 v1.2.1 滚轮关尺寸）
    @Test
    fun `landscape crop taller container`() {
        val rect = viewfinderImageRect(1200f, 1930f, 424f, 640f, landscape = true)
        assertNotNull(rect)
        assertRect(rect!!, -39.3125f, 0f, 1239.3125f, 1930f)

        val lines = viewfinderGridLines(1200f, 1930f, 424f, 640f, landscape = true)
        assertEquals(4, lines.size)

        assertEquals(386.8958f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(386.8958f, lines[0].endX, eps)
        assertEquals(1930f, lines[0].endY, eps)

        assertEquals(813.1042f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(813.1042f, lines[1].endX, eps)
        assertEquals(1930f, lines[1].endY, eps)

        assertEquals(0f, lines[2].startX, eps)
        assertEquals(643.3333f, lines[2].startY, eps)
        assertEquals(1200f, lines[2].endX, eps)
        assertEquals(643.3333f, lines[2].endY, eps)

        assertEquals(0f, lines[3].startX, eps)
        assertEquals(1286.6667f, lines[3].startY, eps)
        assertEquals(1200f, lines[3].endX, eps)
        assertEquals(1286.6667f, lines[3].endY, eps)
    }

    // 3. 横屏 Crop 另一方向（旧截图容器）
    @Test
    fun `landscape crop wider container`() {
        val rect = viewfinderImageRect(1200f, 1762f, 424f, 640f, landscape = true)
        assertNotNull(rect)
        // drawH = 640 * (1200/424) ≈ 1811.3208，top ≈ -24.6604，bottom ≈ 1786.6604
        assertRect(rect!!, 0f, -24.6604f, 1200f, 1786.6604f)

        val lines = viewfinderGridLines(1200f, 1762f, 424f, 640f, landscape = true)
        assertEquals(4, lines.size)

        assertEquals(400f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(400f, lines[0].endX, eps)
        assertEquals(1762f, lines[0].endY, eps)

        assertEquals(800f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(800f, lines[1].endX, eps)
        assertEquals(1762f, lines[1].endY, eps)

        // 以完整显示图片帧的 1/3、2/3 计算：-24.6604 + 1811.3208/3 ≈ 579.1133、1182.8867
        assertEquals(0f, lines[2].startX, eps)
        assertEquals(579.1133f, lines[2].startY, eps)
        assertEquals(1200f, lines[2].endX, eps)
        assertEquals(579.1133f, lines[2].endY, eps)

        assertEquals(0f, lines[3].startX, eps)
        assertEquals(1182.8867f, lines[3].startY, eps)
        assertEquals(1200f, lines[3].endX, eps)
        assertEquals(1182.8867f, lines[3].endY, eps)
    }

    // 4. 原生横屏窗口 Fit
    @Test
    fun `native landscape window fit image rect and grid lines`() {
        // scale = 650/424 ≈ 1.5330189，drawW = 640*scale ≈ 981.1321
        // left = (2670 - 981.1321) / 2 ≈ 844.4340，right ≈ 1825.5660
        val rect = viewfinderImageRect(2670f, 650f, 640f, 424f, landscape = false)
        assertNotNull(rect)
        assertRect(rect!!, 844.4340f, 0f, 1825.5660f, 650f)

        val lines = viewfinderGridLines(2670f, 650f, 640f, 424f, landscape = false)
        assertEquals(4, lines.size)

        // 竖线 x = 844.4340 + 981.1321/3 ≈ 1171.478、1498.522，y 只在图片范围内
        assertEquals(1171.478f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(1171.478f, lines[0].endX, eps)
        assertEquals(650f, lines[0].endY, eps)

        assertEquals(1498.522f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(1498.522f, lines[1].endX, eps)
        assertEquals(650f, lines[1].endY, eps)

        // 横线 y = 650/3、2*650/3，x 只在图片矩形范围（不是容器三等分 x=890/1780）
        assertEquals(844.4340f, lines[2].startX, eps)
        assertEquals(216.6667f, lines[2].startY, eps)
        assertEquals(1825.5660f, lines[2].endX, eps)
        assertEquals(216.6667f, lines[2].endY, eps)

        assertEquals(844.4340f, lines[3].startX, eps)
        assertEquals(433.3333f, lines[3].startY, eps)
        assertEquals(1825.5660f, lines[3].endX, eps)
        assertEquals(433.3333f, lines[3].endY, eps)

        // 确认不落在容器三等分 x=890/1780
        assertTrue(kotlin.math.abs(lines[2].startX - 890f) > 1f)
        assertTrue(kotlin.math.abs(lines[2].endX - 1780f) > 1f)
    }

    // 5. 位图尺寸为 0（尚未出帧）回退容器三等分
    @Test
    fun `invalid bitmap size falls back to container thirds`() {
        assertNull(viewfinderImageRect(1200f, 1742f, 0f, 0f, landscape = false))
        assertNull(viewfinderImageRect(1200f, 1742f, 0f, 424f, landscape = true))
        assertNull(viewfinderImageRect(0f, 1742f, 640f, 424f, landscape = false))

        val lines = viewfinderGridLines(1200f, 1742f, 0f, 0f, landscape = false)
        assertEquals(4, lines.size)

        assertEquals(400f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(400f, lines[0].endX, eps)
        assertEquals(1742f, lines[0].endY, eps)

        assertEquals(800f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(800f, lines[1].endX, eps)
        assertEquals(1742f, lines[1].endY, eps)

        assertEquals(0f, lines[2].startX, eps)
        assertEquals(580.6667f, lines[2].startY, eps)
        assertEquals(1200f, lines[2].endX, eps)
        assertEquals(580.6667f, lines[2].endY, eps)

        assertEquals(0f, lines[3].startX, eps)
        assertEquals(1161.3333f, lines[3].startY, eps)
        assertEquals(1200f, lines[3].endX, eps)
        assertEquals(1161.3333f, lines[3].endY, eps)
    }

    // 6. 容器宽或高为 0 → 空列表；所有返回线端点都在容器范围内
    @Test
    fun `zero container returns empty list`() {
        assertTrue(viewfinderGridLines(0f, 1742f, 640f, 424f, landscape = false).isEmpty())
        assertTrue(viewfinderGridLines(1200f, 0f, 640f, 424f, landscape = false).isEmpty())
        assertTrue(viewfinderGridLines(0f, 0f, 0f, 0f, landscape = true).isEmpty())
    }

    // 7. 极端 Crop：横三分线全部落在可见区域外，只返回 2 条竖线
    @Test
    fun `extreme crop drops horizontal lines outside visible area`() {
        // scale = max(1200/400, 800/1000) = max(3, 0.8) = 3
        // drawH = 3000，top = (800 - 3000)/2 = -1100，bottom = 1900
        val rect = viewfinderImageRect(1200f, 800f, 400f, 1000f, landscape = true)
        assertNotNull(rect)
        assertRect(rect!!, 0f, -1100f, 1200f, 1900f)

        // 完整帧横三分线 y = -1100 + 1000 = -100、-1100 + 2000 = 900，均不在可见 [0, 800] 内
        val lines = viewfinderGridLines(1200f, 800f, 400f, 1000f, landscape = true)
        assertEquals(2, lines.size)

        assertEquals(400f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(400f, lines[0].endX, eps)
        assertEquals(800f, lines[0].endY, eps)

        assertEquals(800f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(800f, lines[1].endX, eps)
        assertEquals(800f, lines[1].endY, eps)
    }

    // 8. 仅一个位图维度非法时也回退容器三等分
    @Test
    fun `single invalid bitmap dimension falls back to container thirds`() {
        val cases = listOf(
            viewfinderGridLines(1200f, 1742f, 0f, 424f, landscape = true),
            viewfinderGridLines(1200f, 1742f, 640f, 0f, landscape = false),
        )
        for (lines in cases) {
            assertEquals(4, lines.size)

            assertEquals(400f, lines[0].startX, eps)
            assertEquals(0f, lines[0].startY, eps)
            assertEquals(400f, lines[0].endX, eps)
            assertEquals(1742f, lines[0].endY, eps)

            assertEquals(800f, lines[1].startX, eps)
            assertEquals(0f, lines[1].startY, eps)
            assertEquals(800f, lines[1].endX, eps)
            assertEquals(1742f, lines[1].endY, eps)

            assertEquals(0f, lines[2].startX, eps)
            assertEquals(580.6667f, lines[2].startY, eps)
            assertEquals(1200f, lines[2].endX, eps)
            assertEquals(580.6667f, lines[2].endY, eps)

            assertEquals(0f, lines[3].startX, eps)
            assertEquals(1161.3333f, lines[3].startY, eps)
            assertEquals(1200f, lines[3].endX, eps)
            assertEquals(1161.3333f, lines[3].endY, eps)
        }
    }

    // 9. 图片宽高比与容器完全一致（无裁剪无留白）
    @Test
    fun `matching aspect ratio produces no crop or letterbox`() {
        val rect = viewfinderImageRect(1200f, 795f, 640f, 424f, landscape = false)
        assertNotNull(rect)
        assertRect(rect!!, 0f, 0f, 1200f, 795f)

        val lines = viewfinderGridLines(1200f, 795f, 640f, 424f, landscape = false)
        assertEquals(4, lines.size)

        assertEquals(400f, lines[0].startX, eps)
        assertEquals(0f, lines[0].startY, eps)
        assertEquals(400f, lines[0].endX, eps)
        assertEquals(795f, lines[0].endY, eps)

        assertEquals(800f, lines[1].startX, eps)
        assertEquals(0f, lines[1].startY, eps)
        assertEquals(800f, lines[1].endX, eps)
        assertEquals(795f, lines[1].endY, eps)

        assertEquals(0f, lines[2].startX, eps)
        assertEquals(265f, lines[2].startY, eps)
        assertEquals(1200f, lines[2].endX, eps)
        assertEquals(265f, lines[2].endY, eps)

        assertEquals(0f, lines[3].startX, eps)
        assertEquals(530f, lines[3].startY, eps)
        assertEquals(1200f, lines[3].endX, eps)
        assertEquals(530f, lines[3].endY, eps)
    }

    // 10. 所有场景均返回 4 条线，端点均在容器内且贴合可见图片区域
    @Test
    fun `all returned endpoints stay inside container`() {
        val cases = listOf(
            Triple(1200f, 1742f, false),
            Triple(1200f, 1930f, true),
            Triple(1200f, 1762f, true),
            Triple(2670f, 650f, false),
        )
        for ((cw, ch, landscape) in cases) {
            val lines = viewfinderGridLines(cw, ch, 424f, 640f, landscape)
            assertEquals("case $cw x $ch landscape=$landscape", 4, lines.size)

            val rect = viewfinderImageRect(cw, ch, 424f, 640f, landscape)!!
            val visibleLeft = max(0f, rect.left)
            val visibleTop = max(0f, rect.top)
            val visibleRight = min(cw, rect.right)
            val visibleBottom = min(ch, rect.bottom)

            // 竖线端点贴合可见图片区域的 top/bottom
            for (index in 0..1) {
                val line = lines[index]
                assertEquals(line.startX, line.endX, eps)
                assertEquals(visibleTop, line.startY, eps)
                assertEquals(visibleBottom, line.endY, eps)
                assertTrue(line.startX >= visibleLeft - eps && line.startX <= visibleRight + eps)
            }
            // 横线端点贴合可见图片区域的 left/right
            for (index in 2..3) {
                val line = lines[index]
                assertEquals(line.startY, line.endY, eps)
                assertEquals(visibleLeft, line.startX, eps)
                assertEquals(visibleRight, line.endX, eps)
                assertTrue(line.startY >= visibleTop - eps && line.startY <= visibleBottom + eps)
            }

            for (line in lines) {
                for (x in listOf(line.startX, line.endX)) {
                    assertTrue("x=$x out of 0..$cw", x >= 0f && x <= cw)
                }
                for (y in listOf(line.startY, line.endY)) {
                    assertTrue("y=$y out of 0..$ch", y >= 0f && y <= ch)
                }
            }
        }
    }
}
