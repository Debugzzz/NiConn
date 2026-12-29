package com.niconn.protocol

/**
 * Z50II 机内间隔拍摄 / 延时视频相关数据集与事件解析
 * （规范 6.2.2.13 GetEventEx、6.2.4.7–9、6.4.2.11 OpenCaptureComplete）。
 * 多字节字段均为小端。
 */
object OpenCaptureCodec {
    const val DATASET_VERSION_1_0 = 0x0064

    const val CONDITION_STOP = 0
    const val CONDITION_INTERVAL_TIMER = 1
    const val CONDITION_FOCUS_SHIFT = 2

    /** OpenCaptureInfo Dataset（0x9447 GetOpenCaptureInfo 响应数据）。 */
    data class OpenCaptureInfo(
        val version: Int,
        val condition: Int,
        val numberOfShots: Long,
        val shootingTimeSec: Long,
    ) {
        val isActive: Boolean
            get() = condition == CONDITION_INTERVAL_TIMER || condition == CONDITION_FOCUS_SHIFT
    }

    /** GetEventEx 事件数组中的单个元素；参数按 UINT32 无符号值保存为 Long。 */
    data class PtpEvent(
        val code: Int,
        val params: List<Long> = emptyList(),
    ) {
        val param1: Long? get() = params.getOrNull(0)
        val param2: Long? get() = params.getOrNull(1)
    }

    /**
     * 解析 OpenCaptureInfo：
     * Version(2) + Shooting condition(2) + Number of shots(4) + Shooting time[sec](4)。
     */
    fun parseOpenCaptureInfo(data: ByteArray?): OpenCaptureInfo? {
        if (data == null || data.size < 12) return null
        return OpenCaptureInfo(
            version = u16(data, 0),
            condition = u16(data, 2),
            numberOfShots = u32(data, 4),
            shootingTimeSec = u32(data, 8),
        )
    }

    /**
     * 解析 GetEventEx 响应：
     * UINT32 NumberOfElements，随后每个事件为
     * EventCode(2) + NumParameters(2) + NumParameters × UINT32（均小端）。
     * 空数据返回空列表；元素数 / 参数数均按可用字节安全截断。
     */
    fun parseEvents(data: ByteArray?): List<PtpEvent> {
        if (data == null || data.size < 4) return emptyList()
        val declaredCount = u32(data, 0)
        val maxByBytes = ((data.size - 4) / 4).toLong()
        val count = minOf(declaredCount, maxByBytes).toInt()
        if (count <= 0) return emptyList()
        val events = ArrayList<PtpEvent>(count)
        var offset = 4
        repeat(count) {
            if (offset + 4 > data.size) return events
            val code = u16(data, offset)
            val declaredParams = u16(data, offset + 2)
            offset += 4
            val remainingParams = (data.size - offset) / 4
            val paramCount = minOf(declaredParams, remainingParams)
            val params = ArrayList<Long>(paramCount)
            repeat(paramCount) {
                params += u32(data, offset)
                offset += 4
            }
            events += PtpEvent(code, params)
            if (paramCount < declaredParams) return events
        }
        return events
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFF) or
            ((data[offset + 1].toLong() and 0xFF) shl 8) or
            ((data[offset + 2].toLong() and 0xFF) shl 16) or
            ((data[offset + 3].toLong() and 0xFF) shl 24)
}
