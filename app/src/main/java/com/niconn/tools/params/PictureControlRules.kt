package com.niconn.tools.params

/** 优化校准（Picture Control）的锁定原因、字段读写与可调字段规格。 */
object PictureControlRules {
    /** 固定展示顺序（规范 9.9 DataSet 字段顺序）。 */
    private val FIELD_ORDER = listOf(
        PictureControlField.APPLY_LEVEL,
        PictureControlField.QUICK_SHARP_FLAG,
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

    /** QuickSharpFlag=1 时相机忽略的三个锐化字段（规范 9.9.4）。 */
    private val QUICK_SHARP_IGNORED_FIELDS = setOf(
        PictureControlField.SHARPENING,
        PictureControlField.MIDDLE_RANGE_SHARPENING,
        PictureControlField.CLARITY,
    )

    private val QUICK_SHARP_FLAG_VALUES = listOf(0, 1)
    private val FILTER_EFFECTS_VALUES = listOf(0, 1, 2, 3, 4)
    private val TONING_VALUES = (0..9).toList()

    /**
     * 优化校准整体是否锁定。
     * 优先级：未连接 → 不支持 → SCENE 模式 → 相机只读。
     * loaded=false 但未标记 unsupported 属于加载中，不算锁定（由 UI 显示读取中）；
     * HLG_TONE 留给未来 HLG 数据集使用，当前无数据时不返回。
     */
    fun lockReason(state: ParamsUiState): PictureControlLock? {
        if (!state.connected) return PictureControlLock.DISCONNECTED
        val pc = state.pictureControl
        if (pc.unsupported) return PictureControlLock.UNSUPPORTED
        if (state.effectiveMode == ShootMode.SCENE) return PictureControlLock.SCENE_MODE
        if (pc.hlgTone) return PictureControlLock.HLG_TONE
        if (pc.readOnly) return PictureControlLock.CAMERA_READ_ONLY
        return null
    }

    fun isLocked(state: ParamsUiState): Boolean = lockReason(state) != null

    /** 单色系（Monochrome / Flat Monochrome / Deep Tone Monochrome），规范 9.9.1。 */
    fun isMonochromeBase(base: Int): Boolean =
        base == 4 || base == 9 || base == 10

    /** 灵活颜色 / 云创自定义优化校准（base=0，相机不支持在机上或 App 内微调）。 */
    fun isFlexibleColor(data: PictureControlData): Boolean = data.base == 0

    /** 当前优化校准是否存在可用微调字段（false 时面板仅可切换风格）。 */
    fun hasAdjustableFields(state: ParamsUiState): Boolean = fieldSpecs(state).isNotEmpty()

    /**
     * Z50II（固件 V1.04 实测）的 PTP 只返回 Custom Picture Control 槽位 201..209，
     * 不返回相机菜单中可选的 Cloud Picture Control 槽位；此时显示保存为自定义槽位的提示。
     */
    fun shouldShowCloudUnsupportedHint(items: List<Int>, cameraModel: String?): Boolean {
        val normalized = cameraModel?.replace(" ", "")?.uppercase().orEmpty()
        val isZ50II = normalized.contains("Z50II") || normalized.contains("Z50_2")
        return isZ50II && items.isNotEmpty() && items.none { it in 301..309 }
    }

    fun fieldValue(data: PictureControlData, field: PictureControlField): Int = when (field) {
        PictureControlField.APPLY_LEVEL -> data.applyLevel
        PictureControlField.QUICK_SHARP_FLAG -> data.quickSharpFlag
        PictureControlField.QUICK_SHARP -> data.quickSharp
        PictureControlField.SHARPENING -> data.sharpening
        PictureControlField.MIDDLE_RANGE_SHARPENING -> data.middleRangeSharpening
        PictureControlField.CLARITY -> data.clarity
        PictureControlField.CONTRAST -> data.contrast
        PictureControlField.BRIGHTNESS -> data.brightness
        PictureControlField.SATURATION -> data.saturation
        PictureControlField.HUE -> data.hue
        PictureControlField.FILTER_EFFECTS -> data.filterEffects
        PictureControlField.TONING -> data.toning
        PictureControlField.TONING_DENSITY -> data.toningDensity
    }

    /** 修改单个字段，其余字段（含 base/名称/自定义曲线）原样保留。 */
    fun withField(
        data: PictureControlData,
        field: PictureControlField,
        value: Int,
    ): PictureControlData = when (field) {
        PictureControlField.APPLY_LEVEL -> data.copy(applyLevel = value)
        PictureControlField.QUICK_SHARP_FLAG -> data.copy(
            quickSharpFlag = value,
            // 规范 9.9.5：QuickSharpFlag=Off 时 QuickSharp 不可为 Auto；关闭开关时归一为 0。
            quickSharp = if (value == 0 && data.quickSharp == PictureControlSpecs.AUTO_VALUE) 0 else data.quickSharp,
        )
        PictureControlField.QUICK_SHARP -> data.copy(
            quickSharp = if (value == PictureControlSpecs.AUTO_VALUE && data.quickSharpFlag == 0) 0 else value,
        )
        PictureControlField.SHARPENING -> data.copy(sharpening = value)
        PictureControlField.MIDDLE_RANGE_SHARPENING -> data.copy(middleRangeSharpening = value)
        PictureControlField.CLARITY -> data.copy(clarity = value)
        PictureControlField.CONTRAST -> data.copy(contrast = value)
        PictureControlField.BRIGHTNESS -> data.copy(brightness = value)
        PictureControlField.SATURATION -> data.copy(saturation = value)
        PictureControlField.HUE -> data.copy(hue = value)
        PictureControlField.FILTER_EFFECTS -> data.copy(filterEffects = value)
        PictureControlField.TONING -> data.copy(toning = value)
        PictureControlField.TONING_DENSITY -> data.copy(toningDensity = value)
    }

    /**
     * 根据当前 data / capability / item 生成可调字段规格（固定展示顺序）。
     *
     * capability 优先：capability != null 时，除 QUICK_SHARP_FLAG 固定输出外，
     * 仅输出 capability.supports(field) 为 true 的字段，autoAllowed 取 capability.supportsAuto(field)。
     * capability == null 时使用规范 9.9 的静态兜底规则（base=0 的灵活颜色 / 云创
     * 自定义项除外，始终返回空列表，避免把不可调项伪装成可调）：
     * - 滤镜效果 / 色调 / 色调浓度仅在单色系（base 4/9/10）下输出；
     * - 单色系的亮度/饱和度/色相固定为 0（min=max=0）；
     * - 快速锐化 Auto 仅在 QuickSharpFlag=1 时允许（规范 9.9.5：Flag=Invalid 时不能设 Auto）。
     *
     * 数值范围来源与保守策略：
     * 规范 9.9.6~9.9.15 的“Available values for each picture control”表在纯文本提取中
     * 列对齐难以可靠还原到每个 BasePictureControl，这里采用规范内覆盖各风格的保守通用范围
     * （原始存储值为 1/4 档，步进 1）：
     * Sharpen -12..36、MiddleRangeSharpening/Clarity -20..20、Contrast -12..12、
     * Brightness -6..6、Saturation/Hue -12..12、ToningDensity 0..28（均为整数步进）。
     * 负数 Auto 值 -128 不包含在 min..max 中，UI 仅在 autoAllowed=true 时可写。
     */
    fun fieldSpecs(state: ParamsUiState): List<PictureControlFieldSpec> {
        val data = state.pictureControl.data ?: return emptyList()
        val capability = state.pictureControl.capability
        // 灵活颜色 / 云创自定义项（base=0）不可微调；capability 缺失时也不回退静态字段。
        if (capability == null && isFlexibleColor(data)) return emptyList()
        val monochrome = isMonochromeBase(data.base)
        val specs = ArrayList<PictureControlFieldSpec>(FIELD_ORDER.size)
        for (field in FIELD_ORDER) {
            if (field == PictureControlField.QUICK_SHARP_FLAG) {
                // 相机能力明确表示不支持快速锐化时，不展示开关。
                if (capability != null && !capability.supports(PictureControlField.QUICK_SHARP)) continue
            } else {
                if (capability != null) {
                    if (!capability.supports(field)) continue
                } else if (!supportsInFallback(field, monochrome)) {
                    continue
                }
            }
            specs += buildSpec(field, data, capability, monochrome)
        }
        return specs
    }

    private fun supportsInFallback(field: PictureControlField, monochrome: Boolean): Boolean =
        when (field) {
            PictureControlField.FILTER_EFFECTS,
            PictureControlField.TONING,
            PictureControlField.TONING_DENSITY,
            -> monochrome
            else -> true
        }

    private fun buildSpec(
        field: PictureControlField,
        data: PictureControlData,
        capability: PictureControlCapability?,
        monochrome: Boolean,
    ): PictureControlFieldSpec {
        val hasCapability = capability != null
        val range = rangeFor(field, monochrome, hasCapability)
        val enumValues = when (field) {
            PictureControlField.QUICK_SHARP_FLAG -> QUICK_SHARP_FLAG_VALUES
            PictureControlField.FILTER_EFFECTS -> FILTER_EFFECTS_VALUES
            PictureControlField.TONING -> TONING_VALUES
            else -> null
        }
        val autoAllowed = when {
            field == PictureControlField.QUICK_SHARP_FLAG -> false
            // 规范 9.9.5：QuickSharpFlag=Off 时 QuickSharp 不可设为 Auto（无论能力位如何）。
            field == PictureControlField.QUICK_SHARP -> data.quickSharpFlag != 0 &&
                (capability?.supportsAuto(field) ?: true)
            capability != null -> capability.supportsAuto(field)
            else -> false
        }
        val ignoredByQuickSharp =
            data.quickSharpFlag != 0 && field in QUICK_SHARP_IGNORED_FIELDS
        val ignoredByToning =
            field == PictureControlField.TONING_DENSITY && data.toning == 0
        val ignored = ignoredByQuickSharp || ignoredByToning
        return PictureControlFieldSpec(
            field = field,
            min = range.first,
            max = range.last,
            step = if (field == PictureControlField.APPLY_LEVEL) 10 else 1,
            autoAllowed = autoAllowed,
            enumValues = enumValues,
            enabled = !ignored,
            ignored = ignored,
        )
    }

    private fun rangeFor(
        field: PictureControlField,
        monochrome: Boolean,
        hasCapability: Boolean,
    ): IntRange = when (field) {
        PictureControlField.APPLY_LEVEL -> 0..100
        PictureControlField.QUICK_SHARP_FLAG -> 0..1
        PictureControlField.QUICK_SHARP -> -2..2
        PictureControlField.SHARPENING -> -12..36
        PictureControlField.MIDDLE_RANGE_SHARPENING -> -20..20
        PictureControlField.CLARITY -> -20..20
        PictureControlField.CONTRAST -> -12..12
        // 能力数据存在时以相机能力为准；缺失能力数据时单色系固定为 0。
        PictureControlField.BRIGHTNESS ->
            if (!hasCapability && monochrome) 0..0 else -6..6
        PictureControlField.SATURATION ->
            if (!hasCapability && monochrome) 0..0 else -12..12
        PictureControlField.HUE ->
            if (!hasCapability && monochrome) 0..0 else -12..12
        PictureControlField.FILTER_EFFECTS -> 0..4
        PictureControlField.TONING -> 0..9
        PictureControlField.TONING_DENSITY -> 0..28
    }
}
