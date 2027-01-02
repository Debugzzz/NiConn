package com.niconn.tools.params

/** 参数置灰规则与候选选项顺序。 */
object ParamsRules {
    private const val BULB_RAW = 0xFFFFFFFFL
    private const val TIME_RAW = 0xFFFFFFFDL

    private const val FOCUS_MODE_AF_S = 0L
    private const val FOCUS_MODE_AF_C = 1L
    private const val FOCUS_MODE_MF = 4L
    private const val FOCUS_MODE_AF_A = 5L

    private const val AF_SINGLE = 0x8010L
    private const val AF_AUTO_AREA = 0x8011L
    private const val AF_DYNAMIC_S = 0x0002L
    private const val AF_3D_TRACKING = 0x8012L
    private const val AF_DYNAMIC_M = 0x8013L
    private const val AF_DYNAMIC_L = 0x8014L
    private const val AF_PINPOINT = 0x8017L
    private const val AF_WIDE_S = 0x8018L
    private const val AF_WIDE_L = 0x8019L
    private const val AF_WIDE_C1 = 0x801EL
    private const val AF_WIDE_C2 = 0x801FL

    private val FOCUS_MODE_OPTIONS = listOf(0L, 1L, 5L, 4L)

    private val APERTURE_FALLBACK = listOf(
        170L, 200L, 220L, 280L, 320L, 350L, 400L, 450L, 500L, 560L,
        630L, 710L, 800L, 900L, 1000L, 1100L, 1300L, 1400L, 1600L,
    )

    private val ISO_FALLBACK = listOf(
        100L, 200L, 400L, 800L, 1600L, 3200L, 6400L, 12800L, 25600L, 51200L,
    )

    private val EV_FALLBACK = (-15..15).map { it * 333L }

    private val WB_FALLBACK = listOf(
        0x0002L, 0x0004L, 0x0005L, 0x0006L, 0x0007L,
        0x8010L, 0x8011L, 0x8012L, 0x8013L, 0x8016L,
    )

    private val METERING_FALLBACK = listOf(0x0002L, 0x0003L, 0x0004L, 0x8010L)

    private val SHUTTER_FALLBACK = listOf(
        2L, 3L, 4L, 5L, 6L, 8L, 10L, 13L, 16L, 20L, 25L, 31L, 40L, 50L, 62L, 80L,
        100L, 125L, 166L, 250L, 333L, 500L, 666L, 1000L, 1250L, 1666L, 2500L, 3333L,
        4000L, 5000L, 6250L, 7692L, 10000L, 13000L, 16000L, 20000L, 25000L, 30000L,
        40000L, 50000L, 60000L, 80000L, 100000L, 130000L, 150000L, 200000L,
        250000L, 300000L,
    )

    private val FOCUS_AREA_AF_S = listOf(
        AF_SINGLE, AF_AUTO_AREA, AF_WIDE_S, AF_WIDE_L, AF_WIDE_C1, AF_WIDE_C2, AF_PINPOINT,
    )

    private val FOCUS_AREA_AF_C = listOf(
        AF_SINGLE, AF_AUTO_AREA, AF_3D_TRACKING, AF_DYNAMIC_S, AF_DYNAMIC_M, AF_DYNAMIC_L,
        AF_WIDE_S, AF_WIDE_L, AF_WIDE_C1, AF_WIDE_C2,
    )

    private val FOCUS_AREA_MF = listOf(AF_SINGLE)

    private val ISO_AUTO_OPTIONS = listOf(0L, 1L)

    private val ISO_AUTO_HIGH_LIMIT_FALLBACK = listOf(
        200L, 250L, 320L, 400L, 500L, 640L, 800L, 1000L, 1250L, 1600L, 2000L, 2500L,
        3200L, 4000L, 5000L, 6400L, 8000L, 10000L, 12800L, 16000L, 20000L, 25600L,
        32000L, 40000L, 51200L, 64000L, 80000L, 102400L, 204800L,
    )

    /** ISOAutoShutterTime 0xD164 规范值：高 16 位分子 / 低 16 位分母，0xFFFFFFFF=自动。 */
    private val ISO_AUTO_MIN_SHUTTER_FALLBACK = listOf(
        0x000107D0L, 0x00010640L, 0x000104E2L, 0x000103E8L, 0x00010320L, 0x00010280L,
        0x000101F4L, 0x00010190L, 0x00010140L, 0x000100FAL, 0x000100C8L, 0x000100A0L,
        0x0001007DL, 0x00010064L, 0x00010050L, 0x0001003CL, 0x00010032L, 0x00010028L,
        0x0001001EL, 0x00010019L, 0x00010014L, 0x0001000FL, 0x0001000DL, 0x0001000AL,
        0x00010008L, 0x00010006L, 0x00010005L, 0x00010004L, 0x00010003L, 0x000A0019L,
        0x00010002L, 0x000A0010L, 0x000A000DL, 0x00010001L, 0x00020001L, 0x00040001L,
        0x00080001L, 0x000F0001L, 0x001E0001L, 0xFFFFFFFFL,
    )

    private val ACTIVE_D_LIGHTING_FALLBACK = listOf(0L, 2L, 3L, 4L, 5L, 0xFFFFL)
    private val HDR_MODE_FALLBACK = listOf(0L, 1L, 0x101L)
    private val HDR_STRENGTH_FALLBACK = listOf(2L, 3L, 4L, 5L, 0xFFFFL)
    private val SHUTTER_TYPE_FALLBACK = listOf(0L, 1L, 2L)
    private val COLOR_SPACE_FALLBACK = listOf(0L, 1L)
    private val TONE_MODE_FALLBACK = listOf(0L, 2L)

    private val EXPOSURE_EV_STEP_FALLBACK = listOf(2L, 3L, 6L)
    private val ISO_STEP_FALLBACK = listOf(2L, 6L)
    private val EXPOSURE_DELAY_FALLBACK = listOf(0L, 2L, 5L, 10L, 20L, 30L)
    private val FLICKER_REDUCTION_FALLBACK = listOf(0L, 1L)
    private val FLICKER_FREQUENCY_FALLBACK = listOf(0L, 1L, 0xFFL)
    private val IMAGE_SIZE_FALLBACK = listOf(0L, 1L, 2L)
    private val COMPRESSION_FALLBACK = listOf(0L, 2L, 4L, 7L, 8L, 10L, 12L)
    private val RAW_COMPRESSION_FALLBACK = listOf(0L, 3L, 4L)
    private val NOISE_REDUCTION_FALLBACK = listOf(0L, 1L)
    private val NOISE_REDUCTION_HI_ISO_FALLBACK = listOf(0L, 2L, 3L, 4L)
    private val VIGNETTE_CONTROL_FALLBACK = listOf(0L, 2L, 3L, 4L)
    private val AUTO_DISTORTION_FALLBACK = listOf(0L, 1L)
    private val DIFFRACTION_COMPENSATION_FALLBACK = listOf(0L, 1L)
    private val VIBRATION_REDUCTION_FALLBACK = listOf(0L, 1L, 2L)
    private val AF_SUBJECT_DETECTION_FALLBACK = listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L)
    private val AF_C_PRIORITY_FALLBACK = listOf(0L, 2L, 3L)
    private val AF_S_PRIORITY_FALLBACK = listOf(0L, 3L)
    private val AF_LOCK_ON_FALLBACK = listOf(1L, 2L, 3L, 4L, 5L)

    /** 宽区域 AF C1/C2：高字节宽、低字节高，w 1..19 步进 2，h 1..11 步进 2，共 60 项。 */
    private val WIDE_AREA_AF_FALLBACK: List<Long> = (1..19 step 2).flatMap { w ->
        (1..11 step 2).map { h -> ((w shl 8) or h).toLong() }
    }

    private val INTERNAL_FLASH_MODE_FALLBACK = listOf(0L, 1L)
    private val FLASH_COMPENSATION_FALLBACK = (-18..18).map { it.toLong() }
    private val FLASH_SYNC_SPEED_FALLBACK = listOf(
        0x800100FAL, 0x800100C8L, 0x000100C8L, 0x000100A0L,
        0x0001007DL, 0x00010064L, 0x00010050L, 0x0001003CL,
    )
    private val FLASH_SLOW_SPEED_LIMIT_FALLBACK = listOf(
        0x0001003CL, 0x0001001EL, 0x0001000FL, 0x00010008L,
        0x00010004L, 0x00010002L, 0x00010001L, 0x00020001L,
        0x00040001L, 0x00080001L, 0x000F0001L, 0x001E0001L,
    )

    /** 色调模式优先使用实时轮询到的 ToneMode 值；未加载时回退到优化校准阶段读取的 HLG 标记。 */
    private fun isHlgTone(state: ParamsUiState): Boolean =
        state.items[ParamKey.TONE_MODE]?.rawValue?.let { it == 2L } ?: state.pictureControl.hlgTone

    fun groupKeys(group: ParamGroup): List<ParamKey> =
        ParamKey.entries.filter { it.group == group }

    fun lockReason(state: ParamsUiState, key: ParamKey): ParamLock? {
        if (!state.connected) return ParamLock.CAMERA_READ_ONLY
        val item = state.items[key]
        if (item?.readOnlyByCamera == true) return ParamLock.CAMERA_READ_ONLY
        val mode = state.effectiveMode
        return when (key) {
            ParamKey.APERTURE -> when (mode) {
                ShootMode.P, ShootMode.S -> ParamLock.MODE_AUTO_MATCH
                ShootMode.AUTO, ShootMode.SCENE -> ParamLock.MODE_LOCKED
                else -> null
            }
            ParamKey.SHUTTER -> when (mode) {
                ShootMode.P, ShootMode.A -> ParamLock.MODE_AUTO_MATCH
                ShootMode.AUTO, ShootMode.SCENE -> ParamLock.MODE_LOCKED
                ShootMode.M, ShootMode.S -> {
                    val raw = item?.rawValue
                    if (raw == BULB_RAW || raw == TIME_RAW) ParamLock.BULB_LOCK else null
                }
                null -> null
            }
            ParamKey.ISO, ParamKey.WB, ParamKey.METERING, ParamKey.ISO_AUTO -> when (mode) {
                ShootMode.AUTO, ShootMode.SCENE -> ParamLock.MODE_LOCKED
                else -> null
            }
            ParamKey.EV, ParamKey.FOCUS_MODE -> null
            ParamKey.ISO_AUTO_HIGH_LIMIT, ParamKey.ISO_AUTO_MIN_SHUTTER -> when {
                mode == ShootMode.AUTO || mode == ShootMode.SCENE -> ParamLock.MODE_LOCKED
                state.items[ParamKey.ISO_AUTO]?.rawValue != 1L -> ParamLock.ISO_AUTO_OFF
                else -> null
            }
            ParamKey.SHUTTER_TYPE -> when {
                mode == ShootMode.AUTO || mode == ShootMode.SCENE -> ParamLock.MODE_LOCKED
                state.electronicShutter == true -> ParamLock.SILENT_MODE_ON
                else -> null
            }
            ParamKey.ACTIVE_D_LIGHTING, ParamKey.HDR_MODE -> when {
                mode == ShootMode.AUTO || mode == ShootMode.SCENE -> ParamLock.MODE_LOCKED
                isHlgTone(state) -> ParamLock.HLG_TONE
                else -> null
            }
            ParamKey.COLOR_SPACE -> if (isHlgTone(state)) ParamLock.HLG_TONE else null
            ParamKey.TONE_MODE -> when (mode) {
                ShootMode.SCENE -> ParamLock.MODE_LOCKED
                else -> null
            }
            ParamKey.HDR_STRENGTH -> when {
                mode == ShootMode.AUTO || mode == ShootMode.SCENE -> ParamLock.MODE_LOCKED
                isHlgTone(state) -> ParamLock.HLG_TONE
                state.items[ParamKey.HDR_MODE]?.rawValue != 1L &&
                    state.items[ParamKey.HDR_MODE]?.rawValue != 0x101L -> ParamLock.HDR_OFF
                else -> null
            }
            ParamKey.FOCUS_AREA -> {
                if (state.items[ParamKey.FOCUS_MODE]?.rawValue == FOCUS_MODE_MF) {
                    ParamLock.MF_FIXED_SINGLE
                } else {
                    null
                }
            }
            ParamKey.IMAGE_SIZE ->
                if (state.items[ParamKey.COMPRESSION]?.rawValue == 7L) {
                    ParamLock.RAW_FORMAT
                } else {
                    null
                }
            ParamKey.NOISE_REDUCTION ->
                if (state.electronicShutter == true) ParamLock.SILENT_MODE_ON else null
            ParamKey.FLICKER_REDUCTION -> when {
                state.electronicShutter == true -> ParamLock.SILENT_MODE_ON
                state.items[ParamKey.HDR_MODE]?.rawValue == 1L ||
                    state.items[ParamKey.HDR_MODE]?.rawValue == 0x101L -> ParamLock.HDR_ON
                else -> null
            }
            ParamKey.AF_SUBJECT_DETECTION ->
                if (mode == ShootMode.SCENE) ParamLock.MODE_LOCKED else null
            ParamKey.WIDE_AREA_AF_C1, ParamKey.WIDE_AREA_AF_C2 ->
                if (state.items[ParamKey.FOCUS_MODE]?.rawValue == FOCUS_MODE_MF) {
                    ParamLock.MF_LOCKED
                } else {
                    null
                }
            ParamKey.INTERNAL_FLASH_MODE, ParamKey.FLASH_SYNC_SPEED, ParamKey.FLASH_SLOW_SPEED_LIMIT -> when {
                mode == ShootMode.AUTO || mode == ShootMode.SCENE -> ParamLock.MODE_LOCKED
                else -> null
            }
            ParamKey.EXPOSURE_EV_STEP, ParamKey.ISO_STEP, ParamKey.EXPOSURE_DELAY,
            ParamKey.FLICKER_FREQUENCY, ParamKey.COMPRESSION, ParamKey.RAW_COMPRESSION,
            ParamKey.NOISE_REDUCTION_HI_ISO, ParamKey.VIGNETTE_CONTROL, ParamKey.AUTO_DISTORTION,
            ParamKey.DIFFRACTION_COMPENSATION, ParamKey.VIBRATION_REDUCTION,
            ParamKey.AF_C_PRIORITY, ParamKey.AF_S_PRIORITY, ParamKey.AF_LOCK_ON,
            ParamKey.FLASH_COMPENSATION -> null
        }
    }

    fun isEditable(state: ParamsUiState, key: ParamKey): Boolean = lockReason(state, key) == null

    fun options(state: ParamsUiState, key: ParamKey): List<Long> {
        if (key == ParamKey.FOCUS_MODE) return FOCUS_MODE_OPTIONS
        val cameraOptions = state.items[key]?.options.orEmpty()
        if (key == ParamKey.FOCUS_AREA) {
            val allowed = when (state.items[ParamKey.FOCUS_MODE]?.rawValue) {
                FOCUS_MODE_MF -> FOCUS_AREA_MF
                FOCUS_MODE_AF_S -> FOCUS_AREA_AF_S
                FOCUS_MODE_AF_C, FOCUS_MODE_AF_A -> FOCUS_AREA_AF_C
                else -> FOCUS_AREA_AF_C
            }
            val filtered = if (cameraOptions.isEmpty()) {
                allowed
            } else {
                allowed.filter { it in cameraOptions }.ifEmpty { allowed }
            }
            val current = state.items[ParamKey.FOCUS_AREA]?.rawValue
            return if (current != null && current !in filtered) listOf(current) + filtered else filtered
        }
        if (cameraOptions.isNotEmpty()) return cameraOptions
        return when (key) {
            ParamKey.APERTURE -> APERTURE_FALLBACK
            ParamKey.SHUTTER -> SHUTTER_FALLBACK
            ParamKey.ISO -> ISO_FALLBACK
            ParamKey.EV -> EV_FALLBACK
            ParamKey.ISO_AUTO -> ISO_AUTO_OPTIONS
            ParamKey.ISO_AUTO_HIGH_LIMIT -> ISO_AUTO_HIGH_LIMIT_FALLBACK
            ParamKey.ISO_AUTO_MIN_SHUTTER -> ISO_AUTO_MIN_SHUTTER_FALLBACK
            ParamKey.SHUTTER_TYPE -> SHUTTER_TYPE_FALLBACK
            ParamKey.WB -> WB_FALLBACK
            ParamKey.METERING -> METERING_FALLBACK
            ParamKey.ACTIVE_D_LIGHTING -> ACTIVE_D_LIGHTING_FALLBACK
            ParamKey.COLOR_SPACE -> COLOR_SPACE_FALLBACK
            ParamKey.TONE_MODE -> TONE_MODE_FALLBACK
            ParamKey.HDR_MODE -> HDR_MODE_FALLBACK
            ParamKey.HDR_STRENGTH -> HDR_STRENGTH_FALLBACK
            ParamKey.FOCUS_MODE -> FOCUS_MODE_OPTIONS
            ParamKey.FOCUS_AREA -> FOCUS_AREA_AF_C
            ParamKey.EXPOSURE_EV_STEP -> EXPOSURE_EV_STEP_FALLBACK
            ParamKey.ISO_STEP -> ISO_STEP_FALLBACK
            ParamKey.EXPOSURE_DELAY -> EXPOSURE_DELAY_FALLBACK
            ParamKey.FLICKER_REDUCTION -> FLICKER_REDUCTION_FALLBACK
            ParamKey.FLICKER_FREQUENCY -> FLICKER_FREQUENCY_FALLBACK
            ParamKey.IMAGE_SIZE -> IMAGE_SIZE_FALLBACK
            ParamKey.COMPRESSION -> COMPRESSION_FALLBACK
            ParamKey.RAW_COMPRESSION -> RAW_COMPRESSION_FALLBACK
            ParamKey.NOISE_REDUCTION -> NOISE_REDUCTION_FALLBACK
            ParamKey.NOISE_REDUCTION_HI_ISO -> NOISE_REDUCTION_HI_ISO_FALLBACK
            ParamKey.VIGNETTE_CONTROL -> VIGNETTE_CONTROL_FALLBACK
            ParamKey.AUTO_DISTORTION -> AUTO_DISTORTION_FALLBACK
            ParamKey.DIFFRACTION_COMPENSATION -> DIFFRACTION_COMPENSATION_FALLBACK
            ParamKey.VIBRATION_REDUCTION -> VIBRATION_REDUCTION_FALLBACK
            ParamKey.AF_SUBJECT_DETECTION -> AF_SUBJECT_DETECTION_FALLBACK
            ParamKey.AF_C_PRIORITY -> AF_C_PRIORITY_FALLBACK
            ParamKey.AF_S_PRIORITY -> AF_S_PRIORITY_FALLBACK
            ParamKey.AF_LOCK_ON -> AF_LOCK_ON_FALLBACK
            ParamKey.WIDE_AREA_AF_C1, ParamKey.WIDE_AREA_AF_C2 -> WIDE_AREA_AF_FALLBACK
            ParamKey.INTERNAL_FLASH_MODE -> INTERNAL_FLASH_MODE_FALLBACK
            ParamKey.FLASH_COMPENSATION -> FLASH_COMPENSATION_FALLBACK
            ParamKey.FLASH_SYNC_SPEED -> FLASH_SYNC_SPEED_FALLBACK
            ParamKey.FLASH_SLOW_SPEED_LIMIT -> FLASH_SLOW_SPEED_LIMIT_FALLBACK
        }
    }
}
