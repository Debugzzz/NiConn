package com.niconn.tools.bracket

import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropSpecs
import com.niconn.service.PropType
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BracketViewModelTest {

    private class FailingSession : PtpIpSession() {
        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse =
            CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse = CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
    }

    private class FakeBracketCameraSession : PtpIpSession() {
        data class Recorded(
            val opcode: Int,
            val params: List<Int>,
            val data: ByteArray = ByteArray(0),
        )

        private val specs = listOf(
            PropSpecs.EXPOSURE_MODE,
            PropSpecs.HDR_MODE,
            PropSpecs.EXPOSURE_EV_STEP,
            PropSpecs.USER_MODE,
            PropSpecs.ENABLE_BRACKETING,
            PropSpecs.BRACKETING_TYPE,
            PropSpecs.AE_BRACKETING_STEP,
            PropSpecs.AE_BRACKETING_PATTERN,
            PropSpecs.AE_BRACKETING_COUNT,
            PropSpecs.WB_BRACKETING_STEP,
            PropSpecs.WB_BRACKETING_PATTERN,
            PropSpecs.ADL_BRACKETING_STEP,
            PropSpecs.ADL_BRACKETING_PATTERN,
            PropSpecs.SELECT_BRACKET_CHANGE_FACTOR,
            PropSpecs.BRACKETING_ORDER,
        ).associateBy { it.code }

        val commands = CopyOnWriteArrayList<Recorded>()
        private val lock = Any()
        private val values = LinkedHashMap<Int, Long>()
        private var silentModeWriteCount = 0

        @Volatile var silentMode: Int = 0
        @Volatile var silentModeReadCode: Int = NkOps.OK
        @Volatile var silentModeWriteCode: Int = NkOps.OK
        @Volatile var silentModeReadThrow: Exception? = null
        @Volatile var silentModeWriteThrow: Exception? = null
        @Volatile var failSecondSilentModeWrite: Boolean = false

        init {
            set(PropSpecs.EXPOSURE_MODE, 1L) // M
            set(PropSpecs.HDR_MODE, 0L)
            set(PropSpecs.EXPOSURE_EV_STEP, 2L)
            set(PropSpecs.ENABLE_BRACKETING, 0L)
            set(PropSpecs.BRACKETING_TYPE, 1L)
            set(PropSpecs.AE_BRACKETING_PATTERN, 0x0405L)
            set(PropSpecs.AE_BRACKETING_STEP, 6L)
            set(PropSpecs.BRACKETING_ORDER, 1L)
            set(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR, 0L)
            set(PropSpecs.AE_BRACKETING_COUNT, 1L)
            set(PropSpecs.WB_BRACKETING_PATTERN, 0x0403L)
            set(PropSpecs.WB_BRACKETING_STEP, 1L)
            set(PropSpecs.ADL_BRACKETING_PATTERN, 3L)
            set(PropSpecs.ADL_BRACKETING_STEP, 0xFFFFL)
        }

        fun set(spec: PropSpecs.PropSpec, value: Long) {
            synchronized(lock) { values[spec.code] = value }
        }

        fun count(opcode: Int): Int = commands.count { it.opcode == opcode }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += Recorded(opcode, params)
            return when (opcode) {
                NkOps.GetDevicePropValue -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val spec = specs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val value = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(
                        NkOps.OK,
                        0,
                        0,
                        DevicePropValueCodec.encode(spec.type.mtoCode, value),
                    )
                }
                NkOps.GetDevicePropValueEx -> {
                    silentModeReadThrow?.let { throw it }
                    if (silentModeReadCode != NkOps.OK) {
                        CommandResponse(silentModeReadCode, 0, 0)
                    } else {
                        CommandResponse(NkOps.OK, 0, 0, byteArrayOf(silentMode.toByte()))
                    }
                }
                NkOps.InitiateCaptureRecInMedia,
                NkOps.DeviceReady -> CommandResponse(NkOps.OK, 0, 0)
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            commands += Recorded(opcode, params, data.copyOf())
            return when (opcode) {
                NkOps.SetDevicePropValueEx -> {
                    silentModeWriteThrow?.let { throw it }
                    val fail = synchronized(lock) {
                        silentModeWriteCount += 1
                        failSecondSilentModeWrite && silentModeWriteCount == 2
                    }
                    if (fail || silentModeWriteCode != NkOps.OK) {
                        CommandResponse(
                            if (fail) NkOps.ACCESS_DENIED else silentModeWriteCode,
                            0,
                            0,
                        )
                    } else {
                        if (data.isNotEmpty()) silentMode = data[0].toInt() and 0xFF
                        CommandResponse(NkOps.OK, 0, 0)
                    }
                }
                NkOps.SetDevicePropValue -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val spec = specs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val value = when (spec.type) {
                        PropType.INT8 -> DevicePropValueCodec.decodeInt8(data)
                        PropType.UINT8 -> DevicePropValueCodec.decodeUInt8(data).toLong()
                        PropType.UINT16 -> DevicePropValueCodec.decodeUInt16(data).toLong()
                        PropType.INT16 -> DevicePropValueCodec.decodeInt16(data).toLong()
                        PropType.INT32 -> DevicePropValueCodec.decodeInt32(data).toLong()
                        PropType.UINT32 -> DevicePropValueCodec.decodeUInt32(data)
                        PropType.STR -> return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    synchronized(lock) { values[code] = value }
                    CommandResponse(NkOps.OK, 0, 0)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }
    }

    private fun readyViewModel(session: FakeBracketCameraSession): BracketViewModel {
        val vm = BracketViewModel { session }
        vm.refresh()
        assertNull(vm.state.value.blockReason)
        return vm
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateIsDisconnectedAndBlocked() {
        val vm = BracketViewModel { null }
        val state = vm.state.value
        assertFalse(state.connected)
        assertFalse(state.cameraLoaded)
        assertEquals(BracketPhase.IDLE, state.phase)
        assertEquals(BracketBlockReason.DISCONNECTED, state.blockReason)
        assertFalse(state.canStart)
        assertFalse(state.isActive)
        assertEquals(0, state.currentShot)
        assertEquals(BracketDraft(), state.draft)
        assertFalse(vm.startBracket())
        assertEquals(BracketPhase.IDLE, vm.state.value.phase)
    }

    @Test
    fun blockReasonFollowsPriority() {
        val base = BracketUiState()
        assertEquals(BracketBlockReason.DISCONNECTED, base.blockReason)

        val reading = base.copy(connected = true)
        assertEquals(BracketBlockReason.READING, reading.blockReason)

        val modeUnsupported = base.copy(
            connected = true,
            cameraLoaded = true,
            exposureModeRaw = 0x8010L, // AUTO
        )
        assertEquals(BracketBlockReason.MODE, modeUnsupported.blockReason)

        val hdr = base.copy(
            connected = true,
            cameraLoaded = true,
            exposureModeRaw = 3L, // A
            hdrOn = true,
        )
        assertEquals(BracketBlockReason.HDR, hdr.blockReason)
        assertFalse(hdr.canStart)

        val ready = hdr.copy(hdrOn = false)
        assertNull(ready.blockReason)
        assertTrue(ready.canStart)
        assertFalse(ready.isActive)

        val running = ready.copy(phase = BracketPhase.RUNNING)
        assertFalse(running.canStart)
        assertTrue(running.isActive)
    }

    @Test
    fun userModeBlockReasonResolvesThroughUserMode() {
        // U1 对应用户模式 M（UserMode=22）→ 允许
        val u1M = BracketUiState(
            connected = true,
            cameraLoaded = true,
            exposureModeRaw = 0x8050L, // U1
            userModeRaw = 22L, // M
            hdrOn = false,
        )
        assertNull(u1M.blockReason)
        assertTrue(u1M.canStart)

        // U2 对应用户模式 A（21）→ 允许
        val u2A = u1M.copy(exposureModeRaw = 0x8051L, userModeRaw = 21L)
        assertNull(u2A.blockReason)
        assertTrue(u2A.canStart)

        // U2 对应用户模式 AUTO（23）→ MODE
        val u2Auto = u1M.copy(exposureModeRaw = 0x8051L, userModeRaw = 23L)
        assertEquals(BracketBlockReason.MODE, u2Auto.blockReason)
        assertFalse(u2Auto.canStart)

        // U3 对应用户模式 Scene（0）→ MODE
        val u3Scene = u1M.copy(exposureModeRaw = 0x8052L, userModeRaw = 0L)
        assertEquals(BracketBlockReason.MODE, u3Scene.blockReason)

        // UserMode 缺失 → MODE
        val u3Missing = u1M.copy(exposureModeRaw = 0x8052L, userModeRaw = null)
        assertEquals(BracketBlockReason.MODE, u3Missing.blockReason)
        assertFalse(u3Missing.canStart)
    }

    @Test
    fun currentShotTracksProgress() {
        val running = BracketUiState(phase = BracketPhase.RUNNING, totalShots = 5, shotsDone = 1)
        assertEquals(2, running.currentShot)
        assertEquals(5, running.copy(shotsDone = 5).currentShot)
        assertEquals(5, running.copy(phase = BracketPhase.COMPLETED, shotsDone = 5).currentShot)
        assertEquals(3, running.copy(phase = BracketPhase.STOPPED, shotsDone = 3).currentShot)
        assertEquals(0, BracketUiState().currentShot)
    }

    @Test
    fun draftEditsUpdateStateAndValidateAeStep() {
        val vm = BracketViewModel { null }
        val initial = vm.state.value.draft
        val steps = BracketPlan.aeSteps(vm.state.value.exposureEvStepRaw)
        assertTrue(steps.isNotEmpty())

        // 不在允许集合内的步长被忽略
        vm.selectAeStep(999.0)
        assertEquals(initial.aeStepEv, vm.state.value.draft.aeStepEv, 1e-9)

        // 允许的步长生效并规范化张数
        val alt = steps.firstOrNull { kotlin.math.abs(it.ev - initial.aeStepEv) > 1e-6 } ?: steps.first()
        vm.selectAeStep(alt.ev)
        assertEquals(alt.ev, vm.state.value.draft.aeStepEv, 1e-9)
        assertEquals(
            BracketPlan.normalizeAeCount(initial.aeCount, alt.ev),
            vm.state.value.draft.aeCount,
        )

        vm.selectAeCount(9)
        assertEquals(
            BracketPlan.normalizeAeCount(9, alt.ev),
            vm.state.value.draft.aeCount,
        )

        vm.selectType(BracketType.WB)
        vm.selectAeOrder(1)
        vm.selectAeFactor(2)
        vm.selectWbCount(7)
        vm.selectWbStep(2)
        vm.selectAdlShots(4)
        vm.selectAdlStep(2)
        with(vm.state.value.draft) {
            assertEquals(BracketType.WB, type)
            assertEquals(1, aeOrder)
            assertEquals(2, aeFactor)
            assertEquals(7, wbCount)
            assertEquals(2, wbStep)
            assertEquals(4, adlShots)
            assertEquals(2, adlStep)
        }
    }

    @Test
    fun selectAdlShotsKeepsAdlStep() {
        val vm = BracketViewModel { null }
        val originalStep = vm.state.value.draft.adlStep
        vm.selectAdlShots(5)
        assertEquals(5, vm.state.value.draft.adlShots)
        assertEquals(originalStep, vm.state.value.draft.adlStep)
    }

    @Test
    fun setElectronicShutterUpdatesDraftAndSurvivesOtherEdits() {
        val vm = BracketViewModel { null }
        assertFalse(vm.state.value.draft.electronicShutter)

        vm.setElectronicShutter(true)
        assertTrue(vm.state.value.draft.electronicShutter)

        vm.selectType(BracketType.ADL)
        vm.selectAdlShots(5)
        vm.selectAdlStep(3)
        vm.selectAeCount(3)
        assertTrue(vm.state.value.draft.electronicShutter)

        vm.setElectronicShutter(false)
        assertFalse(vm.state.value.draft.electronicShutter)
    }

    @Test
    fun draftCopyPreservesElectronicShutter() {
        val base = BracketDraft()
        assertFalse(base.electronicShutter)
        val enabled = base.copy(electronicShutter = true)
        assertTrue(enabled.electronicShutter)
        assertTrue(enabled.copy(aeCount = 3, type = BracketType.WB).electronicShutter)
    }

    @Test
    fun electronicShutterAppliesBeforeCaptureAndRestoresOnCompletion() {
        val session = FakeBracketCameraSession().apply { silentMode = 0 }
        val vm = readyViewModel(session)
        vm.setElectronicShutter(true)

        assertTrue(vm.startBracket())
        val state = vm.state.value
        assertEquals(BracketPhase.COMPLETED, state.phase)
        assertTrue(state.restored)
        assertFalse(state.restoreFailed)
        assertNull(state.restoreError)
        assertEquals(0, session.silentMode)
        assertEquals(1, session.count(NkOps.GetDevicePropValueEx))

        val sets = session.commands.filter { it.opcode == NkOps.SetDevicePropValueEx }
        assertEquals(2, sets.size)
        assertTrue(sets.all { it.params == listOf(SILENT_MODE_PROPERTY) })
        assertEquals(1, sets[0].data[0].toInt())
        assertEquals(0, sets[1].data[0].toInt())

        val firstCaptureIndex = session.commands.indexOfFirst {
            it.opcode == NkOps.InitiateCaptureRecInMedia
        }
        val lastCaptureIndex = session.commands.indexOfLast {
            it.opcode == NkOps.InitiateCaptureRecInMedia
        }
        val firstSetIndex = session.commands.indexOfFirst {
            it.opcode == NkOps.SetDevicePropValueEx
        }
        val lastSetIndex = session.commands.indexOfLast {
            it.opcode == NkOps.SetDevicePropValueEx
        }
        val enableBracketingIndex = session.commands.indexOfFirst {
            it.opcode == NkOps.SetDevicePropValue &&
                it.params == listOf(PropSpecs.ENABLE_BRACKETING.code) &&
                DevicePropValueCodec.decodeUInt8(it.data).toLong() == 1L
        }
        assertTrue(enableBracketingIndex in 0 until firstSetIndex)
        assertTrue(firstSetIndex in 0 until firstCaptureIndex)
        assertTrue(lastSetIndex > lastCaptureIndex)
    }

    @Test
    fun electronicShutterAlreadyOnNeedsNoWrite() {
        val session = FakeBracketCameraSession().apply { silentMode = 1 }
        val vm = readyViewModel(session)
        vm.setElectronicShutter(true)

        assertTrue(vm.startBracket())
        assertEquals(BracketPhase.COMPLETED, vm.state.value.phase)
        assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
        assertEquals(1, session.silentMode)
    }

    @Test
    fun electronicShutterDisabledSendsNoSilentModeCommands() {
        val session = FakeBracketCameraSession().apply { silentMode = 0 }
        val vm = readyViewModel(session)

        assertFalse(vm.state.value.draft.electronicShutter)
        assertTrue(vm.startBracket())
        assertEquals(BracketPhase.COMPLETED, vm.state.value.phase)
        assertEquals(0, session.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
        assertEquals(0, session.silentMode)
    }

    @Test
    fun electronicShutterReadFailureSkipsApplyAndRestore() {
        val session = FakeBracketCameraSession().apply {
            silentMode = 0
            silentModeReadCode = NkOps.GENERAL_ERROR
        }
        val vm = readyViewModel(session)
        vm.setElectronicShutter(true)

        assertTrue(vm.startBracket())
        assertEquals(BracketPhase.COMPLETED, vm.state.value.phase)
        assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
    }

    @Test
    fun electronicShutterRestoreFailureDoesNotAffectBracketTerminalState() {
        val session = FakeBracketCameraSession().apply {
            silentMode = 0
            failSecondSilentModeWrite = true
        }
        val vm = readyViewModel(session)
        vm.setElectronicShutter(true)

        assertTrue(vm.startBracket())
        val state = vm.state.value
        assertEquals(BracketPhase.COMPLETED, state.phase)
        assertTrue(state.restored)
        assertFalse(state.restoreFailed)
        assertNull(state.restoreError)
        assertEquals(1, session.silentMode)
        assertEquals(2, session.count(NkOps.SetDevicePropValueEx))
    }

    @Test
    fun refreshReadFailureKeepsConnectedButNotLoaded() {
        val session = FailingSession()
        val vm = BracketViewModel { session }
        vm.refresh()
        val state = vm.state.value
        assertTrue(state.connected)
        assertFalse(state.cameraLoaded)
        assertEquals(BracketBlockReason.READING, state.blockReason)
        assertNotNull(state.error)
        assertFalse(state.canStart)

        vm.clearError()
        assertNull(vm.state.value.error)
    }

    @Test
    fun refreshWithoutSessionResetsCameraState() {
        var session: PtpIpSession? = FailingSession()
        val vm = BracketViewModel { session }
        vm.refresh()
        assertTrue(vm.state.value.connected)
        session = null
        vm.refresh()
        val state = vm.state.value
        assertFalse(state.connected)
        assertFalse(state.cameraLoaded)
        assertEquals(BracketBlockReason.DISCONNECTED, state.blockReason)
        assertNull(state.exposureModeRaw)
        assertFalse(state.originalEnabled)
        assertNull(state.originalTypeWire)
    }

    @Test
    fun stopAndStopBracketAreSafeWhenIdle() {
        val vm = BracketViewModel { null }
        vm.start()
        vm.stop()
        vm.stopBracket()
        assertEquals(BracketPhase.IDLE, vm.state.value.phase)
        vm.finish()
        assertEquals(BracketPhase.IDLE, vm.state.value.phase)
    }

    private companion object {
        const val SILENT_MODE_PROPERTY = 0x0001D011
    }
}
