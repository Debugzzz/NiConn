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
        ),
    )

    @Test
    fun lockMatrixForSixShootModes() {
        // M
        state(ShootMode.M).let { s ->
            for (key in ParamKey.entries) assertNull("M $key", ParamsRules.lockReason(s, key))
        }
        // P：光圈/快门自动匹配
        state(ShootMode.P).let { s ->
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.APERTURE))
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.SHUTTER))
            assertNull(ParamsRules.lockReason(s, ParamKey.ISO))
            assertNull(ParamsRules.lockReason(s, ParamKey.WB))
            assertNull(ParamsRules.lockReason(s, ParamKey.METERING))
            assertNull(ParamsRules.lockReason(s, ParamKey.EV))
            assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_MODE))
            assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_AREA))
        }
        // A：快门自动匹配，光圈可调
        state(ShootMode.A).let { s ->
            assertNull(ParamsRules.lockReason(s, ParamKey.APERTURE))
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.SHUTTER))
            assertNull(ParamsRules.lockReason(s, ParamKey.ISO))
            assertNull(ParamsRules.lockReason(s, ParamKey.WB))
            assertNull(ParamsRules.lockReason(s, ParamKey.METERING))
            assertNull(ParamsRules.lockReason(s, ParamKey.EV))
        }
        // S：光圈自动匹配，快门可调
        state(ShootMode.S).let { s ->
            assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.APERTURE))
            assertNull(ParamsRules.lockReason(s, ParamKey.SHUTTER))
            assertNull(ParamsRules.lockReason(s, ParamKey.ISO))
            assertNull(ParamsRules.lockReason(s, ParamKey.WB))
            assertNull(ParamsRules.lockReason(s, ParamKey.METERING))
        }
        // AUTO / SCENE：除 EV/FOCUS_MODE 外锁定
        for (mode in listOf(ShootMode.AUTO, ShootMode.SCENE)) {
            state(mode).let { s ->
                assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.APERTURE))
                assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.SHUTTER))
                assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.ISO))
                assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.WB))
                assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.METERING))
                assertNull(ParamsRules.lockReason(s, ParamKey.EV))
                assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_MODE))
                assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_AREA))
            }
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
            ),
        ).copy(effectiveMode = ShootMode.P)
        assertEquals("U1", u1Locked.modeCode)
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(u1Locked, ParamKey.APERTURE))
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(u1Locked, ParamKey.SHUTTER))

        val u2Manual = u1Locked.copy(modeCode = "U2", effectiveMode = ShootMode.M)
        assertNull(ParamsRules.lockReason(u2Manual, ParamKey.APERTURE))
        assertNull(ParamsRules.lockReason(u2Manual, ParamKey.SHUTTER))

        val u3Unresolved = u1Locked.copy(modeCode = "U3", effectiveMode = null)
        for (key in ParamKey.entries) {
            assertNull("effective null $key", ParamsRules.lockReason(u3Unresolved, key))
        }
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
            ParamKey.WB to ParamItemState(0x0005L, options = listOf(0x0005L, 0x8016L)),
            ParamKey.METERING to ParamItemState(0x0002L, options = listOf(0x0002L, 0x8010L)),
            ParamKey.FOCUS_MODE to ParamItemState(0L, options = listOf(99L)),
        )
        val s = state(ShootMode.M, items = custom)
        assertEquals(listOf(200L, 280L, 400L), ParamsRules.options(s, ParamKey.APERTURE))
        assertEquals(listOf(1L, 40L, 100L), ParamsRules.options(s, ParamKey.SHUTTER))
        assertEquals(listOf(100L, 400L, 3200L), ParamsRules.options(s, ParamKey.ISO))
        assertEquals(listOf(-333L, 0L, 333L), ParamsRules.options(s, ParamKey.EV))
        assertEquals(listOf(0x0005L, 0x8016L), ParamsRules.options(s, ParamKey.WB))
        assertEquals(listOf(0x0002L, 0x8010L), ParamsRules.options(s, ParamKey.METERING))
        assertEquals(listOf(0L, 1L, 5L, 4L), ParamsRules.options(s, ParamKey.FOCUS_MODE))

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
        assertEquals(
            listOf(0x0002L, 0x0004L, 0x0005L, 0x0006L, 0x0007L, 0x8010L, 0x8011L, 0x8012L, 0x8013L, 0x8016L),
            ParamsRules.options(fallback, ParamKey.WB),
        )
        assertEquals(
            listOf(0x0002L, 0x0003L, 0x0004L, 0x8010L),
            ParamsRules.options(fallback, ParamKey.METERING),
        )
        val shutter = ParamsRules.options(fallback, ParamKey.SHUTTER)
        assertEquals(2L, shutter.first())
        assertEquals(300000L, shutter.last())
        assertTrue(shutter.isNotEmpty())
    }

    @Test
    fun groupKeysMatchModel() {
        assertEquals(listOf(ParamKey.APERTURE, ParamKey.SHUTTER, ParamKey.ISO, ParamKey.EV), ParamsRules.groupKeys(ParamGroup.EXPOSURE))
        assertEquals(listOf(ParamKey.WB, ParamKey.METERING), ParamsRules.groupKeys(ParamGroup.COLOR))
        assertEquals(listOf(ParamKey.FOCUS_MODE, ParamKey.FOCUS_AREA), ParamsRules.groupKeys(ParamGroup.FOCUS))
    }
}
