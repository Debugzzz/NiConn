package com.niconn.tools.params

import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureControlControllerTest {
    private class FakeSession : PtpIpSession() {
        data class Recorded(
            val opcode: Int,
            val params: List<Int>,
            val data: ByteArray = ByteArray(0),
        )

        val commands = mutableListOf<Recorded>()
        val propValues = mutableMapOf<Int, Long>()
        val propDescs = mutableMapOf<Int, ByteArray>()
        val responses = mutableMapOf<Int, CommandResponse>()
        val writeResponses = mutableMapOf<Int, CommandResponse>()
        val failRead = mutableSetOf<Int>()
        val failWrite = mutableSetOf<Int>()

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += Recorded(opcode, params)
            responses[opcode]?.let { return it }
            return when (opcode) {
                NkOps.GetDevicePropDesc -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val desc = propDescs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    CommandResponse(NkOps.OK, 0, 0, desc.copyOf())
                }
                NkOps.GetDevicePropValue -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code in failRead) return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                    val value = propValues[code]
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val payload = DevicePropValueCodec.encode(PropType.UINT16.mtoCode, value)
                    CommandResponse(NkOps.OK, 0, 0, payload)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            commands += Recorded(opcode, params, data.copyOf())
            if (opcode == NkOps.SetDevicePropValue) {
                val code = params.firstOrNull()
                    ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                if (code in failWrite) return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                propValues[code] = DevicePropValueCodec.decodeUInt16(data).toLong()
                return CommandResponse(NkOps.OK, 0, 0)
            }
            return writeResponses[opcode] ?: CommandResponse(NkOps.OK, 0, 0)
        }
    }

    private fun sampleData() = PictureControlData(
        base = 1,
        registrationName = "STD",
        applyLevel = 0,
        quickSharpFlag = 1,
        quickSharp = -128,
        sharpening = 3,
        middleRangeSharpening = -4,
        clarity = 5,
        contrast = -128,
        brightness = 2,
        saturation = 6,
        hue = -3,
        filterEffects = 1,
        toning = 2,
        toningDensity = 10,
        customCurveFlag = 0,
        customCurveData = emptyList(),
    )

    private fun curveData() = PictureControlData(
        base = 201,
        registrationName = "CUSTOM1",
        applyLevel = 50,
        quickSharpFlag = 0,
        quickSharp = 1,
        sharpening = 12,
        middleRangeSharpening = 0,
        clarity = 0,
        contrast = 4,
        brightness = 0,
        saturation = 0,
        hue = 0,
        filterEffects = 0,
        toning = 0,
        toningDensity = 0,
        customCurveFlag = 1,
        customCurveData = ByteArray(578) { (it and 0xFF).toByte() }.toList(),
    )

    private fun listPayload(elements: List<ByteArray>): ByteArray {
        val total = 4 + elements.sumOf { it.size }
        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(elements.size)
        elements.forEach { buffer.put(it) }
        return buffer.array()
    }

    private fun dataListElement(
        item: Int,
        defaultData: PictureControlData,
        currentData: PictureControlData,
    ): ByteArray {
        val defaultBytes = PictureControlCodec.encodeData(defaultData)
        val currentBytes = PictureControlCodec.encodeData(currentData)
        val size = 4 + defaultBytes.size + currentBytes.size
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(size.toShort())
            .putShort(item.toShort())
            .put(defaultBytes)
            .put(currentBytes)
            .array()
    }

    private fun capabilityBytes(flags: IntArray, defaultQuickSharp: Int): ByteArray {
        val out = ByteArray(28) { 0 }
        flags.forEachIndexed { index, value -> out[index] = value.toByte() }
        out[12] = defaultQuickSharp.toByte()
        return out
    }

    private fun capabilityElement(item: Int, capability: ByteArray): ByteArray =
        ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(32.toShort())
            .putShort(item.toShort())
            .put(capability)
            .array()

    private fun propDescPayload(code: Int, defaultValue: Int, currentValue: Int): ByteArray =
        ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(code.toShort())
            .putShort(0x0004.toShort()) // UINT16
            .put(1.toByte()) // Get/Set
            .putShort(defaultValue.toShort())
            .putShort(currentValue.toShort())
            .put(0.toByte()) // FormFlag: none
            .array()

    @Test
    fun `active item uses property 0xD200 desc read write`() = runBlocking {
        val fake = FakeSession()
        fake.propDescs[PictureControlSpecs.ACTIVE_ITEM.code] =
            propDescPayload(PictureControlSpecs.ACTIVE_ITEM.code, 8, 8)
        fake.propValues[PictureControlSpecs.ACTIVE_ITEM.code] = 8L
        val controller = PictureControlController(fake)

        val desc = controller.activeItemDesc()
        assertNotNull(desc)
        assertEquals(0xD200, desc!!.code)
        assertEquals(0x0004, desc.dataType)
        assertTrue(desc.getSet)
        assertEquals(8L, desc.defaultValue)
        assertEquals(8L, desc.currentValue)
        assertEquals(
            NkOps.GetDevicePropDesc,
            fake.commands.last().opcode,
        )
        assertEquals(listOf(0xD200), fake.commands.last().params)

        assertEquals(8L, controller.readActiveItem())
        assertEquals(NkOps.GetDevicePropValue, fake.commands.last().opcode)
        assertEquals(listOf(0xD200), fake.commands.last().params)

        assertTrue(controller.writeActiveItem(103))
        val write = fake.commands.last()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(listOf(0xD200), write.params)
        assertEquals(103, DevicePropValueCodec.decodeUInt16(write.data))
        assertEquals(103L, fake.propValues[0xD200])

        // Error paths return null/false rather than throwing.
        fake.failRead += 0xD200
        assertNull(controller.readActiveItem())
        fake.failWrite += 0xD200
        assertFalse(controller.writeActiveItem(5))

        val noDescFake = FakeSession()
        assertNull(PictureControlController(noDescFake).activeItemDesc())
    }

    @Test
    fun `fetchDataList sends all-items params and parses mixed list`() = runBlocking {
        val fake = FakeSession()
        val std = sampleData()
        val custom = curveData()
        val payload = listPayload(
            listOf(
                dataListElement(1, std, std.copy(contrast = 4)),
                dataListElement(201, custom, custom.copy(sharpening = 20)),
            ),
        )
        fake.responses[PictureControlController.OP_GET_DATA_LIST] =
            CommandResponse(NkOps.OK, 0, 0, payload)
        val controller = PictureControlController(fake)

        val result = controller.fetchDataList()
        assertNotNull(result)
        assertEquals(2, result!!.size)
        assertEquals(1, result[0].item)
        assertEquals(std, result[0].defaultData)
        assertEquals(4, result[0].currentData.contrast)
        assertEquals(201, result[1].item)
        assertEquals(custom, result[1].defaultData)
        assertEquals(20, result[1].currentData.sharpening)
        assertEquals(custom.customCurveData, result[1].currentData.customCurveData)

        val command = fake.commands.single()
        assertEquals(PictureControlController.OP_GET_DATA_LIST, command.opcode)
        assertEquals(0x9443, command.opcode)
        assertEquals(listOf(0xFFFFFFFF.toInt(), 0), command.params)
        assertEquals(listOf(-1, 0), command.params)

        fake.responses[PictureControlController.OP_GET_DATA_LIST] =
            CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
        assertNull(controller.fetchDataList())
    }

    @Test
    fun `fetchData sends item default flag and shooting mode`() = runBlocking {
        val fake = FakeSession()
        val data = sampleData()
        val encoded = PictureControlCodec.encodeData(data)
        fake.responses[PictureControlController.OP_GET_DATA] =
            CommandResponse(NkOps.OK, 0, 0, encoded)
        val controller = PictureControlController(fake)

        assertEquals(data, controller.fetchData(8))
        assertEquals(data, controller.fetchData(8, default = true))
        assertEquals(
            listOf(
                listOf(8, 0, 0),
                listOf(8, 1, 0),
            ),
            fake.commands.map { it.params },
        )
        assertTrue(fake.commands.all { it.opcode == PictureControlController.OP_GET_DATA })
        assertEquals(0x90CC, PictureControlController.OP_GET_DATA)

        fake.responses[PictureControlController.OP_GET_DATA] =
            CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
        assertNull(controller.fetchData(8))

        // Invalid/truncated payload also yields null.
        fake.responses[PictureControlController.OP_GET_DATA] =
            CommandResponse(NkOps.OK, 0, 0, ByteArray(10))
        assertNull(controller.fetchData(8))
    }

    @Test
    fun `fetchCapability sends item and shooting mode and parses capability`() = runBlocking {
        val fake = FakeSession()
        val flags = IntArray(12) { 0x81 }
        val capBytes = capabilityBytes(flags, -128)
        fake.responses[PictureControlController.OP_GET_CAPABILITY] =
            CommandResponse(NkOps.OK, 0, 0, capBytes)
        val controller = PictureControlController(fake)

        val cap = controller.fetchCapability(8)
        assertNotNull(cap)
        assertEquals(-128, cap!!.defaultQuickSharpLevel)
        assertTrue(cap.supports(PictureControlField.APPLY_LEVEL))
        assertTrue(cap.supportsAuto(PictureControlField.CONTRAST))
        assertTrue(cap.supports(PictureControlField.QUICK_SHARP))

        val command = fake.commands.single()
        assertEquals(PictureControlController.OP_GET_CAPABILITY, command.opcode)
        assertEquals(0x90CF, command.opcode)
        assertEquals(listOf(8, 0), command.params)

        fake.responses[PictureControlController.OP_GET_CAPABILITY] =
            CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
        assertNull(controller.fetchCapability(8))
    }

    @Test
    fun `fetchCapabilityList sends all-items params and parses elements`() = runBlocking {
        val fake = FakeSession()
        val cap1 = capabilityBytes(IntArray(12) { 0x80 }, 0)
        val cap2 = capabilityBytes(IntArray(12) { 0x01 }, 2)
        val payload = listPayload(
            listOf(
                capabilityElement(1, cap1),
                capabilityElement(201, cap2),
            ),
        )
        fake.responses[PictureControlController.OP_GET_CAPABILITY_LIST] =
            CommandResponse(NkOps.OK, 0, 0, payload)
        val controller = PictureControlController(fake)

        val list = controller.fetchCapabilityList()
        assertNotNull(list)
        assertEquals(2, list!!.size)
        assertEquals(1, list[0].item)
        assertEquals(0, list[0].capability.defaultQuickSharpLevel)
        assertTrue(list[0].capability.supports(PictureControlField.TONING))
        assertFalse(list[0].capability.supportsAuto(PictureControlField.TONING))
        assertEquals(201, list[1].item)
        assertEquals(2, list[1].capability.defaultQuickSharpLevel)
        assertFalse(list[1].capability.supports(PictureControlField.TONING))
        assertTrue(list[1].capability.supportsAuto(PictureControlField.TONING))

        val command = fake.commands.single()
        assertEquals(PictureControlController.OP_GET_CAPABILITY_LIST, command.opcode)
        assertEquals(0x9444, command.opcode)
        assertEquals(listOf(0xFFFFFFFF.toInt(), 0), command.params)

        fake.responses[PictureControlController.OP_GET_CAPABILITY_LIST] =
            CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
        assertNull(controller.fetchCapabilityList())
    }

    @Test
    fun `setData sends opcode 0x90CD params and encoded data`() = runBlocking {
        val fake = FakeSession()
        val controller = PictureControlController(fake)
        val std = sampleData()
        val custom = curveData()

        assertTrue(controller.setData(item = 201, modified = true, data = custom))
        val first = fake.commands.single()
        assertEquals(PictureControlController.OP_SET_DATA, first.opcode)
        assertEquals(0x90CD, first.opcode)
        assertEquals(listOf(201, 1, 0), first.params)
        assertArrayEquals(PictureControlCodec.encodeData(custom), first.data)
        assertEquals(614, first.data.size)

        assertTrue(controller.setData(item = 1, modified = false, data = std))
        val second = fake.commands[1]
        assertEquals(PictureControlController.OP_SET_DATA, second.opcode)
        assertEquals(listOf(1, 0, 0), second.params)
        assertArrayEquals(PictureControlCodec.encodeData(std), second.data)
        assertEquals(36, second.data.size)

        fake.writeResponses[PictureControlController.OP_SET_DATA] =
            CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
        assertFalse(controller.setData(item = 201, modified = true, data = custom))

        fake.writeResponses[PictureControlController.OP_SET_DATA] =
            CommandResponse(NkOps.DEVICE_BUSY, 0, 0)
        assertFalse(controller.setData(item = 201, modified = false, data = std))
    }
}
