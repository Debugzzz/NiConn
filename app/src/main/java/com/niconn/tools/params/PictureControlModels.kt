package com.niconn.tools.params

import com.niconn.service.PropSpecs
import com.niconn.service.PropType

/** 优化校准（Picture Control）属性规格。 */
object PictureControlSpecs {
    /** ActivePicCtrlItem：当前优化校准项（UINT16，Get/Set）。 */
    val ACTIVE_ITEM: PropSpecs.PropSpec = PropSpecs.PropSpec(0xD200, PropType.UINT16)

    /** 规范 9.9 中表示“自动”的哨兵值。 */
    const val AUTO_VALUE: Int = -128

    /** 标准数据集大小（CustomCurveFlag=0）。 */
    const val DATA_SIZE: Int = 36

    /** 带自定义曲线时的数据集大小（CustomCurveFlag=1，追加 578 字节曲线数据）。 */
    const val DATA_SIZE_WITH_CURVE: Int = 614
}

/**
 * 优化校准可微调字段。
 * 字段顺序与规范 9.9/9.10 的 PictureControl DataSet / Capability DataSet 保持一致
 * （QUICK_SHARP_FLAG 是开关位，不在 Capability 序列中）。
 */
enum class PictureControlField {
    APPLY_LEVEL,
    QUICK_SHARP_FLAG,
    QUICK_SHARP,
    SHARPENING,
    MIDDLE_RANGE_SHARPENING,
    CLARITY,
    CONTRAST,
    BRIGHTNESS,
    SATURATION,
    HUE,
    FILTER_EFFECTS,
    TONING,
    TONING_DENSITY,
}

/** 优化校准不可调的原因。 */
enum class PictureControlLock {
    DISCONNECTED,
    SCENE_MODE,
    HLG_TONE,
    CAMERA_READ_ONLY,
    UNSUPPORTED,
}

/**
 * 完整的 PictureControl DataSet（规范 9.9）。
 * 数值大多以 1/4 档存储（例如 Contrast=4 表示 +1.0），-128 表示自动。
 * 自定义曲线数据保持不透明，仅原样回写。
 */
data class PictureControlData(
    val base: Int,
    val registrationName: String = "",
    val applyLevel: Int = 0,
    val quickSharpFlag: Int = 0,
    val quickSharp: Int = 0,
    val sharpening: Int = 0,
    val middleRangeSharpening: Int = 0,
    val clarity: Int = 0,
    val contrast: Int = 0,
    val brightness: Int = 0,
    val saturation: Int = 0,
    val hue: Int = 0,
    val filterEffects: Int = 0,
    val toning: Int = 0,
    val toningDensity: Int = 0,
    val customCurveFlag: Int = 0,
    val customCurveData: List<Byte> = emptyList(),
) {
    val hasCustomCurve: Boolean get() = customCurveFlag != 0
    val datasetSize: Int get() = if (hasCustomCurve) PictureControlSpecs.DATA_SIZE_WITH_CURVE else PictureControlSpecs.DATA_SIZE
}

/**
 * PictureControlCapability DataSet（规范 9.10）：
 * flags 保存 12 个可调字段的能力字节（0x80 可选 / 0x01 支持自动），
 * defaultQuickSharpLevel 为默认快速锐化等级（-128 表示自动或未提供）。
 */
data class PictureControlCapability(
    val flags: Map<PictureControlField, Int> = emptyMap(),
    val defaultQuickSharpLevel: Int = 0,
) {
    /** 该字段是否可调（能力字节 bit7 = 0x80）。 */
    fun supports(field: PictureControlField): Boolean =
        ((flags[field] ?: 0) and 0x80) != 0

    /** 该字段是否支持自动值（能力字节 bit0 = 0x01）。 */
    fun supportsAuto(field: PictureControlField): Boolean =
        ((flags[field] ?: 0) and 0x01) != 0
}

/** GetPicCtrlDataList (0x9443) 的单个元素。 */
data class PictureControlListItem(
    val item: Int,
    val defaultData: PictureControlData,
    val currentData: PictureControlData,
)

/** GetPicCtrlCapabilityList (0x9444) 的单个元素。 */
data class PictureControlCapabilityItem(
    val item: Int,
    val capability: PictureControlCapability,
)

/** 参数设置中优化校准区域的实时状态。 */
data class PictureControlState(
    /** 已成功读取到当前优化校准项与数据集。 */
    val loaded: Boolean = false,
    /** ActivePicCtrlItem（1..120 / 201..209）。 */
    val item: Int? = null,
    /** 当前优化校准的实时参数。 */
    val data: PictureControlData? = null,
    /** 当前优化校准的默认参数（用于“恢复默认”）。 */
    val defaultData: PictureControlData? = null,
    /** 当前优化校准的能力信息。 */
    val capability: PictureControlCapability? = null,
    /** 相机返回的可用优化校准项列表（按展示顺序）。 */
    val items: List<Int> = emptyList(),
    /** ActivePicCtrlItem GetSet=0。 */
    val readOnly: Boolean = false,
    /** 相机照片色调模式为 HLG（ToneMode=2）：规范禁止修改优化校准。 */
    val hlgTone: Boolean = false,
    /** 相机不支持优化校准读写或操作失败。 */
    val unsupported: Boolean = false,
    /** 正在向相机实时查询优化校准目录/数据。 */
    val querying: Boolean = false,
    /** 相机返回的优化校准注册名（item → registrationName，仅非空项）。 */
    val names: Map<Int, String> = emptyMap(),
)

/**
 * 单个可微调字段的控件规格：
 * - 数值型：min..max，步进 step（原始存储值）；
 * - 枚举型：enumValues 非空；
 * - autoAllowed：允许选择“自动”（写入 -128）；
 * - ignored：当前状态下被相机忽略（如快速锐化开启时的锐化三件套、色调=黑白时的色调浓度）。
 */
data class PictureControlFieldSpec(
    val field: PictureControlField,
    val min: Int,
    val max: Int,
    val step: Int = 1,
    val autoAllowed: Boolean = false,
    val enumValues: List<Int>? = null,
    val enabled: Boolean = true,
    val ignored: Boolean = false,
)
