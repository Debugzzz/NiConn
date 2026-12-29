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
            ParamKey.ISO, ParamKey.WB, ParamKey.METERING -> when (mode) {
                ShootMode.AUTO, ShootMode.SCENE -> ParamLock.MODE_LOCKED
                else -> null
            }
            ParamKey.EV, ParamKey.FOCUS_MODE -> null
            ParamKey.FOCUS_AREA -> {
                if (state.items[ParamKey.FOCUS_MODE]?.rawValue == FOCUS_MODE_MF) {
                    ParamLock.MF_FIXED_SINGLE
                } else {
                    null
                }
            }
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
            ParamKey.WB -> WB_FALLBACK
            ParamKey.METERING -> METERING_FALLBACK
            ParamKey.FOCUS_MODE -> FOCUS_MODE_OPTIONS
            ParamKey.FOCUS_AREA -> FOCUS_AREA_AF_C
        }
    }
}
