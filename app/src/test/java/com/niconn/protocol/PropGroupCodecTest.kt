package com.niconn.protocol

import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PropGroupCodecTest {

    private fun buildValueList(entries: List<Triple<Int, Int, ByteArray>>): ByteArray {
        val size = 4 + entries.sumOf { 6 + it.third.size }
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(entries.size)
        for ((code, type, value) in entries) {
            buffer.putInt(code)
            buffer.putShort(type.toShort())
            buffer.put(value)
        }
        return buffer.array()
    }

    private fun le32(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun le16(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()

    @Test
    fun `parsePropValueList decodes angle property group`() {
        val roll = Math.round(359.2 * 65536.0).toInt()
        val pitch = (-35000) // -0.534° 有符号 INT32
        val yaw = -1 // 0xFFFFFFFF：相机无效值
        val data = buildValueList(
            listOf(
                Triple(PropSpecs.ANGLE_LEVEL.code, 0x0005, le32(roll)),
                Triple(PropSpecs.ANGLE_PITCH.code, 0x0005, le32(pitch)),
                Triple(PropSpecs.ANGLE_YAW.code, 0x0005, le32(yaw)),
            ),
        )
        val values = PtpDataCodec.parsePropValueList(data)!!
        assertEquals(3, values.size)
        assertEquals(roll.toLong(), values[PropSpecs.ANGLE_LEVEL.code])
        assertEquals(pitch.toLong(), values[PropSpecs.ANGLE_PITCH.code])
        assertEquals(-1L, values[PropSpecs.ANGLE_YAW.code])
    }

    @Test
    fun `parsePropValueList handles mixed integer types and truncation`() {
        val data = buildValueList(
            listOf(
                Triple(0x5001, 0x0002, byteArrayOf(87)), // UINT8
                Triple(0x5007, 0x0004, le16(560)), // UINT16
                Triple(0x5010, 0x0003, le16(-333)), // INT16
                Triple(0x500D, 0x0006, le32(0xFFFFFFFF.toInt())), // UINT32 无符号
            ),
        )
        val values = PtpDataCodec.parsePropValueList(data)!!
        assertEquals(87L, values[0x5001])
        assertEquals(560L, values[0x5007])
        assertEquals(-333L, values[0x5010])
        assertEquals(0xFFFFFFFFL, values[0x500D])

        assertNull(PtpDataCodec.parsePropValueList(byteArrayOf(1, 0, 0, 0)))
        assertNull(PtpDataCodec.parsePropValueList(data.copyOf(data.size - 2)))
    }

    private class FakeSession : PtpIpSession() {
        var lastOpcode = -1
        var lastParams: List<Int> = emptyList()
        var lastData: ByteArray = ByteArray(0)
        var responseCode = NkOps.OK
        var responseData: ByteArray = ByteArray(0)

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            lastOpcode = opcode
            lastParams = params
            return CommandResponse(responseCode, 0, 0, responseData)
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            lastOpcode = opcode
            lastParams = params
            lastData = data
            return CommandResponse(responseCode, 0, 0, ByteArray(0))
        }
    }

    @Test
    fun `registerPropGroup sends property code array and readPropGroupValues parses response`() = runBlocking {
        val session = FakeSession()
        val props = DevicePropController(session)
        val specs = listOf(PropSpecs.ANGLE_LEVEL, PropSpecs.ANGLE_PITCH, PropSpecs.ANGLE_YAW)

        assertTrue(props.registerPropGroup(1, specs))
        assertEquals(NkOps.RegisterDevicePropGroup, session.lastOpcode)
        assertEquals(listOf(1), session.lastParams)
        val expected = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(3)
            .putInt(PropSpecs.ANGLE_LEVEL.code)
            .putInt(PropSpecs.ANGLE_PITCH.code)
            .putInt(PropSpecs.ANGLE_YAW.code)
            .array()
        assertArrayEquals(expected, session.lastData)
        assertFalse(props.registerPropGroup(0, specs))
        assertFalse(props.registerPropGroup(1, emptyList()))

        session.responseCode = NkOps.OK
        session.responseData = buildValueList(
            listOf(Triple(PropSpecs.ANGLE_LEVEL.code, 0x0005, le32(65536 * 2))),
        )
        val values = props.readPropGroupValues(1)!!
        assertEquals(NkOps.GetDevicePropValueList, session.lastOpcode)
        assertEquals(listOf(1), session.lastParams)
        assertEquals(2L * 65536L, values[PropSpecs.ANGLE_LEVEL.code])

        session.responseCode = NkOps.GENERAL_ERROR
        assertNull(props.readPropGroupValues(1))
    }
}
