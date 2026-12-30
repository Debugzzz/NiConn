package com.niconn.tools.params

/**
 * 优化校准（Picture Control）协议数据集编解码（Z50II MTP 规范 6.2.9 / 9.9 / 9.10）。
 */
object PictureControlCodec {
    private const val DATASET_HEADER_SIZE = 36
    private const val CUSTOM_CURVE_SIZE = 578
    private const val DATA_SIZE = PictureControlSpecs.DATA_SIZE
    private const val DATA_SIZE_WITH_CURVE = PictureControlSpecs.DATA_SIZE_WITH_CURVE

    private val CAPABILITY_FIELDS = listOf(
        PictureControlField.APPLY_LEVEL,
        PictureControlField.QUICK_SHARP,
        PictureControlField.SHARPENING,
        PictureControlField.MIDDLE_RANGE_SHARPENING,
        PictureControlField.CLARITY,
        PictureControlField.CONTRAST,
        PictureControlField.BRIGHTNESS,
        PictureControlField.SATURATION,
        PictureControlField.HUE,
        PictureControlField.FILTER_EFFECTS,
        PictureControlField.TONING,
        PictureControlField.TONING_DENSITY,
    )

    /**
     * 解析 PictureControl DataSet（规范 9.9，36 字节或带自定义曲线 614 字节）。
     * 长度不足或曲线标志为 1 但不足 614 字节时返回 null。
     */
    fun parseData(data: ByteArray): PictureControlData? {
        if (data.size < DATASET_HEADER_SIZE) return null
        val base = u16(data, 0)
        val registrationName = parseName(data, 2)
        val customCurveFlag = data[35].toInt() and 0xFF
        val customCurveData: List<Byte> = if (customCurveFlag != 0) {
            if (data.size < DATA_SIZE_WITH_CURVE) return null
            data.copyOfRange(DATASET_HEADER_SIZE, DATA_SIZE_WITH_CURVE).toList()
        } else {
            emptyList()
        }
        return PictureControlData(
            base = base,
            registrationName = registrationName,
            applyLevel = data[22].toInt(),
            quickSharpFlag = data[23].toInt() and 0xFF,
            quickSharp = data[24].toInt(),
            sharpening = data[25].toInt(),
            middleRangeSharpening = data[26].toInt(),
            clarity = data[27].toInt(),
            contrast = data[28].toInt(),
            brightness = data[29].toInt(),
            saturation = data[30].toInt(),
            hue = data[31].toInt(),
            filterEffects = data[32].toInt(),
            toning = data[33].toInt(),
            toningDensity = data[34].toInt(),
            customCurveFlag = customCurveFlag,
            customCurveData = customCurveData,
        )
    }

    /**
     * 按规范 9.9 编码 PictureControl DataSet。
     * customCurveFlag != 0 时输出 614 字节（曲线不足补 0、超出截断），否则输出 36 字节。
     */
    fun encodeData(data: PictureControlData): ByteArray {
        val withCurve = data.customCurveFlag != 0
        val size = if (withCurve) DATA_SIZE_WITH_CURVE else DATA_SIZE
        val out = ByteArray(size)
        out[0] = (data.base and 0xFF).toByte()
        out[1] = ((data.base shr 8) and 0xFF).toByte()
        writeName(out, 2, data.registrationName)
        out[22] = data.applyLevel.toByte()
        out[23] = (data.quickSharpFlag and 0xFF).toByte()
        out[24] = data.quickSharp.toByte()
        out[25] = data.sharpening.toByte()
        out[26] = data.middleRangeSharpening.toByte()
        out[27] = data.clarity.toByte()
        out[28] = data.contrast.toByte()
        out[29] = data.brightness.toByte()
        out[30] = data.saturation.toByte()
        out[31] = data.hue.toByte()
        out[32] = data.filterEffects.toByte()
        out[33] = data.toning.toByte()
        out[34] = data.toningDensity.toByte()
        out[35] = (data.customCurveFlag and 0xFF).toByte()
        if (withCurve) {
            val copy = minOf(data.customCurveData.size, CUSTOM_CURVE_SIZE)
            for (i in 0 until copy) {
                out[DATASET_HEADER_SIZE + i] = data.customCurveData[i]
            }
        }
        return out
    }

    /**
     * 解析 GetPicCtrlDataList (0x9443) 的 PictureControl List：
     * NumberOfElements(4 LE) + 每元素 [ElementSize(2 LE) + PicCtrlItem(2 LE) + Default + Current]。
     * 截断或非法元素停止解析，返回已解析部分，不抛异常。
     */
    fun parseDataList(data: ByteArray): List<PictureControlListItem> {
        if (data.size < 4) return emptyList()
        val count = u32(data, 0)
        if (count <= 0L) return emptyList()
        val result = ArrayList<PictureControlListItem>()
        var offset = 4
        var index = 0L
        while (index < count && offset + 6 <= data.size) {
            val elementSize = u16(data, offset)
            if (elementSize < 76 || offset + elementSize > data.size) break
            val item = u16(data, offset + 2)
            val elementEnd = offset + elementSize
            // 规范 6.2.9.2：Default / Current 各自可以是 36 或 614 字节，可能混排。
            val defaultStart = offset + 4
            val defaultSize = datasetSizeAt(data, defaultStart, elementEnd) ?: break
            val currentStart = defaultStart + defaultSize
            val currentSize = datasetSizeAt(data, currentStart, elementEnd) ?: break
            if (currentStart + currentSize != elementEnd) break
            val defaultData = parseData(
                data.copyOfRange(defaultStart, currentStart),
            ) ?: break
            val currentData = parseData(
                data.copyOfRange(currentStart, elementEnd),
            ) ?: break
            result += PictureControlListItem(
                item = item,
                defaultData = defaultData,
                currentData = currentData,
            )
            offset = elementEnd
            index++
        }
        return result
    }

    /** 读取起始处的 DataSet 长度（按 CustomCurveFlag 字节推断 36/614），越界返回 null。 */
    private fun datasetSizeAt(data: ByteArray, start: Int, limit: Int): Int? {
        if (start + DATASET_HEADER_SIZE > limit) return null
        val withCurve = (data[start + DATASET_HEADER_SIZE - 1].toInt() and 0xFF) != 0
        val size = if (withCurve) DATA_SIZE_WITH_CURVE else DATA_SIZE
        return if (start + size <= limit) size else null
    }

    /**
     * 解析 PictureControlCapability DataSet（规范 9.10，28 字节）：
     * 前 12 字节为 12 个字段的原始能力 flags，第 13 字节为 DefaultQuickSharpLevel(signed)。
     */
    fun parseCapability(data: ByteArray): PictureControlCapability? {
        if (data.size < 28) return null
        val flags = LinkedHashMap<PictureControlField, Int>(CAPABILITY_FIELDS.size)
        CAPABILITY_FIELDS.forEachIndexed { index, field ->
            flags[field] = data[index].toInt() and 0xFF
        }
        return PictureControlCapability(
            flags = flags,
            defaultQuickSharpLevel = data[12].toInt(),
        )
    }

    /**
     * 解析 GetPicCtrlCapabilityList (0x9444)：
     * NumberOfElements(4 LE) + 每元素 [ElementSize(2 LE)=32 + PicCtrlItem(2 LE) + Capability(28)]。
     * 截断或非法元素停止解析，返回已解析部分，不抛异常。
     */
    fun parseCapabilityList(data: ByteArray): List<PictureControlCapabilityItem> {
        if (data.size < 4) return emptyList()
        val count = u32(data, 0)
        if (count <= 0L) return emptyList()
        val result = ArrayList<PictureControlCapabilityItem>()
        var offset = 4
        var index = 0L
        while (index < count && offset + 4 <= data.size) {
            val elementSize = u16(data, offset)
            if (elementSize < 32 || offset + elementSize > data.size) break
            val item = u16(data, offset + 2)
            val capability = parseCapability(
                data.copyOfRange(offset + 4, offset + 4 + 28),
            ) ?: break
            result += PictureControlCapabilityItem(item, capability)
            offset += elementSize
            index++
        }
        return result
    }

    private fun parseName(data: ByteArray, offset: Int): String {
        val nameBytes = data.copyOfRange(offset, offset + 20)
        val nul = nameBytes.indexOf(0.toByte())
        val length = if (nul >= 0) nul else nameBytes.size
        return String(nameBytes, 0, length, Charsets.US_ASCII)
    }

    private fun writeName(out: ByteArray, offset: Int, name: String) {
        var written = 0
        for (ch in name) {
            if (written >= 19) break
            val code = ch.code
            val ascii = if (code in 1..0x7F) code else '?'.code
            out[offset + written] = ascii.toByte()
            written++
        }
        // 其余字节保持 NUL，确保第 20 字节（索引 19）为结尾 NUL。
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFF) or
            ((data[offset + 1].toLong() and 0xFF) shl 8) or
            ((data[offset + 2].toLong() and 0xFF) shl 16) or
            ((data[offset + 3].toLong() and 0xFF) shl 24)
}
