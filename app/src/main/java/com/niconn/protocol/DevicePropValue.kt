package com.niconn.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 尼康 PTP/IP 的 DevicePropValue：**只有裸值字节，无 DataType 前缀**
 * （SnapBridge b2/cd/mb 逐字节对照；属性码与值语义见 refs/z50ii-mtp.txt 6.5）。
 */
object DevicePropValueCodec {
    const val TYPE_INT8 = 0x0001
    const val TYPE_UINT8 = 0x0002
    const val TYPE_INT16 = 0x0003
    const val TYPE_UINT16 = 0x0004
    const val TYPE_INT32 = 0x0005
    const val TYPE_UINT32 = 0x0006
    const val TYPE_STRING = 0xFFFF

    fun decodeInt8(data: ByteArray): Long {
        require(data.isNotEmpty()) { "int8 prop value too short" }
        return data[0].toLong()
    }

    fun decodeUInt8(data: ByteArray): Int {
        require(data.isNotEmpty()) { "uint8 prop value too short" }
        return data[0].toInt() and 0xFF
    }

    /**
     * 尼康字符串属性值：1 字节 UTF-16 码元数量 + UTF-16LE 字符数据。
     * 例：`0a 35 00 35 00 ...` → "5568x3712"。
     */
    fun decodeString(data: ByteArray): String? {
        if (data.isEmpty()) return null
        val chars = data[0].toInt() and 0xFF
        val end = 1 + chars * 2
        if (end > data.size) return null
        return String(data, 1, chars * 2, Charsets.UTF_16LE).trimEnd('\u0000')
    }

    fun encodeString(value: String): ByteArray {
        val bytes = value.toByteArray(Charsets.UTF_16LE)
        val chars = bytes.size / 2
        require(chars in 0..255) { "string prop value too long" }
        return byteArrayOf(chars.toByte()) + bytes
    }

    fun decodeUInt16(data: ByteArray): Int {
        require(data.size >= 2) { "uint16 prop value too short" }
        return (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
    }

    fun decodeInt16(data: ByteArray): Int {
        val raw = decodeUInt16(data)
        return if (raw >= 0x8000) raw - 0x10000 else raw
    }

    fun decodeUInt32(data: ByteArray): Long {
        require(data.size >= 4) { "uint32 prop value too short" }
        var v = 0L
        for (i in 0 until 4) v = v or ((data[i].toLong() and 0xFF) shl (8 * i))
        return v
    }

    /**
     * 有符号 INT32（小端），如角度属性 0xD067/0xD07D/0xD07E。
     * 注意 0xFFFFFFFF 在 INT32 下返回 -1，调用方需另行判无效值。
     */
    fun decodeInt32(data: ByteArray): Int {
        require(data.size >= 4) { "int32 prop value too short" }
        return ByteBuffer.wrap(data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    fun encode(type: Int, value: Long): ByteArray {
        return when (type) {
            TYPE_INT8, TYPE_UINT8 -> byteArrayOf(value.toByte())
            TYPE_UINT16, TYPE_INT16 -> ByteBuffer.allocate(2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putShort(value.toShort())
                .array()
            else -> ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(value.toInt())
                .array()
        }
    }
}
