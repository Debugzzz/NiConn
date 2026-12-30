package com.niconn.tools.params

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureControlCodecTest {
    private fun standardData(
        base: Int = 1,
        name: String = "STD",
    ) = PictureControlData(
        base = base,
        registrationName = name,
        applyLevel = -128,
        quickSharpFlag = 1,
        quickSharp = -128,
        sharpening = -12,
        middleRangeSharpening = 20,
        clarity = -20,
        contrast = -128,
        brightness = -6,
        saturation = 12,
        hue = -12,
        filterEffects = 4,
        toning = 9,
        toningDensity = 28,
        customCurveFlag = 0,
        customCurveData = emptyList(),
    )

    private fun curveData(): PictureControlData {
        val curve = ByteArray(578) { i -> ((i * 7 + 3) and 0xFF).toByte() }.toList()
        return PictureControlData(
            base = 201,
            registrationName = "CUSTOM1",
            applyLevel = 100,
            quickSharpFlag = 0,
            quickSharp = 2,
            sharpening = 36,
            middleRangeSharpening = -20,
            clarity = 20,
            contrast = 12,
            brightness = 6,
            saturation = -12,
            hue = 12,
            filterEffects = 0,
            toning = 0,
            toningDensity = 0,
            customCurveFlag = 1,
            customCurveData = curve,
        )
    }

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
        val out = ByteArray(28) { 0x55 }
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

    @Test
    fun `encode and parse 36 byte dataset with signed values and name padding`() {
        val data = standardData(name = "STD")
        val bytes = PictureControlCodec.encodeData(data)
        assertEquals(36, bytes.size)

        // BasePictureControl
        assertEquals(1, bytes[0].toInt() and 0xFF)
        assertEquals(0, bytes[1].toInt() and 0xFF)
        // RegistrationName "STD" + NUL at offset 2+3
        assertEquals('S'.code, bytes[2].toInt())
        assertEquals('T'.code, bytes[3].toInt())
        assertEquals('D'.code, bytes[4].toInt())
        assertEquals(0, bytes[5].toInt())
        for (i in 6 until 22) assertEquals("byte $i should be NUL", 0, bytes[i].toInt())
        // Signed single-byte fields
        assertEquals((-128).toByte(), bytes[22])
        assertEquals(1.toByte(), bytes[23])
        assertEquals((-128).toByte(), bytes[24])
        assertEquals((-12).toByte(), bytes[25])
        assertEquals(20.toByte(), bytes[26])
        assertEquals((-20).toByte(), bytes[27])
        assertEquals((-128).toByte(), bytes[28])
        assertEquals((-6).toByte(), bytes[29])
        assertEquals(12.toByte(), bytes[30])
        assertEquals((-12).toByte(), bytes[31])
        assertEquals(4.toByte(), bytes[32])
        assertEquals(9.toByte(), bytes[33])
        assertEquals(28.toByte(), bytes[34])
        assertEquals(0.toByte(), bytes[35])

        val parsed = PictureControlCodec.parseData(bytes)
        assertNotNull(parsed)
        assertEquals(data, parsed)
        assertEquals(-128, parsed!!.applyLevel)
        assertEquals(-128, parsed.quickSharp)
        assertEquals(-128, parsed.contrast)
        assertEquals(-12, parsed.sharpening)
    }

    @Test
    fun `registration name truncates to 19 bytes and non-ascii becomes question mark`() {
        val longName = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val encoded = PictureControlCodec.encodeData(
            PictureControlData(base = 2, registrationName = longName),
        )
        assertEquals(36, encoded.size)
        assertEquals(0, encoded[2 + 19].toInt())
        val parsed = PictureControlCodec.parseData(encoded)!!
        assertEquals("ABCDEFGHIJKLMNOPQRS", parsed.registrationName)

        val nonAscii = PictureControlCodec.encodeData(
            PictureControlData(base = 3, registrationName = "ABé中C"),
        )
        val parsedNonAscii = PictureControlCodec.parseData(nonAscii)!!
        assertEquals("AB??C", parsedNonAscii.registrationName)
        assertEquals(0, nonAscii[2 + 5].toInt())
    }

    @Test
    fun `encode and parse 614 byte dataset preserves custom curve data`() {
        val data = curveData()
        val bytes = PictureControlCodec.encodeData(data)
        assertEquals(614, bytes.size)
        assertEquals(1.toByte(), bytes[35])

        val parsed = PictureControlCodec.parseData(bytes)
        assertNotNull(parsed)
        assertEquals(data, parsed)
        assertEquals(578, parsed!!.customCurveData.size)
        assertTrue(parsed.hasCustomCurve)
        assertEquals(data.customCurveData, parsed.customCurveData)
    }

    @Test
    fun `custom curve shorter than 578 bytes is zero padded and longer is truncated`() {
        val shortCurve = PictureControlData(
            base = 201,
            customCurveFlag = 1,
            customCurveData = listOf(1, 2, 3),
        )
        val shortBytes = PictureControlCodec.encodeData(shortCurve)
        assertEquals(614, shortBytes.size)
        val parsedShort = PictureControlCodec.parseData(shortBytes)!!
        assertEquals(578, parsedShort.customCurveData.size)
        assertEquals(listOf<Byte>(1.toByte(), 2.toByte(), 3.toByte()), parsedShort.customCurveData.take(3))
        assertTrue(parsedShort.customCurveData.drop(3).all { it == 0.toByte() })

        val longCurve = ByteArray(600) { (it and 0xFF).toByte() }.toList()
        val longBytes = PictureControlCodec.encodeData(
            PictureControlData(base = 201, customCurveFlag = 1, customCurveData = longCurve),
        )
        assertEquals(614, longBytes.size)
        val parsedLong = PictureControlCodec.parseData(longBytes)!!
        assertEquals(longCurve.take(578), parsedLong.customCurveData)
    }

    @Test
    fun `parseData rejects short payloads and missing curve bytes`() {
        val standard = PictureControlCodec.encodeData(standardData())
        assertNull(PictureControlCodec.parseData(ByteArray(0)))
        assertNull(PictureControlCodec.parseData(standard.copyOf(35)))

        // Flag=0 ignores trailing bytes.
        val extra = standard + ByteArray(20) { 0x7F.toByte() }
        val parsedExtra = PictureControlCodec.parseData(extra)
        assertNotNull(parsedExtra)
        assertEquals(standardData(), parsedExtra)
        assertTrue(parsedExtra!!.customCurveData.isEmpty())

        // Flag=1 requires 614 bytes.
        val withCurve = PictureControlCodec.encodeData(curveData())
        assertNull(PictureControlCodec.parseData(withCurve.copyOf(613)))

        val standardWithFlag = standard.copyOf()
        standardWithFlag[35] = 1
        assertNull(PictureControlCodec.parseData(standardWithFlag))
        assertNull(PictureControlCodec.parseData(standardWithFlag + ByteArray(577)))
        // 36 + 578 = 614 bytes with flag=1 parses with the padded curve.
        assertEquals(578, PictureControlCodec.parseData(standardWithFlag + ByteArray(578))!!.customCurveData.size)
    }

    @Test
    fun `parseDataList parses mixed 36 and 614 byte elements`() {
        val data36 = standardData(base = 1, name = "STD")
        val current36 = data36.copy(contrast = 8, quickSharp = 1)
        val data614 = curveData()
        val current614 = data614.copy(sharpening = -8)
        val payload = listPayload(
            listOf(
                dataListElement(1, data36, current36),
                dataListElement(201, data614, current614),
            ),
        )
        val list = PictureControlCodec.parseDataList(payload)
        assertEquals(2, list.size)

        assertEquals(1, list[0].item)
        assertEquals(data36, list[0].defaultData)
        assertEquals(current36, list[0].currentData)
        assertEquals(8, list[0].currentData.contrast)

        assertEquals(201, list[1].item)
        assertEquals(data614, list[1].defaultData)
        assertEquals(current614, list[1].currentData)
        assertEquals(data614.customCurveData, list[1].currentData.customCurveData)
    }

    @Test
    fun `parseDataList is safe on truncation and invalid input`() {
        assertTrue(PictureControlCodec.parseDataList(ByteArray(0)).isEmpty())
        assertTrue(PictureControlCodec.parseDataList(ByteArray(3)).isEmpty())

        val data36 = standardData()
        val element = dataListElement(1, data36, data36.copy(hue = 4))
        val payload = listPayload(listOf(element))

        val truncated = payload.copyOf(payload.size - 5)
        assertTrue(PictureControlCodec.parseDataList(truncated).isEmpty())

        // Count says 2 but only one element exists: returns the available element.
        val twoCount = payload.copyOf()
        twoCount[0] = 2
        val partial = PictureControlCodec.parseDataList(twoCount)
        assertEquals(1, partial.size)
        assertEquals(1, partial[0].item)
        assertEquals(4, partial[0].currentData.hue)

        // Invalid element size (not producing 36/614 dataset) stops safely.
        val badElement = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(1).putShort(10.toShort()).putShort(1.toShort()).putInt(0).array()
        assertTrue(PictureControlCodec.parseDataList(badElement).isEmpty())
    }

    @Test
    fun `parseCapability maps 12 flags and signed default quick sharp level`() {
        val flags = intArrayOf(
            0x81, // APPLY_LEVEL
            0x80, // QUICK_SHARP
            0x01, // SHARPENING
            0x00, // MIDDLE_RANGE_SHARPENING
            0xFF, // CLARITY
            0x80, // CONTRAST
            0x81, // BRIGHTNESS
            0x00, // SATURATION
            0x80, // HUE
            0x01, // FILTER_EFFECTS
            0x81, // TONING
            0x80, // TONING_DENSITY
        )
        val parsed = PictureControlCodec.parseCapability(capabilityBytes(flags, -128))
        assertNotNull(parsed)
        val cap = parsed!!

        assertEquals(0x81, cap.flags[PictureControlField.APPLY_LEVEL])
        assertEquals(0x80, cap.flags[PictureControlField.QUICK_SHARP])
        assertEquals(0x01, cap.flags[PictureControlField.SHARPENING])
        assertEquals(0x00, cap.flags[PictureControlField.MIDDLE_RANGE_SHARPENING])
        assertEquals(0xFF, cap.flags[PictureControlField.CLARITY])
        assertEquals(0x80, cap.flags[PictureControlField.CONTRAST])
        assertEquals(0x81, cap.flags[PictureControlField.BRIGHTNESS])
        assertEquals(0x00, cap.flags[PictureControlField.SATURATION])
        assertEquals(0x80, cap.flags[PictureControlField.HUE])
        assertEquals(0x01, cap.flags[PictureControlField.FILTER_EFFECTS])
        assertEquals(0x81, cap.flags[PictureControlField.TONING])
        assertEquals(0x80, cap.flags[PictureControlField.TONING_DENSITY])
        assertNull(cap.flags[PictureControlField.QUICK_SHARP_FLAG])

        assertTrue(cap.supports(PictureControlField.APPLY_LEVEL))
        assertTrue(cap.supportsAuto(PictureControlField.APPLY_LEVEL))
        assertTrue(cap.supports(PictureControlField.QUICK_SHARP))
        assertFalse(cap.supportsAuto(PictureControlField.QUICK_SHARP))
        assertFalse(cap.supports(PictureControlField.SHARPENING))
        assertTrue(cap.supportsAuto(PictureControlField.SHARPENING))
        assertTrue(cap.supports(PictureControlField.CLARITY))
        assertTrue(cap.supportsAuto(PictureControlField.CLARITY))
        assertFalse(cap.supports(PictureControlField.SATURATION))
        assertFalse(cap.supportsAuto(PictureControlField.SATURATION))

        assertEquals(-128, cap.defaultQuickSharpLevel)

        val positive = PictureControlCodec.parseCapability(capabilityBytes(flags, 2))!!
        assertEquals(2, positive.defaultQuickSharpLevel)

        assertNull(PictureControlCodec.parseCapability(ByteArray(27)))
    }

    @Test
    fun `parseCapabilityList parses multiple elements and handles truncation`() {
        val flags1 = IntArray(12) { 0x80 }
        val flags2 = IntArray(12) { 0x81 }
        val cap1 = capabilityBytes(flags1, -128)
        val cap2 = capabilityBytes(flags2, 1)
        val payload = listPayload(
            listOf(
                capabilityElement(1, cap1),
                capabilityElement(8, cap2),
            ),
        )
        val list = PictureControlCodec.parseCapabilityList(payload)
        assertEquals(2, list.size)
        assertEquals(1, list[0].item)
        assertEquals(PictureControlCodec.parseCapability(cap1), list[0].capability)
        assertEquals(-128, list[0].capability.defaultQuickSharpLevel)
        assertEquals(8, list[1].item)
        assertEquals(PictureControlCodec.parseCapability(cap2), list[1].capability)
        assertEquals(1, list[1].capability.defaultQuickSharpLevel)

        // Truncated second element: returns only the first.
        val truncated = payload.copyOf(payload.size - 1)
        val partial = PictureControlCodec.parseCapabilityList(truncated)
        assertEquals(1, partial.size)
        assertEquals(1, partial[0].item)

        // Header says 2 but only one complete element present.
        val countOnly = payload.copyOf(4 + 32)
        countOnly[0] = 2
        val one = PictureControlCodec.parseCapabilityList(countOnly)
        assertEquals(1, one.size)
        assertEquals(1, one[0].item)

        assertTrue(PictureControlCodec.parseCapabilityList(ByteArray(0)).isEmpty())
        assertTrue(PictureControlCodec.parseCapabilityList(ByteArray(3)).isEmpty())
        assertTrue(
            PictureControlCodec.parseCapabilityList(payload.copyOf(10)).isEmpty(),
        )
    }
}
