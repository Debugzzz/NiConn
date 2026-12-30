package com.niconn.tools.params

import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpDataCodec
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController

/**
 * Z50II 优化校准（Picture Control）协议控制器：
 * ActivePicCtrlItem 属性（6.5.14.1）+ 专用命令（6.2.9）。
 */
class PictureControlController(private val session: PtpIpSession) {
    private val props = DevicePropController(session)

    suspend fun activeItemDesc(): PtpDataCodec.PropDesc? =
        props.desc(PictureControlSpecs.ACTIVE_ITEM)

    suspend fun readActiveItem(): Long? =
        props.read(PictureControlSpecs.ACTIVE_ITEM)

    suspend fun writeActiveItem(item: Int): Boolean =
        props.write(PictureControlSpecs.ACTIVE_ITEM, item.toLong())

    /** GetPicCtrlDataList (0x9443)：获取全部优化校准项及其默认/当前数据集。 */
    suspend fun fetchDataList(): List<PictureControlListItem>? {
        val response = session.sendCommand(
            OP_GET_DATA_LIST,
            listOf(0xFFFFFFFF.toInt(), 0),
        )
        if (response.code != NkOps.OK) return null
        return PictureControlCodec.parseDataList(response.data)
    }

    /** GetPicCtrlData (0x90CC)：获取指定项的当前或默认数据集（照片拍摄菜单）。 */
    suspend fun fetchData(item: Int, default: Boolean = false): PictureControlData? {
        val response = session.sendCommand(
            OP_GET_DATA,
            listOf(item, if (default) 1 else 0, 0),
        )
        if (response.code != NkOps.OK) return null
        return PictureControlCodec.parseData(response.data)
    }

    /** GetPicCtrlCapability (0x90CF)：获取指定项的能力数据集（照片拍摄菜单）。 */
    suspend fun fetchCapability(item: Int): PictureControlCapability? {
        val response = session.sendCommand(OP_GET_CAPABILITY, listOf(item, 0))
        if (response.code != NkOps.OK) return null
        return PictureControlCodec.parseCapability(response.data)
    }

    /** ToneMode（0x0001D01C, UINT8, 4 字节属性码）：0=SDR / 2=HLG；失败/不支持返回 null。 */
    suspend fun readToneMode(): Int? {
        val response = session.sendCommand(NkOps.GetDevicePropValueEx, listOf(TONE_MODE_PROP))
        if (response.code != NkOps.OK || response.data.isEmpty()) return null
        return response.data[0].toInt() and 0xFF
    }

    /** GetPicCtrlCapabilityList (0x9444)：获取全部优化校准项的能力列表。 */
    suspend fun fetchCapabilityList(): List<PictureControlCapabilityItem>? {
        val response = session.sendCommand(
            OP_GET_CAPABILITY_LIST,
            listOf(0xFFFFFFFF.toInt(), 0),
        )
        if (response.code != NkOps.OK) return null
        return PictureControlCodec.parseCapabilityList(response.data)
    }

    /**
     * SetPicCtrlData (0x90CD)：
     * 参数顺序为 PicCtrlItem、ModifiedFlag、ShootingMode(0=照片拍摄菜单)。
     */
    suspend fun setData(
        item: Int,
        modified: Boolean = true,
        data: PictureControlData,
    ): Boolean {
        val response = session.sendCommandWithData(
            OP_SET_DATA,
            listOf(item, if (modified) 1 else 0, 0),
            PictureControlCodec.encodeData(data),
        )
        return response.code == NkOps.OK
    }

    companion object {
        const val OP_GET_DATA_LIST = 0x9443
        const val OP_GET_DATA = 0x90CC
        const val OP_SET_DATA = 0x90CD
        const val OP_GET_CAPABILITY = 0x90CF
        const val OP_GET_CAPABILITY_LIST = 0x9444
        const val TONE_MODE_PROP = 0x0001D01C
    }
}
