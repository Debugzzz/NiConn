package com.niconn.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class DevicePropValueCodecTest {
    @Test
    fun `decodeInt32 reads little endian signed fixed point angles`() {
        // 359.2° 的 16.16 定点值（与 Z50II 水平仪属性同格式）
        val raw = Math.round(359.2 * 65536.0)
        val bytes = byteArrayOf(
            (raw and 0xFF).toByte(),
            ((raw shr 8) and 0xFF).toByte(),
            ((raw shr 16) and 0xFF).toByte(),
            ((raw shr 24) and 0xFF).toByte(),
        )
        assertEquals(raw.toInt(), DevicePropValueCodec.decodeInt32(bytes))
        // 0xFFFFFFFF 无效哨兵在 INT32 下解码为 -1
        assertEquals(-1, DevicePropValueCodec.decodeInt32(byteArrayOf(-1, -1, -1, -1)))
        assertEquals(-65536, DevicePropValueCodec.decodeInt32(byteArrayOf(0, 0, -1, -1)))
    }

    @Test
    fun `encode int32 round trips with decodeInt32`() {
        val value = 90L * 65536L
        val encoded = DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT32, value)
        assertEquals(value, DevicePropValueCodec.decodeInt32(encoded).toLong())
    }
}
