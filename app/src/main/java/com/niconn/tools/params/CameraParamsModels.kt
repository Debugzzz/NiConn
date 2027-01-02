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

enum class ParamGroup { EXPOSURE, EXPOSURE_AID, COLOR, QUALITY, LENS, HDR, FOCUS, FLASH }

enum class ParamKey(val spec: PropSpecs.PropSpec, val group: ParamGroup) {
    APERTURE(PropSpecs.APERTURE, ParamGroup.EXPOSURE),
    SHUTTER(PropSpecs.SHUTTER, ParamGroup.EXPOSURE),
    ISO(PropSpecs.ISO, ParamGroup.EXPOSURE),
    EV(PropSpecs.EV, ParamGroup.EXPOSURE),
    ISO_AUTO(PropSpecs.ISO_AUTO_CONTROL, ParamGroup.EXPOSURE),
    ISO_AUTO_HIGH_LIMIT(PropSpecs.ISO_AUTO_HIGH_LIMIT, ParamGroup.EXPOSURE),
    ISO_AUTO_MIN_SHUTTER(PropSpecs.ISO_AUTO_SHUTTER_TIME, ParamGroup.EXPOSURE),
    SHUTTER_TYPE(PropSpecs.SHUTTER_TYPE, ParamGroup.EXPOSURE),
    EXPOSURE_EV_STEP(PropSpecs.EXPOSURE_EV_STEP, ParamGroup.EXPOSURE_AID),
    ISO_STEP(PropSpecs.ISO_STEP, ParamGroup.EXPOSURE_AID),
    EXPOSURE_DELAY(PropSpecs.EXPOSURE_DELAY, ParamGroup.EXPOSURE_AID),
    FLICKER_REDUCTION(PropSpecs.FLICKER_REDUCTION_SETTING, ParamGroup.EXPOSURE_AID),
    FLICKER_FREQUENCY(PropSpecs.DECREASE_FLICKER, ParamGroup.EXPOSURE_AID),
    WB(PropSpecs.WHITE_BALANCE, ParamGroup.COLOR),
    METERING(Specs.METERING, ParamGroup.COLOR),
    ACTIVE_D_LIGHTING(PropSpecs.ACTIVE_D_LIGHTING, ParamGroup.COLOR),
    COLOR_SPACE(PropSpecs.COLOR_SPACE, ParamGroup.COLOR),
    TONE_MODE(PropSpecs.TONE_MODE, ParamGroup.COLOR),
    IMAGE_SIZE(PropSpecs.IMAGE_SIZE, ParamGroup.QUALITY),
    COMPRESSION(PropSpecs.COMPRESSION_SETTING, ParamGroup.QUALITY),
    RAW_COMPRESSION(PropSpecs.RAW_COMPRESSION_TYPE, ParamGroup.QUALITY),
    NOISE_REDUCTION(PropSpecs.NOISE_REDUCTION, ParamGroup.QUALITY),
    NOISE_REDUCTION_HI_ISO(PropSpecs.NOISE_REDUCTION_HI_ISO, ParamGroup.QUALITY),
    VIGNETTE_CONTROL(PropSpecs.VIGNETTE_CONTROL, ParamGroup.LENS),
    AUTO_DISTORTION(PropSpecs.AUTO_DISTORTION, ParamGroup.LENS),
    DIFFRACTION_COMPENSATION(PropSpecs.DIFFRACTION_COMPENSATION, ParamGroup.LENS),
    VIBRATION_REDUCTION(PropSpecs.VIBRATION_REDUCTION, ParamGroup.LENS),
    HDR_MODE(PropSpecs.HDR_MODE, ParamGroup.HDR),
    HDR_STRENGTH(PropSpecs.HDR_STRENGTH, ParamGroup.HDR),
    FOCUS_MODE(PropSpecs.FOCUS_MODE, ParamGroup.FOCUS),
    FOCUS_AREA(PropSpecs.AF_AREA_MODE, ParamGroup.FOCUS),
    AF_SUBJECT_DETECTION(PropSpecs.AF_SUBJECT_DETECTION, ParamGroup.FOCUS),
    AF_C_PRIORITY(PropSpecs.DYNAMIC_AF_ON_AF_C, ParamGroup.FOCUS),
    AF_S_PRIORITY(PropSpecs.DYNAMIC_AF_ON_AF_S, ParamGroup.FOCUS),
    AF_LOCK_ON(PropSpecs.AF_STILL_LOCK_ON_ACROSS, ParamGroup.FOCUS),
    WIDE_AREA_AF_C1(PropSpecs.WIDE_AREA_AF_C1, ParamGroup.FOCUS),
    WIDE_AREA_AF_C2(PropSpecs.WIDE_AREA_AF_C2, ParamGroup.FOCUS),
    INTERNAL_FLASH_MODE(PropSpecs.INTERNAL_FLASH_MODE, ParamGroup.FLASH),
    FLASH_COMPENSATION(PropSpecs.FLASH_COMPENSATION, ParamGroup.FLASH),
    FLASH_SYNC_SPEED(PropSpecs.FLASH_SYNC_SPEED, ParamGroup.FLASH),
    FLASH_SLOW_SPEED_LIMIT(PropSpecs.FLASH_SLOW_SPEED_LIMIT, ParamGroup.FLASH),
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

    /** 自动 ISO 关闭时，上限 / 最低快门不可调。 */
    ISO_AUTO_OFF,

    /** HDR 关闭时，HDR 强度不可调。 */
    HDR_OFF,

    /** 静音模式（电子快门）开启时，快门类型不可调。 */
    SILENT_MODE_ON,

    /** HLG 色调下不可调。 */
    HLG_TONE,

    /** RAW 格式下不可调（如 RAW 单格式时的图像尺寸）。 */
    RAW_FORMAT,

    /** HDR 开启时不可调。 */
    HDR_ON,

    /** 手动对焦（MF）下不可调。 */
    MF_LOCKED,
}

data class ParamItemState(
    val rawValue: Long? = null,
    val options: List<Long> = emptyList(),
    val readOnlyByCamera: Boolean = false,
    /** 字符串属性（ImageSize）的选项索引 → 相机返回文本。 */
    val optionLabels: Map<Long, String> = emptyMap(),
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
