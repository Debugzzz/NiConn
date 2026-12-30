package com.niconn.tools.params

/** 优化校准项名称、字段标签与取值的中英文显示文本。 */
object PictureControlFormat {
    /**
     * ActivePicCtrlItem / BasePictureControl → 显示名称（规范 9.9.1）。
     * 内置与创意优化校准始终使用本地化名称；自定义优化校准（201..209）在注册名与当前语言匹配时优先使用，
     * 否则回退到本地化的「自定义 N / Custom N」。未知项始终回退到本地化名称。
     */
    fun itemName(item: Int, english: Boolean = false, customName: String? = null): String {
        if (item in 201..209) {
            val registered = customName?.trim()
            if (!registered.isNullOrEmpty() && matchesLanguage(registered, english)) return registered
        }
        return builtinItemName(item, english)
    }

    /** 中文模式要求名称至少含一个 CJK 字符；英文模式要求不含 CJK 字符。 */
    private fun matchesLanguage(name: String, english: Boolean): Boolean {
        val hasCjk = name.any { it in '\u4e00'..'\u9fff' }
        return if (english) !hasCjk else hasCjk
    }

    private fun builtinItemName(item: Int, english: Boolean): String = when (item) {
        1 -> pick(english, "标准", "Standard")
        2 -> pick(english, "自然", "Neutral")
        3 -> pick(english, "鲜艳", "Vivid")
        4 -> pick(english, "单色", "Monochrome")
        5 -> pick(english, "人像", "Portrait")
        6 -> pick(english, "风景", "Landscape")
        7 -> pick(english, "平面", "Flat")
        8 -> pick(english, "自动", "Auto")
        9 -> pick(english, "平面单色", "Flat Monochrome")
        10 -> pick(english, "深色调单色", "Deep Tone Monochrome")
        11 -> pick(english, "丰盈人像", "Rich Tone Portrait")
        101 -> pick(english, "梦幻", "Dream")
        102 -> pick(english, "清晨", "Morning")
        103 -> pick(english, "流行", "Pop")
        104 -> pick(english, "星期日", "Sunday")
        105 -> pick(english, "忧郁", "Somber")
        106 -> pick(english, "戏剧", "Drama")
        107 -> pick(english, "寂静", "Silence")
        108 -> pick(english, "漂白", "Bleach")
        109 -> pick(english, "怀旧", "Melancholic")
        110 -> pick(english, "纯净", "Pure")
        111 -> pick(english, "牛仔", "Denim")
        112 -> pick(english, "玩具", "Toy")
        113 -> pick(english, "棕褐", "Sepia")
        114 -> pick(english, "蓝调", "Blue")
        115 -> pick(english, "红调", "Red")
        116 -> pick(english, "粉调", "Pink")
        117 -> pick(english, "炭笔", "Charcoal")
        118 -> pick(english, "石墨", "Graphite")
        119 -> pick(english, "黑白", "Binary")
        120 -> pick(english, "碳素", "Carbon")
        in 201..209 -> {
            val n = item - 200
            if (english) "Custom $n" else "自定义 $n"
        }
        else -> if (english) "Picture Control $item" else "优化校准 $item"
    }

    /** 字段标签。 */
    fun fieldLabel(field: PictureControlField, english: Boolean = false): String =
        when (field) {
            PictureControlField.APPLY_LEVEL -> pick(english, "效果级别", "Effect level")
            PictureControlField.QUICK_SHARP_FLAG -> pick(english, "快速锐化", "Quick sharpening")
            PictureControlField.QUICK_SHARP -> pick(english, "快速锐化等级", "Quick sharp level")
            PictureControlField.SHARPENING -> pick(english, "锐化", "Sharpening")
            PictureControlField.MIDDLE_RANGE_SHARPENING ->
                pick(english, "中等范围锐化", "Mid-range sharpening")
            PictureControlField.CLARITY -> pick(english, "清晰度", "Clarity")
            PictureControlField.CONTRAST -> pick(english, "对比度", "Contrast")
            PictureControlField.BRIGHTNESS -> pick(english, "亮度", "Brightness")
            PictureControlField.SATURATION -> pick(english, "饱和度", "Saturation")
            PictureControlField.HUE -> pick(english, "色相", "Hue")
            PictureControlField.FILTER_EFFECTS -> pick(english, "滤镜效果", "Filter effects")
            PictureControlField.TONING -> pick(english, "色调", "Toning")
            PictureControlField.TONING_DENSITY -> pick(english, "色调浓度", "Toning density")
        }

    /** 原始字段值 → 标签；-128 显示为“自动”（仅对应字段支持时由调用方提供该选项）。 */
    fun valueLabel(
        field: PictureControlField,
        value: Int,
        english: Boolean = false,
    ): String = when (field) {
        PictureControlField.APPLY_LEVEL ->
            if (value == PictureControlSpecs.AUTO_VALUE) auto(english) else value.toString()
        PictureControlField.QUICK_SHARP_FLAG -> when (value) {
            0 -> pick(english, "关闭", "Off")
            1 -> pick(english, "开启", "On")
            else -> value.toString()
        }
        PictureControlField.QUICK_SHARP -> when {
            value == PictureControlSpecs.AUTO_VALUE -> auto(english)
            value > 0 -> "+$value"
            else -> value.toString()
        }
        PictureControlField.SHARPENING,
        PictureControlField.MIDDLE_RANGE_SHARPENING,
        PictureControlField.CLARITY,
        PictureControlField.CONTRAST,
        PictureControlField.BRIGHTNESS,
        PictureControlField.SATURATION,
        PictureControlField.HUE,
        -> if (value == PictureControlSpecs.AUTO_VALUE) auto(english) else formatQuarter(value)
        PictureControlField.TONING_DENSITY ->
            if (value == PictureControlSpecs.AUTO_VALUE) auto(english) else value.toString()
        PictureControlField.FILTER_EFFECTS -> when (value) {
            0 -> pick(english, "关闭", "Off")
            1 -> pick(english, "黄", "Yellow")
            2 -> pick(english, "橙", "Orange")
            3 -> pick(english, "红", "Red")
            4 -> pick(english, "绿", "Green")
            else -> value.toString()
        }
        PictureControlField.TONING -> when (value) {
            0 -> pick(english, "黑白", "B&W")
            1 -> pick(english, "棕褐", "Sepia")
            2 -> pick(english, "蓝晒", "Cyanotype")
            3 -> pick(english, "红", "Red")
            4 -> pick(english, "黄", "Yellow")
            5 -> pick(english, "绿", "Green")
            6 -> pick(english, "蓝绿", "Blue Green")
            7 -> pick(english, "蓝", "Blue")
            8 -> pick(english, "蓝紫", "Purple Blue")
            9 -> pick(english, "红紫", "Red Purple")
            else -> value.toString()
        }
    }

    /** 原始值按 1/4 档显示：正数带 +，最多两位小数、至少一位小数（如 4→+1.0、1→+0.25、-2→-0.5、0→0.0）。 */
    private fun formatQuarter(value: Int): String {
        val sign = when {
            value > 0 -> "+"
            value < 0 -> "-"
            else -> ""
        }
        val magnitude = if (value == Int.MIN_VALUE) Int.MAX_VALUE else kotlin.math.abs(value)
        val whole = magnitude / 4
        val fraction = when (magnitude % 4) {
            0 -> ".0"
            1 -> ".25"
            2 -> ".5"
            else -> ".75"
        }
        return "$sign$whole$fraction"
    }

    private fun auto(english: Boolean): String = pick(english, "自动", "Auto")

    private fun pick(english: Boolean, zh: String, en: String): String =
        if (english) en else zh
}
