package com.niconn.app

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusModeTest {
    @Test
    fun `focus mode cycles AF-S AF-C AF-A MF`() {
        assertEquals(0L, nextFocusMode(null))
        assertEquals(1L, nextFocusMode(0L))
        assertEquals(5L, nextFocusMode(1L))
        assertEquals(4L, nextFocusMode(5L))
        assertEquals(0L, nextFocusMode(4L))
        // 相机返回未知值时的兜底
        assertEquals(0L, nextFocusMode(99L))
    }

    @Test
    fun `focus mode labels match StillFocusMode values`() {
        assertEquals("AF-S", focusModeLabel(0L))
        assertEquals("AF-C", focusModeLabel(1L))
        assertEquals("AF-A", focusModeLabel(5L))
        assertEquals("MF", focusModeLabel(4L))
        assertEquals("--", focusModeLabel(null))
        assertEquals("--", focusModeLabel(2L))
    }
}
