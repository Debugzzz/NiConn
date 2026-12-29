package com.niconn.tools.bracket

import com.niconn.protocol.CommandResponse
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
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
}
