package com.niconn.tools.params

import com.niconn.service.PropSpecs
import com.niconn.service.PropType

/** 本地补充的属性规格（PropSpecs 中尚未定义的项）。 */
object Specs {
    /** 测光模式（0x500B，UINT16）。 */
    val METERING = PropSpecs.PropSpec(0x500B, PropType.UINT16)
}

/** 拍摄模式（EXPOSURE_MODE 0x500E）。 */
enum class ShootMode(val raw: Long, val code: String) {
    M(0x0001L, "M"),
    P(0x0002L, "P"),
    A(0x0003L, "A"),
    S(0x0004L, "S"),
    AUTO(0x8010L, "AUTO"),
    SCENE(0x8018L, "SCN"),
    ;

    companion object {
        fun fromRawOrNull(raw: Long?): ShootMode? =
            if (raw == null) null else entries.firstOrNull { it.raw == raw }
    }
}

enum class ParamGroup { EXPOSURE, COLOR, FOCUS }

enum class ParamKey(val spec: PropSpecs.PropSpec, val group: ParamGroup) {
    APERTURE(PropSpecs.APERTURE, ParamGroup.EXPOSURE),
    SHUTTER(PropSpecs.SHUTTER, ParamGroup.EXPOSURE),
    ISO(PropSpecs.ISO, ParamGroup.EXPOSURE),
    EV(PropSpecs.EV, ParamGroup.EXPOSURE),
    WB(PropSpecs.WHITE_BALANCE, ParamGroup.COLOR),
    METERING(Specs.METERING, ParamGroup.COLOR),
    FOCUS_MODE(PropSpecs.FOCUS_MODE, ParamGroup.FOCUS),
    FOCUS_AREA(PropSpecs.AF_AREA_MODE, ParamGroup.FOCUS),
}

/** 参数被置灰/锁定原因。 */
enum class ParamLock {
    /** 相机标记为只读（GetSet=0）或未连接。 */
    CAMERA_READ_ONLY,

    /** 当前拍摄模式下由相机自动匹配（可读不可手动设，如 P 档光圈/快门）。 */
    MODE_AUTO_MATCH,

    /** 当前拍摄模式不允许调整（如 AUTO/SCENE 下的曝光相关项）。 */
    MODE_LOCKED,

    /** M/S 档下当前快门为 Bulb/Time，需用专用快门控制。 */
    BULB_LOCK,

    /** MF 下对焦区域固定为单点。 */
    MF_FIXED_SINGLE,
}

data class ParamItemState(
    val rawValue: Long? = null,
    val options: List<Long> = emptyList(),
    val readOnlyByCamera: Boolean = false,
)

data class ParamsUiState(
    val connected: Boolean = false,
    val loaded: Boolean = false,
    val modeRaw: Long? = null,
    /** "P","A","S","M","AUTO","SCN","U1","U2","U3"；未知显示 "--"。 */
    val modeCode: String? = null,
    /** U1-U3 解析 UserMode 后的实际模式。 */
    val effectiveMode: ShootMode? = null,
    val items: Map<ParamKey, ParamItemState> = emptyMap(),
    val busy: Boolean = false,
    val lastSyncAtMs: Long = 0L,
    val error: String? = null,
    val pictureControl: PictureControlState = PictureControlState(),
    /** 相机静音模式（电子快门，SilentMode 0x0001D011）：true=开 / false=关；未读取或相机不支持为 null。 */
    val electronicShutter: Boolean? = null,
)
