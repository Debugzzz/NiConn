package com.niconn.service

import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpDataCodec
import com.niconn.protocol.PtpIpSession
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class PropType(val mtoCode: Int) {
    INT8(DevicePropValueCodec.TYPE_INT8),
    UINT8(DevicePropValueCodec.TYPE_UINT8),
    UINT16(DevicePropValueCodec.TYPE_UINT16),
    INT16(DevicePropValueCodec.TYPE_INT16),
    INT32(DevicePropValueCodec.TYPE_INT32),
    UINT32(DevicePropValueCodec.TYPE_UINT32),
    STR(DevicePropValueCodec.TYPE_STRING),
}

object PropSpecs {
    data class PropSpec(val code: Int, val type: PropType)

    val BATTERY = PropSpec(0x5001, PropType.UINT8)
    val ISO = PropSpec(0x500F, PropType.UINT16)
    /** ExposureTime：快门速度 × 10000（1/10000 s），0xFFFFFFFF=Bulb，0xFFFFFFFD=Time。 */
    val SHUTTER = PropSpec(0x500D, PropType.UINT32)
    /** ShutterSpeed：高 16 位分子 / 低 16 位分母，0xFFFFFFFF=Bulb，0xFFFFFFFD=Time。 */
    val SHUTTER_SPEED = PropSpec(0xD100, PropType.UINT32)
    val APERTURE = PropSpec(0x5007, PropType.UINT16)
    val EV = PropSpec(0x5010, PropType.INT16)
    val WHITE_BALANCE = PropSpec(0x5005, PropType.UINT16)
    /** StillFocusMode (0xD061)：0=AF-S / 1=AF-C / 4=MF / 5=AF-A，Get/Set。 */
    val FOCUS_MODE = PropSpec(0xD061, PropType.UINT8)
    val AF_AREA_MODE = PropSpec(0xD05D, PropType.UINT16)
    val EXPOSURE_MODE = PropSpec(0x500E, PropType.UINT16)
    val LENS_ID = PropSpec(0xD0E0, PropType.UINT16)
    val LENS_SORT = PropSpec(0xD0E1, PropType.UINT8)
    /** 镜头广角端焦距（×100 mm）。 */
    val LENS_FOCAL_MIN = PropSpec(0xD0E3, PropType.UINT32)
    /** 镜头长焦端焦距（×100 mm）。 */
    val LENS_FOCAL_MAX = PropSpec(0xD0E4, PropType.UINT32)
    /** 镜头广角端最大光圈（×100，如 350 = f/3.5）。 */
    val LENS_APERTURE_MIN = PropSpec(0xD0E5, PropType.UINT16)
    /** 镜头长焦端最大光圈（×100，如 630 = f/6.3）。 */
    val LENS_APERTURE_MAX = PropSpec(0xD0E6, PropType.UINT16)
    /** 长曝光剩余曝光秒数（M 档扩展快门速度拍摄时 0–900 s）。 */
    val REMAINING_EXPOSURE_TIME = PropSpec(0xD0BE, PropType.UINT16)
    /** 相机水平旋转角（16.16 定点，0–360°，0xFFFFFFFF 无效）。 */
    val ANGLE_LEVEL = PropSpec(0xD067, PropType.INT32)
    /** 相机俯仰角（16.16 定点，0/180° 为水平，0xFFFFFFFF 无效）。 */
    val ANGLE_PITCH = PropSpec(0xD07D, PropType.INT32)
    /** 竖拍偏航/滚转角（16.16 定点，0/180° 为水平，0xFFFFFFFF 无效）。 */
    val ANGLE_YAW = PropSpec(0xD07E, PropType.INT32)
    /** 自动包围：开关（0=关/1=开）。 */
    val ENABLE_BRACKETING = PropSpec(0xD0C0, PropType.UINT8)
    /** 自动包围：类型（0=AE&闪光/1=仅AE/2=仅闪光/3=WB/4=ADL）。 */
    val BRACKETING_TYPE = PropSpec(0xD078, PropType.UINT8)
    /** 自动包围：AE 步长枚举码（2=0.3 ... 18=3.0）。 */
    val AE_BRACKETING_STEP = PropSpec(0xD0C1, PropType.UINT8)
    /** 自动包围：AE 张数图案（0x0403/0x0405/0x0407/0x0409）。 */
    val AE_BRACKETING_PATTERN = PropSpec(0xD0C2, PropType.UINT16)
    /** 自动包围：AE 下一张序号（只读，1..9）。 */
    val AE_BRACKETING_COUNT = PropSpec(0xD0C3, PropType.UINT8)
    /** 自动包围：WB 步长（1/2/3 档）。 */
    val WB_BRACKETING_STEP = PropSpec(0xD0C4, PropType.UINT8)
    /** 自动包围：WB 张数图案（0x0403/0x0405/0x0407/0x0409）。 */
    val WB_BRACKETING_PATTERN = PropSpec(0xD0C5, PropType.UINT16)
    /** 自动包围：ADL 张数图案（0x0002..0x0005）。 */
    val ADL_BRACKETING_PATTERN = PropSpec(0xD0C6, PropType.UINT16)
    /** 自动包围：ADL 效果（0xFFFF=自动，2=低，3=标准，4=高，5=极高）。 */
    val ADL_BRACKETING_STEP = PropSpec(0xD0C7, PropType.UINT16)
    /** 自动包围：闪光/速度改变因子（0..4）。 */
    val SELECT_BRACKET_CHANGE_FACTOR = PropSpec(0xD079, PropType.UINT8)
    /** 自动包围：包围顺序（0=0→-→+，1=-→0→+）。 */
    val BRACKETING_ORDER = PropSpec(0xD07A, PropType.UINT8)
    /** 曝光 EV 步长（2=1/3 档，3=1/2 档，6=1 档）。 */
    val EXPOSURE_EV_STEP = PropSpec(0xD056, PropType.UINT8)
    /** HDR 模式（0=关，1=开（单张），0x0101=开（连续））。 */
    val HDR_MODE = PropSpec(0xD130, PropType.UINT16)
    /** HDR 强度（0xFFFF=自动，2=低，3=标准，4=高，5=极高）。 */
    val HDR_STRENGTH = PropSpec(0xD132, PropType.UINT16)
    /** 自动 ISO 控制（0=关 / 1=开）。 */
    val ISO_AUTO_CONTROL = PropSpec(0xD054, PropType.UINT8)
    /** 自动 ISO 上限（ISO 数值，UINT32）。 */
    val ISO_AUTO_HIGH_LIMIT = PropSpec(0xD183, PropType.UINT32)
    /** 自动 ISO 最低快门（高 16 位分子 / 低 16 位分母，0xFFFFFFFF=自动）。 */
    val ISO_AUTO_SHUTTER_TIME = PropSpec(0xD164, PropType.UINT32)
    /** 主动 D-Lighting（0=关，2=低，3=标准，4=高，5=极高，0xFFFF=自动）。 */
    val ACTIVE_D_LIGHTING = PropSpec(0xD14E, PropType.UINT16)
    /** 快门类型（0=机械快门，1=电子前帘，2=自动）。 */
    val SHUTTER_TYPE = PropSpec(0xD20D, PropType.UINT8)
    /** 色彩空间（0=sRGB，1=Adobe RGB，100=BT.2100（HLG））。 */
    val COLOR_SPACE = PropSpec(0xD032, PropType.UINT8)
    /** 图像尺寸（字符串枚举，如 "5568x3712"）。 */
    val IMAGE_SIZE = PropSpec(0x5003, PropType.STR)
    /** 图像品质（0 JPEG BASIC / 2 JPEG NORMAL / 4 JPEG FINE / 7 RAW / 8,10,12 RAW+JPEG）。 */
    val COMPRESSION_SETTING = PropSpec(0x5004, PropType.UINT8)
    /** RAW 压缩（0 无损 / 3 高效率★ / 4 高效率）。 */
    val RAW_COMPRESSION_TYPE = PropSpec(0xD016, PropType.UINT8)
    /** 长曝光降噪（0=关 / 1=开）。 */
    val NOISE_REDUCTION = PropSpec(0xD06B, PropType.UINT8)
    /** 高 ISO 降噪（0=关 / 2=低 / 3=标准 / 4=高）。 */
    val NOISE_REDUCTION_HI_ISO = PropSpec(0xD070, PropType.UINT16)
    /** 暗角控制（0=关 / 2=低 / 3=标准 / 4=高）。 */
    val VIGNETTE_CONTROL = PropSpec(0xD0F7, PropType.UINT16)
    /** 自动失真控制（0=关 / 1=开）。 */
    val AUTO_DISTORTION = PropSpec(0xD0F8, PropType.UINT8)
    /** 衍射补偿（0=关 / 1=开）。 */
    val DIFFRACTION_COMPENSATION = PropSpec(0xD0BA, PropType.UINT8)
    /** 减震（0=关 / 1=标准 / 2=运动，随镜头支持）。 */
    val VIBRATION_REDUCTION = PropSpec(0xD138, PropType.UINT8)
    /** ISO 步长（2=1/3 档 / 6=1 档）。 */
    val ISO_STEP = PropSpec(0xD055, PropType.UINT8)
    /** 曝光延迟（0=关 / 2=0.2s / 5=0.5s / 10=1s / 20=2s / 30=3s）。 */
    val EXPOSURE_DELAY = PropSpec(0xD06A, PropType.UINT8)
    /** 闪烁减少（照片，0=关 / 1=开）。 */
    val FLICKER_REDUCTION_SETTING = PropSpec(0xD0B7, PropType.UINT8)
    /** 闪烁减少频率（视频，0=50Hz / 1=60Hz / 0xFF=自动）。 */
    val DECREASE_FLICKER = PropSpec(0xD034, PropType.UINT8)
    /** 对象侦测 AF（0=关 / 1=自动 / 2=人物 / 3=动物 / 4=车辆 / 5=鸟类 / 6=飞机）。 */
    val AF_SUBJECT_DETECTION = PropSpec(0x0001D005, PropType.UINT8)
    /** 宽区域 AF C1 对焦区域尺寸（高字节宽 × 低字节高）。 */
    val WIDE_AREA_AF_C1 = PropSpec(0x0001D046, PropType.UINT16)
    /** 宽区域 AF C2 对焦区域尺寸（高字节宽 × 低字节高）。 */
    val WIDE_AREA_AF_C2 = PropSpec(0x0001D047, PropType.UINT16)
    /** 对焦跟踪锁定（1=高灵敏度 .. 5=低灵敏度）。 */
    val AF_STILL_LOCK_ON_ACROSS = PropSpec(0xD046, PropType.UINT8)
    /** AF-C 优先级选择（0=释放 / 2=对焦+释放 / 3=对焦）。 */
    val DYNAMIC_AF_ON_AF_C = PropSpec(0xD048, PropType.UINT8)
    /** AF-S 优先级选择（0=释放 / 3=对焦）。 */
    val DYNAMIC_AF_ON_AF_S = PropSpec(0xD049, PropType.UINT8)
    /** 内置闪光模式（0=TTL / 1=手动）。 */
    val INTERNAL_FLASH_MODE = PropSpec(0xD167, PropType.UINT8)
    /** 闪光补偿（INT8，单位 1/6 EV，-18..+18；规范为只读）。 */
    val FLASH_COMPENSATION = PropSpec(0xD124, PropType.INT8)
    /** 闪光同步速度（高 16 位分子 / 低 16 位分母；bit31=自动 FP）。 */
    val FLASH_SYNC_SPEED = PropSpec(0xD074, PropType.UINT32)
    /** 慢速闪光下限（高 16 位分子 / 低 16 位分母）。 */
    val FLASH_SLOW_SPEED_LIMIT = PropSpec(0xD075, PropType.UINT32)
    /** 用户模式（U1/U2/U3）实际拍摄模式编码（0..18 场景，19=P，20=S，21=A，22=M，23=AUTO）。 */
    val USER_MODE = PropSpec(0xD0FC, PropType.UINT8)
    /** 色调模式（4 字节扩展属性码）：0=SDR / 2=HLG。 */
    val TONE_MODE = PropSpec(0x0001D01C, PropType.UINT8)
    /** 静音模式（电子快门，4 字节扩展属性码）：0=关 / 1=开，需用 0x943B/0x943C 读写。 */
    val SILENT_MODE = PropSpec(0x0001D011, PropType.UINT8)
}

/**
 * 设备属性读取/写入（Z50II MTP 规范 6.5）：
 * 读取 0x1015，写入 0x943C（数据阶段携带 DevicePropValue 数据集）。
 */
class DevicePropController(private val session: PtpIpSession) {
    /** 完整属性描述：GetSet 可写标记 + 当前值 + 支持的枚举值（GetDevicePropDesc 0x1014）。 */
    suspend fun desc(spec: PropSpecs.PropSpec): PtpDataCodec.PropDesc? {
        val response = session.sendCommand(NkOps.GetDevicePropDesc, listOf(spec.code))
        if (response.code != NkOps.OK) return null
        return PtpDataCodec.parsePropDesc(response.data)
    }

    /** 相机实际支持的枚举值（GetDevicePropDesc 0x1014）。 */
    suspend fun supportedValues(spec: PropSpecs.PropSpec): List<Long> {
        val response = session.sendCommand(NkOps.GetDevicePropDesc, listOf(spec.code))
        if (response.code != NkOps.OK) return emptyList()
        return PtpDataCodec.parsePropDescEnums(response.data)
    }

    suspend fun read(spec: PropSpecs.PropSpec): Long? {
        val response = session.sendCommand(NkOps.GetDevicePropValue, listOf(spec.code))
        if (response.code != NkOps.OK) return null
        return decodeNumeric(spec.type, response.data)
    }

    suspend fun write(spec: PropSpecs.PropSpec, value: Long): Boolean {
        if (spec.type == PropType.STR) return false
        val payload = DevicePropValueCodec.encode(spec.type.mtoCode, value)
        // SnapBridge fb/cd/mb：写入用 0x1016 SetDevicePropValue（2 字节属性码 + 裸值数据）。
        return session.sendCommandWithData(NkOps.SetDevicePropValue, listOf(spec.code), payload)
            .code == NkOps.OK
    }

    /** 读取字符串属性（0x5003 ImageSize 等）：1 字节长度 + UTF-16LE。 */
    suspend fun readString(spec: PropSpecs.PropSpec): String? {
        val response = session.sendCommand(NkOps.GetDevicePropValue, listOf(spec.code))
        if (response.code != NkOps.OK) return null
        return DevicePropValueCodec.decodeString(response.data)
    }

    /** 写入字符串属性：1 字节 UTF-16 码元长度 + UTF-16LE。 */
    suspend fun writeString(spec: PropSpecs.PropSpec, value: String): Boolean {
        val payload = DevicePropValueCodec.encodeString(value)
        return session.sendCommandWithData(NkOps.SetDevicePropValue, listOf(spec.code), payload)
            .code == NkOps.OK
    }

    private fun decodeNumeric(type: PropType, data: ByteArray): Long? = try {
        when (type) {
            PropType.INT8 -> DevicePropValueCodec.decodeInt8(data)
            PropType.UINT8 -> DevicePropValueCodec.decodeUInt8(data).toLong()
            PropType.UINT16 -> DevicePropValueCodec.decodeUInt16(data).toLong()
            PropType.INT16 -> DevicePropValueCodec.decodeInt16(data).toLong()
            PropType.INT32 -> DevicePropValueCodec.decodeInt32(data).toLong()
            PropType.UINT32 -> DevicePropValueCodec.decodeUInt32(data)
            PropType.STR -> null
        }
    } catch (_: Exception) {
        null
    }

    /** 4 字节扩展属性描述（0x943A GetDevicePropDescEx）。 */
    suspend fun descEx(spec: PropSpecs.PropSpec): PtpDataCodec.PropDesc? {
        val response = session.sendCommand(NkOps.GetDevicePropDescEx, listOf(spec.code))
        if (response.code != NkOps.OK) return null
        return PtpDataCodec.parsePropDesc(response.data, extendedCode = true)
    }

    /** 4 字节扩展属性读取（0x943B GetDevicePropValueEx）；空数据/不支持返回 null。 */
    suspend fun readEx(spec: PropSpecs.PropSpec): Long? {
        val response = session.sendCommand(NkOps.GetDevicePropValueEx, listOf(spec.code))
        if (response.code != NkOps.OK || response.data.isEmpty()) return null
        return decodeNumeric(spec.type, response.data)
    }

    /** 4 字节扩展属性写入（0x943C SetDevicePropValueEx）。 */
    suspend fun writeEx(spec: PropSpecs.PropSpec, value: Long): Boolean {
        if (spec.type == PropType.STR) return false
        val payload = DevicePropValueCodec.encode(spec.type.mtoCode, value)
        return session.sendCommandWithData(NkOps.SetDevicePropValueEx, listOf(spec.code), payload)
            .code == NkOps.OK
    }

    /**
     * 注册属性组（规范 6.2.2.8，0x943D）：
     * 数据阶段为 NumElement(4 LE) + DevicePropCode[](4 LE each)；组号范围 1..32，
     * 注册信息在会话结束前一直有效，之后可用 [readPropGroupValues] 一次命令读取整组。
     */
    suspend fun registerPropGroup(group: Int, specs: List<PropSpecs.PropSpec>): Boolean {
        if (group !in 1..32 || specs.isEmpty()) return false
        val buffer = ByteBuffer.allocate(4 + specs.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(specs.size)
        specs.forEach { buffer.putInt(it.code) }
        val response = session.sendCommandWithData(
            NkOps.RegisterDevicePropGroup,
            listOf(group),
            buffer.array(),
        )
        return response.code == NkOps.OK
    }

    /**
     * 一次命令读取已注册属性组内全部属性值（规范 6.2.2.10，0x943F）。
     * 失败/不支持/解析失败返回 null，由调用方回退逐属性读取。
     */
    suspend fun readPropGroupValues(group: Int): Map<Int, Long>? {
        val response = session.sendCommand(NkOps.GetDevicePropValueList, listOf(group))
        if (response.code != NkOps.OK) return null
        return PtpDataCodec.parsePropValueList(response.data)
    }
}
