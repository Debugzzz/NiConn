package com.niconn.tools.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParamsRulesTest {
    private fun state(
        mode: ShootMode? = null,
        connected: Boolean = true,
        shutterRaw: Long? = 40L,
        focusModeRaw: Long? = 0L,
        focusAreaRaw: Long? = 0x8010L,
        items: Map<ParamKey, ParamItemState>? = null,
        modeCode: String? = mode?.code,
        electronicShutter: Boolean? = null,
        pictureControl: PictureControlState = PictureControlState(),
    ): ParamsUiState = ParamsUiState(
        connected = connected,
        loaded = connected,
        modeRaw = mode?.raw,
        modeCode = modeCode,
        effectiveMode = mode,
        items = items ?: mapOf(
            ParamKey.SHUTTER to ParamItemState(shutterRaw),
            ParamKey.FOCUS_MODE to ParamItemState(focusModeRaw),
            ParamKey.FOCUS_AREA to ParamItemState(focusAreaRaw),
            ParamKey.ISO_AUTO to ParamItemState(1L),
            ParamKey.HDR_MODE to ParamItemState(1L),
        ),
        electronicShutter = electronicShutter,
        pictureControl = pictureControl,
    )

    private fun assertLocksForAllKeys(
        s: ParamsUiState,
        label: String,
        expected: Map<ParamKey, ParamLock> = emptyMap(),
    ) {
        for (key in ParamKey.entries) {
            assertEquals("$label $key", expected[key], ParamsRules.lockReason(s, key))
        }
    }

    @Test
    fun lockMatrixForSixShootModes() {
        // 默认 items 中 HDR_MODE=1，因此 FLICKER_REDUCTION 受 HDR_ON 依赖锁定
        // M
        assertLocksForAllKeys(
            state(ShootMode.M),
            "M",
            mapOf(ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON),
        )
        // P：光圈/快门自动匹配
        assertLocksForAllKeys(
            state(ShootMode.P),
            "P",
            mapOf(
                ParamKey.APERTURE to ParamLock.MODE_AUTO_MATCH,
                ParamKey.SHUTTER to ParamLock.MODE_AUTO_MATCH,
                ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON,
            ),
        )
        // A：快门自动匹配，光圈可调
        assertLocksForAllKeys(
            state(ShootMode.A),
            "A",
            mapOf(
                ParamKey.SHUTTER to ParamLock.MODE_AUTO_MATCH,
                ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON,
            ),
        )
        // S：光圈自动匹配，快门可调
        assertLocksForAllKeys(
            state(ShootMode.S),
            "S",
            mapOf(
                ParamKey.APERTURE to ParamLock.MODE_AUTO_MATCH,
                ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON,
            ),
        )
        // AUTO / SCENE：模式锁定项 + 依赖锁定项
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val expected = mutableMapOf(
                ParamKey.APERTURE to ParamLock.MODE_LOCKED,
                ParamKey.SHUTTER to ParamLock.MODE_LOCKED,
                ParamKey.ISO to ParamLock.MODE_LOCKED,
                ParamKey.WB to ParamLock.MODE_LOCKED,
                ParamKey.METERING to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO_HIGH_LIMIT to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO_MIN_SHUTTER to ParamLock.MODE_LOCKED,
                ParamKey.SHUTTER_TYPE to ParamLock.MODE_LOCKED,
                ParamKey.ACTIVE_D_LIGHTING to ParamLock.MODE_LOCKED,
                ParamKey.HDR_MODE to ParamLock.MODE_LOCKED,
                ParamKey.HDR_STRENGTH to ParamLock.MODE_LOCKED,
                ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON,
                ParamKey.INTERNAL_FLASH_MODE to ParamLock.MODE_LOCKED,
                ParamKey.FLASH_SYNC_SPEED to ParamLock.MODE_LOCKED,
                ParamKey.FLASH_SLOW_SPEED_LIMIT to ParamLock.MODE_LOCKED,
            )
            if (mode == ShootMode.SCENE) {
                expected[ParamKey.TONE_MODE] = ParamLock.MODE_LOCKED
                expected[ParamKey.AF_SUBJECT_DETECTION] = ParamLock.MODE_LOCKED
            }
            assertLocksForAllKeys(state(mode), mode.name, expected)
        }
    }

    @Test
    fun cameraReadOnlyTakesPriorityAndDisconnectedIsReadOnly() {
        val disconnected = ParamsUiState()
        for (key in ParamKey.entries) {
            assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(disconnected, key))
        }
        // AUTO 下 ISO 本来 MODE_LOCKED，但相机标记只读时优先 CAMERA_READ_ONLY
        val autoReadOnlyIso = state(
            ShootMode.AUTO,
            items = mapOf(
                ParamKey.ISO to ParamItemState(400L, readOnlyByCamera = true),
                ParamKey.EV to ParamItemState(0L, readOnlyByCamera = true),
                ParamKey.FOCUS_MODE to ParamItemState(4L),
                ParamKey.FOCUS_AREA to ParamItemState(0x8010L, readOnlyByCamera = true),
            ),
        )
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(autoReadOnlyIso, ParamKey.ISO))
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(autoReadOnlyIso, ParamKey.EV))
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(autoReadOnlyIso, ParamKey.FOCUS_AREA))

        // 新参数的依赖锁定/模式锁定也优先被相机只读覆盖
        val newReadOnly = state(
            ShootMode.SCENE,
            items = mapOf(
                ParamKey.COMPRESSION to ParamItemState(7L),
                ParamKey.FLICKER_REDUCTION to ParamItemState(1L, readOnlyByCamera = true),
                ParamKey.IMAGE_SIZE to ParamItemState(0L, readOnlyByCamera = true),
                ParamKey.FLASH_SYNC_SPEED to ParamItemState(0x000100C8L, readOnlyByCamera = true),
            ),
        )
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(newReadOnly, ParamKey.FLICKER_REDUCTION))
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(newReadOnly, ParamKey.IMAGE_SIZE))
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(newReadOnly, ParamKey.FLASH_SYNC_SPEED))
    }

    @Test
    fun isoAutoOffLocksHighLimitAndMinShutter() {
        val off = state(
            ShootMode.M,
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(0L),
                ParamKey.HDR_MODE to ParamItemState(1L),
            ),
        )
        assertNull(ParamsRules.lockReason(off, ParamKey.ISO_AUTO))
        assertEquals(ParamLock.ISO_AUTO_OFF, ParamsRules.lockReason(off, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertEquals(ParamLock.ISO_AUTO_OFF, ParamsRules.lockReason(off, ParamKey.ISO_AUTO_MIN_SHUTTER))

        val on = state(
            ShootMode.M,
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(1L),
            ),
        )
        assertNull(ParamsRules.lockReason(on, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertNull(ParamsRules.lockReason(on, ParamKey.ISO_AUTO_MIN_SHUTTER))

        val missing = state(
            ShootMode.M,
            items = mapOf(ParamKey.HDR_MODE to ParamItemState(1L)),
        )
        assertEquals(ParamLock.ISO_AUTO_OFF, ParamsRules.lockReason(missing, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertEquals(ParamLock.ISO_AUTO_OFF, ParamsRules.lockReason(missing, ParamKey.ISO_AUTO_MIN_SHUTTER))

        // AUTO/SCENE 下模式锁定优先于 ISO_AUTO_OFF
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val locked = state(
                mode,
                items = mapOf(
                    ParamKey.ISO_AUTO to ParamItemState(0L),
                    ParamKey.HDR_MODE to ParamItemState(1L),
                ),
            )
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(locked, ParamKey.ISO_AUTO_HIGH_LIMIT))
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(locked, ParamKey.ISO_AUTO_MIN_SHUTTER))
        }
    }

    @Test
    fun hdrOffLocksHdrStrength() {
        fun hdrState(hdrMode: Long?): ParamsUiState = state(
            ShootMode.M,
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(hdrMode),
            ),
        )
        assertEquals(ParamLock.HDR_OFF, ParamsRules.lockReason(hdrState(0L), ParamKey.HDR_STRENGTH))
        assertNull(ParamsRules.lockReason(hdrState(1L), ParamKey.HDR_STRENGTH))
        assertNull(ParamsRules.lockReason(hdrState(0x101L), ParamKey.HDR_STRENGTH))
        assertEquals(ParamLock.HDR_OFF, ParamsRules.lockReason(hdrState(null), ParamKey.HDR_STRENGTH))
        // HDR_MODE 自身不因 HDR 关闭而锁定
        assertNull(ParamsRules.lockReason(hdrState(0L), ParamKey.HDR_MODE))

        // AUTO/SCENE 下模式锁定优先
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val s = hdrState(0L).copy(effectiveMode = mode)
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.HDR_STRENGTH))
        }
    }

    @Test
    fun silentModeOnLocksShutterType() {
        assertNull(ParamsRules.lockReason(state(ShootMode.M, electronicShutter = false), ParamKey.SHUTTER_TYPE))
        assertNull(ParamsRules.lockReason(state(ShootMode.M, electronicShutter = null), ParamKey.SHUTTER_TYPE))
        assertEquals(
            ParamLock.SILENT_MODE_ON,
            ParamsRules.lockReason(state(ShootMode.M, electronicShutter = true), ParamKey.SHUTTER_TYPE),
        )
        // AUTO/SCENE 下模式锁定优先
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            assertEquals(
                ParamLock.MODE_LOCKED,
                ParamsRules.lockReason(state(mode, electronicShutter = true), ParamKey.SHUTTER_TYPE),
            )
        }
    }

    @Test
    fun hlgToneLocksColorRelatedParams() {
        val hlg = state(ShootMode.M, pictureControl = PictureControlState(hlgTone = true))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlg, ParamKey.ACTIVE_D_LIGHTING))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlg, ParamKey.COLOR_SPACE))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlg, ParamKey.HDR_MODE))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlg, ParamKey.HDR_STRENGTH))
        // HLG 优先于 HDR_OFF
        val hlgHdrOff = state(
            ShootMode.M,
            pictureControl = PictureControlState(hlgTone = true),
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(0L),
            ),
        )
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlgHdrOff, ParamKey.HDR_STRENGTH))
        // 其余新参数不受 HLG 影响；色调模式本身仍可切回 SDR
        assertNull(ParamsRules.lockReason(hlg, ParamKey.ISO_AUTO))
        assertNull(ParamsRules.lockReason(hlg, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertNull(ParamsRules.lockReason(hlg, ParamKey.ISO_AUTO_MIN_SHUTTER))
        assertNull(ParamsRules.lockReason(hlg, ParamKey.SHUTTER_TYPE))
        assertNull(ParamsRules.lockReason(hlg, ParamKey.TONE_MODE))
        assertNull(ParamsRules.lockReason(hlg, ParamKey.NOISE_REDUCTION))
        assertEquals(ParamLock.HDR_ON, ParamsRules.lockReason(hlg, ParamKey.FLICKER_REDUCTION))
        // AUTO/SCENE 下模式锁定优先于 HLG_TONE（COLOR_SPACE 仍为 HLG_TONE）
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val s = state(mode, pictureControl = PictureControlState(hlgTone = true))
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.ACTIVE_D_LIGHTING))
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.HDR_MODE))
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.HDR_STRENGTH))
            assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(s, ParamKey.COLOR_SPACE))
        }
    }

    @Test
    fun autoAndSceneLockNewModeLockedParams() {
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val s = state(
                mode,
                items = mapOf(
                    ParamKey.SHUTTER to ParamItemState(40L),
                    ParamKey.FOCUS_MODE to ParamItemState(0L),
                    ParamKey.FOCUS_AREA to ParamItemState(0x8010L),
                    ParamKey.ISO_AUTO to ParamItemState(0L),
                    ParamKey.HDR_MODE to ParamItemState(0L),
                ),
            )
            val expected = mutableMapOf(
                ParamKey.APERTURE to ParamLock.MODE_LOCKED,
                ParamKey.SHUTTER to ParamLock.MODE_LOCKED,
                ParamKey.ISO to ParamLock.MODE_LOCKED,
                ParamKey.WB to ParamLock.MODE_LOCKED,
                ParamKey.METERING to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO_HIGH_LIMIT to ParamLock.MODE_LOCKED,
                ParamKey.ISO_AUTO_MIN_SHUTTER to ParamLock.MODE_LOCKED,
                ParamKey.SHUTTER_TYPE to ParamLock.MODE_LOCKED,
                ParamKey.ACTIVE_D_LIGHTING to ParamLock.MODE_LOCKED,
                ParamKey.HDR_MODE to ParamLock.MODE_LOCKED,
                ParamKey.HDR_STRENGTH to ParamLock.MODE_LOCKED,
                ParamKey.INTERNAL_FLASH_MODE to ParamLock.MODE_LOCKED,
                ParamKey.FLASH_SYNC_SPEED to ParamLock.MODE_LOCKED,
                ParamKey.FLASH_SLOW_SPEED_LIMIT to ParamLock.MODE_LOCKED,
            )
            if (mode == ShootMode.SCENE) {
                expected[ParamKey.TONE_MODE] = ParamLock.MODE_LOCKED
                expected[ParamKey.AF_SUBJECT_DETECTION] = ParamLock.MODE_LOCKED
            }
            assertLocksForAllKeys(s, mode.name, expected)
        }
    }

    @Test
    fun toneModeLocksOnlyInSceneModeAndDrivesHlgLocks() {
        assertNull(ParamsRules.lockReason(state(ShootMode.M), ParamKey.TONE_MODE))
        assertNull(ParamsRules.lockReason(state(ShootMode.P), ParamKey.TONE_MODE))
        assertNull(ParamsRules.lockReason(state(ShootMode.A), ParamKey.TONE_MODE))
        assertNull(ParamsRules.lockReason(state(ShootMode.S), ParamKey.TONE_MODE))
        assertNull(ParamsRules.lockReason(state(ShootMode.AUTO), ParamKey.TONE_MODE))
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(state(ShootMode.SCENE), ParamKey.TONE_MODE))

        // ToneMode 项自身为 HLG 时直接驱动 HLG 锁定，无需依赖优化校准缓存
        val hlgFromItem = state(
            ShootMode.M,
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(1L),
                ParamKey.TONE_MODE to ParamItemState(2L),
            ),
        )
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlgFromItem, ParamKey.ACTIVE_D_LIGHTING))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlgFromItem, ParamKey.COLOR_SPACE))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlgFromItem, ParamKey.HDR_MODE))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(hlgFromItem, ParamKey.HDR_STRENGTH))
        assertNull(ParamsRules.lockReason(hlgFromItem, ParamKey.TONE_MODE))

        // 已加载 ToneMode=SDR 时以实时值为准
        val sdrOverridesStalePc = state(
            ShootMode.M,
            pictureControl = PictureControlState(hlgTone = true),
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(1L),
                ParamKey.TONE_MODE to ParamItemState(0L),
            ),
        )
        assertNull(ParamsRules.lockReason(sdrOverridesStalePc, ParamKey.ACTIVE_D_LIGHTING))
        assertNull(ParamsRules.lockReason(sdrOverridesStalePc, ParamKey.COLOR_SPACE))
        assertEquals(listOf(0L, 2L), ParamsRules.options(state(ShootMode.M), ParamKey.TONE_MODE))
    }

    @Test
    fun mfLocksFocusAreaToSinglePoint() {
        val s = state(ShootMode.M, focusModeRaw = 4L)
        assertEquals(ParamLock.MF_FIXED_SINGLE, ParamsRules.lockReason(s, ParamKey.FOCUS_AREA))
        assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_MODE))
        assertEquals(listOf(0x8010L), ParamsRules.options(s, ParamKey.FOCUS_AREA))
        // 当前值不在允许集合时置顶，避免当前值无法显示
        val other = state(ShootMode.M, focusModeRaw = 4L, focusAreaRaw = 0x8011L)
        assertEquals(listOf(0x8011L, 0x8010L), ParamsRules.options(other, ParamKey.FOCUS_AREA))
    }

    @Test
    fun bulbAndTimeShutterLockedOnlyInManualModes() {
        for (raw in listOf(0xFFFFFFFFL, 0xFFFFFFFDL)) {
            assertEquals(ParamLock.BULB_LOCK, ParamsRules.lockReason(state(ShootMode.M, shutterRaw = raw), ParamKey.SHUTTER))
            assertEquals(ParamLock.BULB_LOCK, ParamsRules.lockReason(state(ShootMode.S, shutterRaw = raw), ParamKey.SHUTTER))
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(state(ShootMode.P, shutterRaw = raw), ParamKey.SHUTTER))
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(state(ShootMode.A, shutterRaw = raw), ParamKey.SHUTTER))
            assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(state(ShootMode.AUTO, shutterRaw = raw), ParamKey.SHUTTER))
        }
        assertNull(ParamsRules.lockReason(state(ShootMode.M, shutterRaw = 40L), ParamKey.SHUTTER))
    }

    @Test
    fun userModesUseEffectiveMode() {
        val u1Locked = state(
            mode = null,
            modeCode = "U1",
            items = mapOf(
                ParamKey.SHUTTER to ParamItemState(40L),
                ParamKey.FOCUS_MODE to ParamItemState(0L),
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(1L),
            ),
        ).copy(effectiveMode = ShootMode.P)
        assertEquals("U1", u1Locked.modeCode)
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(u1Locked, ParamKey.APERTURE))
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(u1Locked, ParamKey.SHUTTER))

        val u2Manual = u1Locked.copy(modeCode = "U2", effectiveMode = ShootMode.M)
        assertNull(ParamsRules.lockReason(u2Manual, ParamKey.APERTURE))
        assertNull(ParamsRules.lockReason(u2Manual, ParamKey.SHUTTER))

        // effectiveMode 为 null 时不产生模式锁定，但仍保留 HDR 依赖锁定
        val u3Unresolved = u1Locked.copy(modeCode = "U3", effectiveMode = null)
        assertLocksForAllKeys(
            u3Unresolved,
            "effective null",
            mapOf(ParamKey.FLICKER_REDUCTION to ParamLock.HDR_ON),
        )
    }

    @Test
    fun afAreaOptionsFilterAndFallback() {
        val afSAllowed = listOf(0x8010L, 0x8011L, 0x8018L, 0x8019L, 0x801EL, 0x801FL, 0x8017L)
        val afCAllowed = listOf(
            0x8010L, 0x8011L, 0x8012L, 0x0002L, 0x8013L, 0x8014L,
            0x8018L, 0x8019L, 0x801EL, 0x801FL,
        )
        // AF-S：无 camera 选项时用 fallback
        val afS = state(ShootMode.M, focusModeRaw = 0L, focusAreaRaw = null)
        assertEquals(afSAllowed, ParamsRules.options(afS, ParamKey.FOCUS_AREA))
        // AF-S：camera 选项过滤为允许集合，保持 canonical 顺序
        val afSFiltered = state(
            ShootMode.M,
            focusModeRaw = 0L,
            focusAreaRaw = null,
            items = mapOf(
                ParamKey.FOCUS_MODE to ParamItemState(0L),
                ParamKey.FOCUS_AREA to ParamItemState(
                    rawValue = null,
                    options = listOf(0x8011L, 0x8012L, 0x8010L, 0x8013L, 0x801EL),
                ),
            ),
        )
        assertEquals(listOf(0x8010L, 0x8011L, 0x801EL), ParamsRules.options(afSFiltered, ParamKey.FOCUS_AREA))
        // 过滤后为空 -> fallback
        val afSEmptyFilter = state(
            ShootMode.M,
            focusModeRaw = 0L,
            focusAreaRaw = null,
            items = mapOf(
                ParamKey.FOCUS_MODE to ParamItemState(0L),
                ParamKey.FOCUS_AREA to ParamItemState(rawValue = null, options = listOf(0x8012L, 0x8013L)),
            ),
        )
        assertEquals(afSAllowed, ParamsRules.options(afSEmptyFilter, ParamKey.FOCUS_AREA))
        // AF-C / AF-A / 其它 -> AF-C 允许集合
        assertEquals(afCAllowed, ParamsRules.options(state(ShootMode.M, focusModeRaw = 1L, focusAreaRaw = null), ParamKey.FOCUS_AREA))
        assertEquals(afCAllowed, ParamsRules.options(state(ShootMode.M, focusModeRaw = 5L, focusAreaRaw = null), ParamKey.FOCUS_AREA))
        assertEquals(afCAllowed, ParamsRules.options(state(ShootMode.M, focusModeRaw = null, focusAreaRaw = null), ParamKey.FOCUS_AREA))
        // 当前值不在结果中则置顶
        val currentOutside = state(ShootMode.M, focusModeRaw = 0L, focusAreaRaw = 0x8012L)
        assertEquals(listOf(0x8012L) + afSAllowed, ParamsRules.options(currentOutside, ParamKey.FOCUS_AREA))
    }

    @Test
    fun cameraOptionsTakePriorityOtherwiseFallback() {
        val custom = mapOf(
            ParamKey.APERTURE to ParamItemState(280L, options = listOf(200L, 280L, 400L)),
            ParamKey.SHUTTER to ParamItemState(40L, options = listOf(1L, 40L, 100L)),
            ParamKey.ISO to ParamItemState(400L, options = listOf(100L, 400L, 3200L)),
            ParamKey.EV to ParamItemState(0L, options = listOf(-333L, 0L, 333L)),
            ParamKey.ISO_AUTO to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.ISO_AUTO_HIGH_LIMIT to ParamItemState(51200L, options = listOf(100L, 51200L, 204800L)),
            ParamKey.ISO_AUTO_MIN_SHUTTER to ParamItemState(0x0001003CL, options = listOf(0x0001003CL, 0x000107D0L, 0xFFFFFFFFL)),
            ParamKey.SHUTTER_TYPE to ParamItemState(2L, options = listOf(2L, 0L, 1L)),
            ParamKey.WB to ParamItemState(0x0005L, options = listOf(0x0005L, 0x8016L)),
            ParamKey.METERING to ParamItemState(0x0002L, options = listOf(0x0002L, 0x8010L)),
            ParamKey.ACTIVE_D_LIGHTING to ParamItemState(3L, options = listOf(3L, 0xFFFFL)),
            ParamKey.COLOR_SPACE to ParamItemState(0L, options = listOf(1L, 0L)),
            ParamKey.TONE_MODE to ParamItemState(0L, options = listOf(2L, 0L)),
            ParamKey.HDR_MODE to ParamItemState(1L, options = listOf(1L, 0L, 0x101L)),
            ParamKey.HDR_STRENGTH to ParamItemState(0xFFFFL, options = listOf(0xFFFFL, 2L, 3L)),
            ParamKey.FOCUS_MODE to ParamItemState(0L, options = listOf(99L)),
            ParamKey.EXPOSURE_EV_STEP to ParamItemState(6L, options = listOf(6L, 3L, 2L)),
            ParamKey.ISO_STEP to ParamItemState(6L, options = listOf(6L, 2L)),
            ParamKey.EXPOSURE_DELAY to ParamItemState(10L, options = listOf(30L, 10L, 0L)),
            ParamKey.FLICKER_REDUCTION to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.FLICKER_FREQUENCY to ParamItemState(1L, options = listOf(0xFFL, 1L, 0L)),
            ParamKey.IMAGE_SIZE to ParamItemState(2L, options = listOf(2L, 1L, 0L)),
            ParamKey.COMPRESSION to ParamItemState(12L, options = listOf(12L, 8L, 7L, 0L)),
            ParamKey.RAW_COMPRESSION to ParamItemState(4L, options = listOf(4L, 3L, 0L)),
            ParamKey.NOISE_REDUCTION to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.NOISE_REDUCTION_HI_ISO to ParamItemState(4L, options = listOf(4L, 3L, 2L, 0L)),
            ParamKey.VIGNETTE_CONTROL to ParamItemState(4L, options = listOf(4L, 3L, 2L, 0L)),
            ParamKey.AUTO_DISTORTION to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.DIFFRACTION_COMPENSATION to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.VIBRATION_REDUCTION to ParamItemState(2L, options = listOf(2L, 1L, 0L)),
            ParamKey.AF_SUBJECT_DETECTION to ParamItemState(6L, options = listOf(6L, 4L, 0L)),
            ParamKey.AF_C_PRIORITY to ParamItemState(2L, options = listOf(2L, 3L, 0L)),
            ParamKey.AF_S_PRIORITY to ParamItemState(3L, options = listOf(3L, 0L)),
            ParamKey.AF_LOCK_ON to ParamItemState(5L, options = listOf(5L, 3L, 1L)),
            ParamKey.WIDE_AREA_AF_C1 to ParamItemState(3843L, options = listOf(3843L, 775L, 257L)),
            ParamKey.WIDE_AREA_AF_C2 to ParamItemState(775L, options = listOf(775L, 3843L)),
            ParamKey.INTERNAL_FLASH_MODE to ParamItemState(1L, options = listOf(1L, 0L)),
            ParamKey.FLASH_COMPENSATION to ParamItemState(6L, options = listOf(-6L, 0L, 6L)),
            ParamKey.FLASH_SYNC_SPEED to ParamItemState(0x800100FAL, options = listOf(0x800100FAL, 0x000100C8L)),
            ParamKey.FLASH_SLOW_SPEED_LIMIT to ParamItemState(0x0001003CL, options = listOf(0x0001003CL, 0x001E0001L)),
        )
        val s = state(ShootMode.M, items = custom)
        assertEquals(listOf(200L, 280L, 400L), ParamsRules.options(s, ParamKey.APERTURE))
        assertEquals(listOf(1L, 40L, 100L), ParamsRules.options(s, ParamKey.SHUTTER))
        assertEquals(listOf(100L, 400L, 3200L), ParamsRules.options(s, ParamKey.ISO))
        assertEquals(listOf(-333L, 0L, 333L), ParamsRules.options(s, ParamKey.EV))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.ISO_AUTO))
        assertEquals(listOf(100L, 51200L, 204800L), ParamsRules.options(s, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertEquals(
            listOf(0x0001003CL, 0x000107D0L, 0xFFFFFFFFL),
            ParamsRules.options(s, ParamKey.ISO_AUTO_MIN_SHUTTER),
        )
        assertEquals(listOf(2L, 0L, 1L), ParamsRules.options(s, ParamKey.SHUTTER_TYPE))
        assertEquals(listOf(0x0005L, 0x8016L), ParamsRules.options(s, ParamKey.WB))
        assertEquals(listOf(0x0002L, 0x8010L), ParamsRules.options(s, ParamKey.METERING))
        assertEquals(listOf(3L, 0xFFFFL), ParamsRules.options(s, ParamKey.ACTIVE_D_LIGHTING))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.COLOR_SPACE))
        assertEquals(listOf(2L, 0L), ParamsRules.options(s, ParamKey.TONE_MODE))
        assertEquals(listOf(1L, 0L, 0x101L), ParamsRules.options(s, ParamKey.HDR_MODE))
        assertEquals(listOf(0xFFFFL, 2L, 3L), ParamsRules.options(s, ParamKey.HDR_STRENGTH))
        assertEquals(listOf(0L, 1L, 5L, 4L), ParamsRules.options(s, ParamKey.FOCUS_MODE))
        assertEquals(listOf(6L, 3L, 2L), ParamsRules.options(s, ParamKey.EXPOSURE_EV_STEP))
        assertEquals(listOf(6L, 2L), ParamsRules.options(s, ParamKey.ISO_STEP))
        assertEquals(listOf(30L, 10L, 0L), ParamsRules.options(s, ParamKey.EXPOSURE_DELAY))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.FLICKER_REDUCTION))
        assertEquals(listOf(0xFFL, 1L, 0L), ParamsRules.options(s, ParamKey.FLICKER_FREQUENCY))
        assertEquals(listOf(2L, 1L, 0L), ParamsRules.options(s, ParamKey.IMAGE_SIZE))
        assertEquals(listOf(12L, 8L, 7L, 0L), ParamsRules.options(s, ParamKey.COMPRESSION))
        assertEquals(listOf(4L, 3L, 0L), ParamsRules.options(s, ParamKey.RAW_COMPRESSION))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.NOISE_REDUCTION))
        assertEquals(listOf(4L, 3L, 2L, 0L), ParamsRules.options(s, ParamKey.NOISE_REDUCTION_HI_ISO))
        assertEquals(listOf(4L, 3L, 2L, 0L), ParamsRules.options(s, ParamKey.VIGNETTE_CONTROL))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.AUTO_DISTORTION))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.DIFFRACTION_COMPENSATION))
        assertEquals(listOf(2L, 1L, 0L), ParamsRules.options(s, ParamKey.VIBRATION_REDUCTION))
        assertEquals(listOf(6L, 4L, 0L), ParamsRules.options(s, ParamKey.AF_SUBJECT_DETECTION))
        assertEquals(listOf(2L, 3L, 0L), ParamsRules.options(s, ParamKey.AF_C_PRIORITY))
        assertEquals(listOf(3L, 0L), ParamsRules.options(s, ParamKey.AF_S_PRIORITY))
        assertEquals(listOf(5L, 3L, 1L), ParamsRules.options(s, ParamKey.AF_LOCK_ON))
        assertEquals(listOf(3843L, 775L, 257L), ParamsRules.options(s, ParamKey.WIDE_AREA_AF_C1))
        assertEquals(listOf(775L, 3843L), ParamsRules.options(s, ParamKey.WIDE_AREA_AF_C2))
        assertEquals(listOf(1L, 0L), ParamsRules.options(s, ParamKey.INTERNAL_FLASH_MODE))
        assertEquals(listOf(-6L, 0L, 6L), ParamsRules.options(s, ParamKey.FLASH_COMPENSATION))
        assertEquals(listOf(0x800100FAL, 0x000100C8L), ParamsRules.options(s, ParamKey.FLASH_SYNC_SPEED))
        assertEquals(listOf(0x0001003CL, 0x001E0001L), ParamsRules.options(s, ParamKey.FLASH_SLOW_SPEED_LIMIT))

        val fallback = state(ShootMode.M)
        assertEquals(
            listOf(170L, 200L, 220L, 280L, 320L, 350L, 400L, 450L, 500L, 560L, 630L, 710L, 800L, 900L, 1000L, 1100L, 1300L, 1400L, 1600L),
            ParamsRules.options(fallback, ParamKey.APERTURE),
        )
        assertEquals(
            listOf(100L, 200L, 400L, 800L, 1600L, 3200L, 6400L, 12800L, 25600L, 51200L),
            ParamsRules.options(fallback, ParamKey.ISO),
        )
        assertEquals((-15..15).map { it * 333L }, ParamsRules.options(fallback, ParamKey.EV))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.ISO_AUTO))
        assertEquals(
            listOf(
                200L, 250L, 320L, 400L, 500L, 640L, 800L, 1000L, 1250L, 1600L, 2000L, 2500L,
                3200L, 4000L, 5000L, 6400L, 8000L, 10000L, 12800L, 16000L, 20000L, 25600L,
                32000L, 40000L, 51200L, 64000L, 80000L, 102400L, 204800L,
            ),
            ParamsRules.options(fallback, ParamKey.ISO_AUTO_HIGH_LIMIT),
        )
        assertEquals(
            listOf(
                0x000107D0L, 0x00010640L, 0x000104E2L, 0x000103E8L, 0x00010320L, 0x00010280L,
                0x000101F4L, 0x00010190L, 0x00010140L, 0x000100FAL, 0x000100C8L, 0x000100A0L,
                0x0001007DL, 0x00010064L, 0x00010050L, 0x0001003CL, 0x00010032L, 0x00010028L,
                0x0001001EL, 0x00010019L, 0x00010014L, 0x0001000FL, 0x0001000DL, 0x0001000AL,
                0x00010008L, 0x00010006L, 0x00010005L, 0x00010004L, 0x00010003L, 0x000A0019L,
                0x00010002L, 0x000A0010L, 0x000A000DL, 0x00010001L, 0x00020001L, 0x00040001L,
                0x00080001L, 0x000F0001L, 0x001E0001L, 0xFFFFFFFFL,
            ),
            ParamsRules.options(fallback, ParamKey.ISO_AUTO_MIN_SHUTTER),
        )
        val minShutter = ParamsRules.options(fallback, ParamKey.ISO_AUTO_MIN_SHUTTER)
        assertEquals(0x000107D0L, minShutter.first())
        assertEquals(0xFFFFFFFFL, minShutter.last())
        assertTrue(minShutter.contains(0x0001003CL))
        assertEquals(listOf(0L, 1L, 2L), ParamsRules.options(fallback, ParamKey.SHUTTER_TYPE))
        assertEquals(
            listOf(0x0002L, 0x0004L, 0x0005L, 0x0006L, 0x0007L, 0x8010L, 0x8011L, 0x8012L, 0x8013L, 0x8016L),
            ParamsRules.options(fallback, ParamKey.WB),
        )
        assertEquals(
            listOf(0x0002L, 0x0003L, 0x0004L, 0x8010L),
            ParamsRules.options(fallback, ParamKey.METERING),
        )
        assertEquals(listOf(0L, 2L, 3L, 4L, 5L, 0xFFFFL), ParamsRules.options(fallback, ParamKey.ACTIVE_D_LIGHTING))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.COLOR_SPACE))
        assertEquals(listOf(0L, 2L), ParamsRules.options(fallback, ParamKey.TONE_MODE))
        assertEquals(listOf(0L, 1L, 0x101L), ParamsRules.options(fallback, ParamKey.HDR_MODE))
        assertEquals(listOf(2L, 3L, 4L, 5L, 0xFFFFL), ParamsRules.options(fallback, ParamKey.HDR_STRENGTH))
        val shutter = ParamsRules.options(fallback, ParamKey.SHUTTER)
        assertEquals(2L, shutter.first())
        assertEquals(300000L, shutter.last())
        assertTrue(shutter.isNotEmpty())

        // 新参数 fallback 选项
        assertEquals(listOf(2L, 3L, 6L), ParamsRules.options(fallback, ParamKey.EXPOSURE_EV_STEP))
        assertEquals(listOf(2L, 6L), ParamsRules.options(fallback, ParamKey.ISO_STEP))
        assertEquals(listOf(0L, 2L, 5L, 10L, 20L, 30L), ParamsRules.options(fallback, ParamKey.EXPOSURE_DELAY))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.FLICKER_REDUCTION))
        assertEquals(listOf(0L, 1L, 0xFFL), ParamsRules.options(fallback, ParamKey.FLICKER_FREQUENCY))
        assertEquals(listOf(0L, 1L, 2L), ParamsRules.options(fallback, ParamKey.IMAGE_SIZE))
        assertEquals(listOf(0L, 2L, 4L, 7L, 8L, 10L, 12L), ParamsRules.options(fallback, ParamKey.COMPRESSION))
        assertEquals(listOf(0L, 3L, 4L), ParamsRules.options(fallback, ParamKey.RAW_COMPRESSION))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.NOISE_REDUCTION))
        assertEquals(listOf(0L, 2L, 3L, 4L), ParamsRules.options(fallback, ParamKey.NOISE_REDUCTION_HI_ISO))
        assertEquals(listOf(0L, 2L, 3L, 4L), ParamsRules.options(fallback, ParamKey.VIGNETTE_CONTROL))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.AUTO_DISTORTION))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.DIFFRACTION_COMPENSATION))
        assertEquals(listOf(0L, 1L, 2L), ParamsRules.options(fallback, ParamKey.VIBRATION_REDUCTION))
        assertEquals((0L..6L).toList(), ParamsRules.options(fallback, ParamKey.AF_SUBJECT_DETECTION))
        assertEquals(listOf(0L, 2L, 3L), ParamsRules.options(fallback, ParamKey.AF_C_PRIORITY))
        assertEquals(listOf(0L, 3L), ParamsRules.options(fallback, ParamKey.AF_S_PRIORITY))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ParamsRules.options(fallback, ParamKey.AF_LOCK_ON))
        val wideArea = (1..19 step 2).flatMap { w ->
            (1..11 step 2).map { h -> ((w shl 8) or h).toLong() }
        }
        assertEquals(60, wideArea.size)
        assertEquals(wideArea, ParamsRules.options(fallback, ParamKey.WIDE_AREA_AF_C1))
        assertEquals(wideArea, ParamsRules.options(fallback, ParamKey.WIDE_AREA_AF_C2))
        assertEquals(listOf(0L, 1L), ParamsRules.options(fallback, ParamKey.INTERNAL_FLASH_MODE))
        assertEquals((-18..18).map { it.toLong() }, ParamsRules.options(fallback, ParamKey.FLASH_COMPENSATION))
        assertEquals(
            listOf(
                0x800100FAL, 0x800100C8L, 0x000100C8L, 0x000100A0L,
                0x0001007DL, 0x00010064L, 0x00010050L, 0x0001003CL,
            ),
            ParamsRules.options(fallback, ParamKey.FLASH_SYNC_SPEED),
        )
        assertEquals(
            listOf(
                0x0001003CL, 0x0001001EL, 0x0001000FL, 0x00010008L, 0x00010004L, 0x00010002L,
                0x00010001L, 0x00020001L, 0x00040001L, 0x00080001L, 0x000F0001L, 0x001E0001L,
            ),
            ParamsRules.options(fallback, ParamKey.FLASH_SLOW_SPEED_LIMIT),
        )
    }

    @Test
    fun imageSizeLockedWhenCompressionIsRaw() {
        val raw = state(
            ShootMode.M,
            items = mapOf(ParamKey.COMPRESSION to ParamItemState(7L)),
        )
        assertEquals(ParamLock.RAW_FORMAT, ParamsRules.lockReason(raw, ParamKey.IMAGE_SIZE))
        assertNull(ParamsRules.lockReason(raw, ParamKey.COMPRESSION))

        val rawJpeg = state(
            ShootMode.M,
            items = mapOf(ParamKey.COMPRESSION to ParamItemState(8L)),
        )
        assertNull(ParamsRules.lockReason(rawJpeg, ParamKey.IMAGE_SIZE))

        val jpegFine = state(
            ShootMode.M,
            items = mapOf(ParamKey.COMPRESSION to ParamItemState(12L)),
        )
        assertNull(ParamsRules.lockReason(jpegFine, ParamKey.IMAGE_SIZE))

        val missing = state(ShootMode.M, items = emptyMap())
        assertNull(ParamsRules.lockReason(missing, ParamKey.IMAGE_SIZE))
    }

    @Test
    fun noiseReductionAndFlickerReductionLockedBySilentModeAndHdr() {
        fun hdrState(hdrRaw: Long?, electronicShutter: Boolean? = false): ParamsUiState = state(
            ShootMode.M,
            electronicShutter = electronicShutter,
            items = mapOf(
                ParamKey.ISO_AUTO to ParamItemState(1L),
                ParamKey.HDR_MODE to ParamItemState(hdrRaw),
            ),
        )

        val silent = state(ShootMode.M, electronicShutter = true)
        assertEquals(ParamLock.SILENT_MODE_ON, ParamsRules.lockReason(silent, ParamKey.NOISE_REDUCTION))
        assertEquals(ParamLock.SILENT_MODE_ON, ParamsRules.lockReason(silent, ParamKey.FLICKER_REDUCTION))
        assertNull(ParamsRules.lockReason(silent, ParamKey.NOISE_REDUCTION_HI_ISO))

        assertNull(ParamsRules.lockReason(hdrState(0L, electronicShutter = false), ParamKey.NOISE_REDUCTION))
        assertNull(ParamsRules.lockReason(hdrState(1L, electronicShutter = false), ParamKey.NOISE_REDUCTION))
        assertNull(ParamsRules.lockReason(hdrState(1L, electronicShutter = null), ParamKey.NOISE_REDUCTION))

        assertNull(ParamsRules.lockReason(hdrState(0L, electronicShutter = false), ParamKey.FLICKER_REDUCTION))
        assertNull(ParamsRules.lockReason(hdrState(null, electronicShutter = null), ParamKey.FLICKER_REDUCTION))
        assertEquals(ParamLock.HDR_ON, ParamsRules.lockReason(hdrState(1L, electronicShutter = false), ParamKey.FLICKER_REDUCTION))
        assertEquals(ParamLock.HDR_ON, ParamsRules.lockReason(hdrState(0x101L, electronicShutter = null), ParamKey.FLICKER_REDUCTION))

        // 静音模式优先于 HDR_ON
        assertEquals(ParamLock.SILENT_MODE_ON, ParamsRules.lockReason(hdrState(1L, electronicShutter = true), ParamKey.FLICKER_REDUCTION))
        assertEquals(ParamLock.SILENT_MODE_ON, ParamsRules.lockReason(hdrState(0x101L, electronicShutter = true), ParamKey.FLICKER_REDUCTION))
        assertEquals(ParamLock.SILENT_MODE_ON, ParamsRules.lockReason(hdrState(0L, electronicShutter = true), ParamKey.FLICKER_REDUCTION))
    }

    @Test
    fun afSubjectDetectionLockedInScene() {
        val scene = state(ShootMode.SCENE)
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(scene, ParamKey.AF_SUBJECT_DETECTION))
        for (key in listOf(ParamKey.AF_C_PRIORITY, ParamKey.AF_S_PRIORITY, ParamKey.AF_LOCK_ON)) {
            assertNull("SCENE $key", ParamsRules.lockReason(scene, key))
        }
        for (mode in listOf(ShootMode.M, ShootMode.P, ShootMode.A, ShootMode.S, ShootMode.AUTO, null)) {
            assertNull("$mode", ParamsRules.lockReason(state(mode), ParamKey.AF_SUBJECT_DETECTION))
        }
    }

    @Test
    fun wideAreaAFC1C2LockedInMf() {
        val mf = state(ShootMode.M, focusModeRaw = 4L)
        assertEquals(ParamLock.MF_LOCKED, ParamsRules.lockReason(mf, ParamKey.WIDE_AREA_AF_C1))
        assertEquals(ParamLock.MF_LOCKED, ParamsRules.lockReason(mf, ParamKey.WIDE_AREA_AF_C2))
        for (focusRaw in listOf(0L, 1L, 5L, null)) {
            val s = state(ShootMode.M, focusModeRaw = focusRaw)
            assertNull("focus=$focusRaw C1", ParamsRules.lockReason(s, ParamKey.WIDE_AREA_AF_C1))
            assertNull("focus=$focusRaw C2", ParamsRules.lockReason(s, ParamKey.WIDE_AREA_AF_C2))
        }
    }

    @Test
    fun flashSettingsLockedOutsidePsam() {
        val flashModeKeys = listOf(
            ParamKey.INTERNAL_FLASH_MODE,
            ParamKey.FLASH_SYNC_SPEED,
            ParamKey.FLASH_SLOW_SPEED_LIMIT,
        )
        for (mode in listOf(ShootMode.M, ShootMode.P, ShootMode.A, ShootMode.S)) {
            val s = state(mode)
            for (key in flashModeKeys) {
                assertNull("$mode $key", ParamsRules.lockReason(s, key))
            }
            assertNull("$mode FLASH_COMPENSATION", ParamsRules.lockReason(s, ParamKey.FLASH_COMPENSATION))
        }
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            val s = state(mode)
            for (key in flashModeKeys) {
                assertEquals("$mode $key", ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, key))
            }
            assertNull("$mode FLASH_COMPENSATION", ParamsRules.lockReason(s, ParamKey.FLASH_COMPENSATION))
        }
    }

    @Test
    fun groupKeysMatchModel() {
        assertEquals(
            listOf(
                ParamGroup.EXPOSURE,
                ParamGroup.EXPOSURE_AID,
                ParamGroup.COLOR,
                ParamGroup.QUALITY,
                ParamGroup.LENS,
                ParamGroup.HDR,
                ParamGroup.FOCUS,
                ParamGroup.FLASH,
            ),
            ParamGroup.entries.toList(),
        )
        assertEquals(
            listOf(
                ParamKey.APERTURE,
                ParamKey.SHUTTER,
                ParamKey.ISO,
                ParamKey.EV,
                ParamKey.ISO_AUTO,
                ParamKey.ISO_AUTO_HIGH_LIMIT,
                ParamKey.ISO_AUTO_MIN_SHUTTER,
                ParamKey.SHUTTER_TYPE,
            ),
            ParamsRules.groupKeys(ParamGroup.EXPOSURE),
        )
        assertEquals(
            listOf(
                ParamKey.EXPOSURE_EV_STEP,
                ParamKey.ISO_STEP,
                ParamKey.EXPOSURE_DELAY,
                ParamKey.FLICKER_REDUCTION,
                ParamKey.FLICKER_FREQUENCY,
            ),
            ParamsRules.groupKeys(ParamGroup.EXPOSURE_AID),
        )
        assertEquals(
            listOf(
                ParamKey.WB,
                ParamKey.METERING,
                ParamKey.ACTIVE_D_LIGHTING,
                ParamKey.COLOR_SPACE,
                ParamKey.TONE_MODE,
            ),
            ParamsRules.groupKeys(ParamGroup.COLOR),
        )
        assertEquals(
            listOf(
                ParamKey.IMAGE_SIZE,
                ParamKey.COMPRESSION,
                ParamKey.RAW_COMPRESSION,
                ParamKey.NOISE_REDUCTION,
                ParamKey.NOISE_REDUCTION_HI_ISO,
            ),
            ParamsRules.groupKeys(ParamGroup.QUALITY),
        )
        assertEquals(
            listOf(
                ParamKey.VIGNETTE_CONTROL,
                ParamKey.AUTO_DISTORTION,
                ParamKey.DIFFRACTION_COMPENSATION,
                ParamKey.VIBRATION_REDUCTION,
            ),
            ParamsRules.groupKeys(ParamGroup.LENS),
        )
        assertEquals(
            listOf(ParamKey.HDR_MODE, ParamKey.HDR_STRENGTH),
            ParamsRules.groupKeys(ParamGroup.HDR),
        )
        assertEquals(
            listOf(
                ParamKey.FOCUS_MODE,
                ParamKey.FOCUS_AREA,
                ParamKey.AF_SUBJECT_DETECTION,
                ParamKey.AF_C_PRIORITY,
                ParamKey.AF_S_PRIORITY,
                ParamKey.AF_LOCK_ON,
                ParamKey.WIDE_AREA_AF_C1,
                ParamKey.WIDE_AREA_AF_C2,
            ),
            ParamsRules.groupKeys(ParamGroup.FOCUS),
        )
        assertEquals(
            listOf(
                ParamKey.INTERNAL_FLASH_MODE,
                ParamKey.FLASH_COMPENSATION,
                ParamKey.FLASH_SYNC_SPEED,
                ParamKey.FLASH_SLOW_SPEED_LIMIT,
            ),
            ParamsRules.groupKeys(ParamGroup.FLASH),
        )
    }
}
