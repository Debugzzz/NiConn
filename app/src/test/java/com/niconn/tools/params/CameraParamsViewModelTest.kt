package com.niconn.tools.params

import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropSpecs
import com.niconn.service.PropType
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
class CameraParamsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var previousEnglish = false

    @Before
    fun setUp() {
        previousEnglish = AppLanguage.isEnglish.value
        AppLanguage.isEnglish.value = false
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        AppLanguage.isEnglish.value = previousEnglish
    }

    private data class WriteCall(val opcode: Int, val code: Int, val value: Long)

    private class FakeParamsSession : PtpIpSession() {
        private val userModeSpec = PropSpecs.PropSpec(0xD0FC, PropType.UINT8)
        private val specs: Map<Int, PropSpecs.PropSpec> =
            (ParamKey.entries.map { it.spec } + PropSpecs.EXPOSURE_MODE + userModeSpec + PropSpecs.SILENT_MODE)
                .associateBy { it.code }

        val commands = CopyOnWriteArrayList<Pair<Int, List<Int>>>()
        val writeCalls = CopyOnWriteArrayList<WriteCall>()
        val failWriteCodes = mutableSetOf<Int>()
        val failDescCodes = mutableSetOf<Int>()
        val failReadCodes = mutableSetOf<Int>()
        val readOnlyCodes = mutableSetOf<Int>()
        @Volatile var throwAll: Exception? = null
        @Volatile var rejectAllWrites = false
        @Volatile var throwCancellationOnWrite = false
        @Volatile var blockWritesForever = false
        @Volatile var blockWriteGate: CompletableDeferred<Unit>? = null
        @Volatile var blockCommandAt: Int? = null
        @Volatile var blockCommandGate: CompletableDeferred<Unit>? = null

        private val callCount = AtomicInteger(0)
        private val lock = Any()
        private val values = LinkedHashMap<Int, Long>()
        private val options = LinkedHashMap<Int, List<Long>>()

        fun set(code: Int, value: Long) = synchronized(lock) { values[code] = value }
        fun value(code: Int): Long? = synchronized(lock) { values[code] }
        fun setOptions(code: Int, list: List<Long>) = synchronized(lock) { options[code] = list }
        fun resetCallCount() = callCount.set(0)
        fun callCount(): Int = callCount.get()

        private suspend fun beforeCommand() {
            val n = callCount.incrementAndGet()
            if (n == blockCommandAt) blockCommandGate?.await()
        }

        fun seed(mode: Long = ShootMode.M.raw) {
            set(PropSpecs.EXPOSURE_MODE.code, mode)
            set(PropSpecs.APERTURE.code, 280L)
            set(PropSpecs.SHUTTER.code, 40L)
            set(PropSpecs.ISO.code, 400L)
            set(PropSpecs.EV.code, 0L)
            set(PropSpecs.WHITE_BALANCE.code, 0x0005L)
            set(Specs.METERING.code, 0x0002L)
            set(PropSpecs.FOCUS_MODE.code, 0L)
            set(PropSpecs.AF_AREA_MODE.code, 0x8010L)
            set(PropSpecs.SILENT_MODE.code, 0L)
        }

        fun countOpcode(opcode: Int): Int = commands.count { it.first == opcode }

        private fun encodeDesc(spec: PropSpecs.PropSpec, current: Long): ByteArray {
            val type = spec.type.mtoCode
            val dts = when (type) {
                0x0001, 0x0002 -> 1
                0x0003, 0x0004 -> 2
                else -> 4
            }
            val opts = synchronized(lock) { options[spec.code].orEmpty() }
            val buffer = ByteBuffer.allocate(2 + 2 + 1 + dts * 2 + 1 + 2 + dts * opts.size)
                .order(ByteOrder.LITTLE_ENDIAN)
            buffer.putShort(spec.code.toShort())
            buffer.putShort(type.toShort())
            buffer.put(if (spec.code in readOnlyCodes) 0 else 1)
            fun putValue(v: Long) {
                when (type) {
                    0x0001 -> buffer.put(v.toByte())
                    0x0002 -> buffer.put(v.toByte())
                    0x0003, 0x0004 -> buffer.putShort(v.toShort())
                    0x0005, 0x0006 -> buffer.putInt(v.toInt())
                    else -> buffer.putInt(v.toInt())
                }
            }
            putValue(current)
            putValue(current)
            buffer.put(2) // FormFlag = Enumeration
            buffer.putShort(opts.size.toShort())
            opts.forEach { putValue(it) }
            return buffer.array()
        }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += opcode to params
            beforeCommand()
            throwAll?.let { throw it }
            return when (opcode) {
                NkOps.GetDevicePropDesc -> {
                    val code = params.firstOrNull() ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code in failDescCodes) return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(NkOps.OK, 0, 0, encodeDesc(spec, current))
                }
                NkOps.GetDevicePropValue, NkOps.GetDevicePropValueEx -> {
                    val code = params.firstOrNull() ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code in failReadCodes) return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val data = when (spec.type) {
                        PropType.UINT8 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT8, current)
                        PropType.UINT16 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT16, current)
                        PropType.INT16 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT16, current)
                        PropType.INT32 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT32, current)
                        PropType.UINT32 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT32, current)
                    }
                    CommandResponse(NkOps.OK, 0, 0, data)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            commands += opcode to params
            beforeCommand()
            blockWriteGate?.await()
            if (blockWritesForever) delay(Long.MAX_VALUE)
            if (throwCancellationOnWrite) throw CancellationException("cancelled")
            throwAll?.let { throw it }
            if (opcode != NkOps.SetDevicePropValue && opcode != NkOps.SetDevicePropValueEx) {
                return CommandResponse(NkOps.OK, 0, 0)
            }
            val code = params.firstOrNull() ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
            val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
            val value = when (spec.type) {
                PropType.UINT8 -> DevicePropValueCodec.decodeUInt8(data).toLong()
                PropType.UINT16 -> DevicePropValueCodec.decodeUInt16(data).toLong()
                PropType.INT16 -> DevicePropValueCodec.decodeInt16(data).toLong()
                PropType.INT32 -> DevicePropValueCodec.decodeInt32(data).toLong()
                PropType.UINT32 -> DevicePropValueCodec.decodeUInt32(data)
            }
            writeCalls += WriteCall(opcode, code, value)
            if (rejectAllWrites || code in failWriteCodes) {
                return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
            }
            synchronized(lock) { values[code] = value }
            return CommandResponse(NkOps.OK, 0, 0)
        }
    }

    @Test
    fun noSessionResetsToDisconnectedDefault() = runTest(dispatcher.scheduler) {
        var session: PtpIpSession? = null
        val vm = CameraParamsViewModel { session }
        vm.refreshNow()
        assertFalse(vm.state.value.connected)
        assertFalse(vm.state.value.loaded)
        assertTrue(vm.state.value.items.isEmpty())

        val fake = FakeParamsSession().apply { seed() }
        session = fake
        vm.refreshNow()
        assertTrue(vm.state.value.connected)
        assertTrue(vm.state.value.loaded)
        assertNotNull(vm.state.value.modeCode)

        session = null
        vm.refreshNow()
        val s = vm.state.value
        assertFalse(s.connected)
        assertFalse(s.loaded)
        assertNull(s.modeRaw)
        assertNull(s.modeCode)
        assertNull(s.effectiveMode)
        assertTrue(s.items.isEmpty())
        assertEquals(0L, s.lastSyncAtMs)
    }

    @Test
    fun refreshReadsModeAndAllEightParams() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.A.raw)
            setOptions(PropSpecs.APERTURE.code, listOf(200L, 280L, 400L))
            setOptions(PropSpecs.WHITE_BALANCE.code, listOf(0x0005L, 0x8016L))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.connected)
        assertTrue(s.loaded)
        assertEquals(ShootMode.A.raw, s.modeRaw)
        assertEquals("A", s.modeCode)
        assertEquals(ShootMode.A, s.effectiveMode)
        assertEquals(8, s.items.size)
        assertEquals(280L, s.items[ParamKey.APERTURE]?.rawValue)
        assertEquals(listOf(200L, 280L, 400L), s.items[ParamKey.APERTURE]?.options)
        assertEquals(40L, s.items[ParamKey.SHUTTER]?.rawValue)
        assertEquals(400L, s.items[ParamKey.ISO]?.rawValue)
        assertEquals(0L, s.items[ParamKey.EV]?.rawValue)
        assertEquals(0x0005L, s.items[ParamKey.WB]?.rawValue)
        assertEquals(listOf(0x0005L, 0x8016L), s.items[ParamKey.WB]?.options)
        assertEquals(0x0002L, s.items[ParamKey.METERING]?.rawValue)
        assertEquals(0L, s.items[ParamKey.FOCUS_MODE]?.rawValue)
        assertEquals(0x8010L, s.items[ParamKey.FOCUS_AREA]?.rawValue)
        assertFalse(s.items[ParamKey.ISO]!!.readOnlyByCamera)
        assertTrue(s.lastSyncAtMs > 0L)
        // A 模式：快门锁定，光圈可调
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.SHUTTER))
        assertNull(ParamsRules.lockReason(s, ParamKey.APERTURE))
    }

    @Test
    fun cameraReadOnlyAndDescFallbackAreHandled() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        fake.readOnlyCodes += PropSpecs.EV.code
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertTrue(vm.state.value.items[ParamKey.EV]!!.readOnlyByCamera)
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(vm.state.value, ParamKey.EV))

        // desc 失败时回退到 GetDevicePropValue，并保留上次 readOnly/options
        fake.failDescCodes += PropSpecs.EV.code
        fake.failDescCodes += PropSpecs.ISO.code
        fake.set(PropSpecs.EV.code, 333L)
        fake.set(PropSpecs.ISO.code, 800L)
        vm.refreshNow()
        val s = vm.state.value
        assertEquals(333L, s.items[ParamKey.EV]?.rawValue)
        assertTrue(s.items[ParamKey.EV]!!.readOnlyByCamera)
        assertEquals(800L, s.items[ParamKey.ISO]?.rawValue)
        assertFalse(s.items[ParamKey.ISO]!!.readOnlyByCamera)
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(s, ParamKey.EV))
    }

    @Test
    fun modeLockMatrixFromCameraState() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.A.raw) }
        val vm = CameraParamsViewModel { fake }

        vm.refreshNow()
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(vm.state.value, ParamKey.SHUTTER))
        assertNull(ParamsRules.lockReason(vm.state.value, ParamKey.APERTURE))

        fake.set(PropSpecs.EXPOSURE_MODE.code, ShootMode.P.raw)
        vm.refreshNow()
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(vm.state.value, ParamKey.APERTURE))
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(vm.state.value, ParamKey.SHUTTER))
        assertNull(ParamsRules.lockReason(vm.state.value, ParamKey.ISO))

        fake.set(PropSpecs.EXPOSURE_MODE.code, ShootMode.AUTO.raw)
        vm.refreshNow()
        val s = vm.state.value
        assertEquals("AUTO", s.modeCode)
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.APERTURE))
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.SHUTTER))
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.ISO))
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.WB))
        assertEquals(ParamLock.MODE_LOCKED, ParamsRules.lockReason(s, ParamKey.METERING))
        assertNull(ParamsRules.lockReason(s, ParamKey.EV))
        assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_MODE))
    }

    @Test
    fun userModeResolvesEffectiveMode() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(0x8050L) // U1
            set(0xD0FC, 22L) // M
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        var s = vm.state.value
        assertEquals("U1", s.modeCode)
        assertEquals(ShootMode.M, s.effectiveMode)
        assertNull(ParamsRules.lockReason(s, ParamKey.APERTURE))
        assertNull(ParamsRules.lockReason(s, ParamKey.SHUTTER))

        fake.set(0xD0FC, 19L) // P
        vm.refreshNow()
        s = vm.state.value
        assertEquals("U1", s.modeCode)
        assertEquals(ShootMode.P, s.effectiveMode)
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.APERTURE))
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(s, ParamKey.SHUTTER))

        fake.set(0xD0FC, 99L) // 未知 -> effective null，按可调处理
        vm.refreshNow()
        s = vm.state.value
        assertEquals("U1", s.modeCode)
        assertNull(s.effectiveMode)
        assertNull(ParamsRules.lockReason(s, ParamKey.APERTURE))
        assertNull(ParamsRules.lockReason(s, ParamKey.SHUTTER))
    }

    @Test
    fun setValueIsoWrites1016AndUpdatesStateAndSyncTime() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.A.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val oldSync = vm.state.value.lastSyncAtMs
        Thread.sleep(5)

        vm.setValue(ParamKey.ISO, 800L)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(800L, s.items[ParamKey.ISO]?.rawValue)
        assertEquals(800L, fake.value(PropSpecs.ISO.code))
        assertFalse(s.busy)
        assertNull(s.error)
        assertTrue("lastSync should advance", s.lastSyncAtMs > oldSync)
        val write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(0x1016, write.opcode)
        assertEquals(PropSpecs.ISO.code, write.code)
        assertEquals(800L, write.value)
    }

    @Test
    fun rejectedWriteSetsBilingualErrorKeepsValueAndAutoClears() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.A.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        fake.rejectAllWrites = true

        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        var s = vm.state.value
        assertEquals(
            "设置失败：相机拒绝了该参数（可能当前模式不允许）",
            s.error,
        )
        assertEquals(400L, s.items[ParamKey.ISO]?.rawValue)
        assertEquals(400L, fake.value(PropSpecs.ISO.code))
        assertFalse(s.busy)

        advanceTimeBy(2999)
        runCurrent()
        assertNotNull(vm.state.value.error)
        advanceTimeBy(2)
        runCurrent()
        assertNull(vm.state.value.error)

        // 英文错误文案
        AppLanguage.isEnglish.value = true
        vm.setValue(ParamKey.ISO, 1600L)
        runCurrent()
        assertEquals(
            "Set failed: the camera rejected the value (possibly not allowed in the current mode)",
            vm.state.value.error,
        )
        assertEquals(400L, vm.state.value.items[ParamKey.ISO]?.rawValue)

        // 模式切换失败文案
        AppLanguage.isEnglish.value = false
        vm.setMode(ShootMode.M)
        runCurrent()
        assertEquals("设置失败：相机拒绝了该模式", vm.state.value.error)
        assertEquals(ShootMode.A.raw, vm.state.value.modeRaw)
        advanceTimeBy(3001)
        runCurrent()
        assertNull(vm.state.value.error)
    }

    @Test
    fun setModeAToMUnlocksExposureControls() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.A.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(ParamLock.MODE_AUTO_MATCH, ParamsRules.lockReason(vm.state.value, ParamKey.SHUTTER))

        vm.setMode(ShootMode.M)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(ShootMode.M.raw, s.modeRaw)
        assertEquals("M", s.modeCode)
        assertEquals(ShootMode.M, s.effectiveMode)
        assertNull(ParamsRules.lockReason(s, ParamKey.APERTURE))
        assertNull(ParamsRules.lockReason(s, ParamKey.SHUTTER))
        assertEquals(ShootMode.M.raw, fake.value(PropSpecs.EXPOSURE_MODE.code))
        val write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(PropSpecs.EXPOSURE_MODE.code, write.code)
        assertEquals(ShootMode.M.raw, write.value)
    }

    @Test
    fun switchingFocusModeToMfLocksFocusArea() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertNull(ParamsRules.lockReason(vm.state.value, ParamKey.FOCUS_AREA))

        vm.setValue(ParamKey.FOCUS_MODE, 4L)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(4L, s.items[ParamKey.FOCUS_MODE]?.rawValue)
        assertEquals(ParamLock.MF_FIXED_SINGLE, ParamsRules.lockReason(s, ParamKey.FOCUS_AREA))
        assertEquals(listOf(0x8010L), ParamsRules.options(s, ParamKey.FOCUS_AREA))
        assertNull(ParamsRules.lockReason(s, ParamKey.FOCUS_MODE))
    }

    @Test
    fun pollingExceptionDoesNotCrashOrClearValues() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val itemsBefore = vm.state.value.items
        val modeBefore = vm.state.value.modeRaw

        fake.throwAll = IOException("network down")
        vm.refreshNow() // 不应抛出
        val s = vm.state.value
        assertTrue(s.connected)
        assertTrue(s.loaded)
        assertEquals(modeBefore, s.modeRaw)
        assertEquals(itemsBefore, s.items)

        val throwing = FakeParamsSession().apply { throwAll = IOException("boom") }
        val vm2 = CameraParamsViewModel { throwing }
        vm2.refreshNow()
        assertFalse(vm2.state.value.connected)
        assertFalse(vm2.state.value.loaded)
    }

    @Test
    fun startImmediatelyRefreshesPollsAndStopCancels() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.start()
        vm.start() // 幂等
        runCurrent()
        assertTrue(vm.state.value.connected)
        assertEquals(400L, vm.state.value.items[ParamKey.ISO]?.rawValue)

        fake.set(PropSpecs.ISO.code, 800L)
        advanceTimeBy(801)
        runCurrent()
        assertEquals(800L, vm.state.value.items[ParamKey.ISO]?.rawValue)

        vm.stop()
        val commandsAtStop = fake.commands.size
        fake.set(PropSpecs.ISO.code, 1600L)
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(800L, vm.state.value.items[ParamKey.ISO]?.rawValue)
        assertEquals(commandsAtStop, fake.commands.size)
    }

    @Test
    fun refreshButtonTriggersSingleRefresh() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refresh()
        runCurrent()
        assertTrue(vm.state.value.connected)
        assertTrue(vm.state.value.loaded)
        assertEquals(8, vm.state.value.items.size)
    }

    @Test
    fun pollRefreshWaitingOnWriteDoesNotLeaveBusyStuck() = runTest(dispatcher.scheduler) {
        // 模拟 Android Main.immediate：mutex 解锁时等待中的轮询内联恢复，
        // 旧实现会让轮询携带刷新开始时的 busy=true 覆盖写入 finally 的 busy=false。
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertFalse(vm.state.value.busy)
        fake.resetCallCount()

        val writeGate = CompletableDeferred<Unit>()
        fake.blockWriteGate = writeGate
        vm.setValue(ParamKey.ISO, 800L)
        assertTrue(vm.state.value.busy)
        assertEquals(1, fake.callCount()) // 写入命令已发出并挂起

        val pollGate = CompletableDeferred<Unit>()
        fake.blockCommandAt = 14
        // 写入(1) + 写入内回读的 9 条 desc(2..10) + SilentMode(11) + 优化校准读取(12..13) 后，轮询首条 desc
        fake.blockCommandGate = pollGate
        val pollJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.refreshNow() }

        writeGate.complete(Unit)
        // 此时写入已结束并复位 busy=false；轮询在 unlock 时内联恢复并挂起在其首条命令
        assertFalse(vm.state.value.busy)
        fake.blockWriteGate = null

        pollGate.complete(Unit)
        pollJob.join()
        // 轮询完成后的状态提交不得用旧 busy 快照覆盖
        assertFalse(vm.state.value.busy)
        assertTrue(vm.state.value.connected)

        vm.setValue(ParamKey.ISO, 1600L)
        runCurrent()
        assertEquals(1600L, vm.state.value.items[ParamKey.ISO]?.rawValue)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun writeTimeoutResetsBusyAndAllowsNextWrite() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        fake.blockWritesForever = true
        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        assertTrue(vm.state.value.busy)

        advanceTimeBy(CameraParamsViewModel.COMMAND_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertNotNull(vm.state.value.error)
        assertTrue(vm.state.value.error!!.contains("超时"))

        fake.blockWritesForever = false
        vm.setValue(ParamKey.ISO, 1600L)
        advanceUntilIdle()
        assertEquals(1600L, vm.state.value.items[ParamKey.ISO]?.rawValue)
        assertEquals(1600L, fake.value(PropSpecs.ISO.code))
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun writeExceptionAndCancellationAlwaysResetBusy() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        fake.throwCancellationOnWrite = true
        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        assertFalse(vm.state.value.busy)

        fake.throwCancellationOnWrite = false
        fake.throwAll = IOException("boom")
        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertNotNull(vm.state.value.error)

        fake.throwAll = null
        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        assertEquals(800L, vm.state.value.items[ParamKey.ISO]?.rawValue)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun setValueWhileBusyQueuesWritesInsteadOfDropping() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        val gate = CompletableDeferred<Unit>()
        fake.blockWriteGate = gate
        vm.setValue(ParamKey.ISO, 800L)
        runCurrent()
        assertTrue(vm.state.value.busy)

        vm.setValue(ParamKey.ISO, 1600L)
        runCurrent()
        assertTrue(vm.state.value.busy)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.busy)
        assertEquals(1600L, vm.state.value.items[ParamKey.ISO]?.rawValue)
        assertEquals(
            listOf(800L, 1600L),
            fake.writeCalls.filter { it.code == PropSpecs.ISO.code }.map { it.value },
        )
    }

    @Test
    fun refreshReadsElectronicShutterViaExProperty() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.SILENT_MODE.code, 1L)
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.connected)
        assertEquals(true, s.electronicShutter)
        val exReads = fake.commands.filter { it.first == NkOps.GetDevicePropValueEx }
        assertEquals(1, exReads.size)
        assertEquals(listOf(PropSpecs.SILENT_MODE.code), exReads.first().second)
    }

    @Test
    fun setElectronicShutterWritesExPropertyAndUpdatesState() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(false, vm.state.value.electronicShutter)

        // 与当前值相同：不产生写入
        val writesBefore = fake.writeCalls.size
        vm.setElectronicShutter(false)
        advanceUntilIdle()
        assertEquals(writesBefore, fake.writeCalls.size)

        vm.setElectronicShutter(true)
        advanceUntilIdle()

        assertEquals(true, vm.state.value.electronicShutter)
        assertEquals(1L, fake.value(PropSpecs.SILENT_MODE.code))
        val write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValueEx, write.opcode)
        assertEquals(PropSpecs.SILENT_MODE.code, write.code)
        assertEquals(1L, write.value)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)

        vm.setElectronicShutter(false)
        advanceUntilIdle()
        assertEquals(false, vm.state.value.electronicShutter)
        assertEquals(0L, fake.value(PropSpecs.SILENT_MODE.code))
        assertEquals(NkOps.SetDevicePropValueEx, fake.writeCalls.last().opcode)
        assertEquals(0L, fake.writeCalls.last().value)
    }

    @Test
    fun rejectedElectronicShutterWriteShowsBilingualErrorAndKeepsValue() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        fake.failWriteCodes += PropSpecs.SILENT_MODE.code

        vm.setElectronicShutter(true)
        runCurrent()
        assertEquals(
            "设置失败：相机拒绝了电子快门设置（部分模式或闪光同步下不可用）",
            vm.state.value.error,
        )
        assertEquals(false, vm.state.value.electronicShutter)
        assertEquals(0L, fake.value(PropSpecs.SILENT_MODE.code))
        assertFalse(vm.state.value.busy)

        AppLanguage.isEnglish.value = true
        vm.setElectronicShutter(true)
        runCurrent()
        assertEquals(
            "Set failed: the camera rejected the electronic shutter setting (possibly not allowed in this mode or with flash sync)",
            vm.state.value.error,
        )
        assertEquals(false, vm.state.value.electronicShutter)
    }

    @Test
    fun silentModeReadFailureLeavesElectronicShutterNullWithoutBreakingParams() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        fake.failReadCodes += PropSpecs.SILENT_MODE.code
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.connected)
        assertTrue(s.loaded)
        assertEquals(8, s.items.size)
        assertNull(s.electronicShutter)
    }

    @Test
    fun markDisconnectedClearsStaleStateForParamsPage() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.SILENT_MODE.code, 1L)
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertTrue(vm.state.value.connected)
        assertTrue(vm.state.value.loaded)
        assertEquals(true, vm.state.value.electronicShutter)

        vm.stop()
        vm.markDisconnected()
        val s = vm.state.value
        assertFalse(s.connected)
        assertFalse(s.loaded)
        assertTrue(s.items.isEmpty())
        assertNull(s.electronicShutter)
        assertNull(s.modeCode)
        assertNull(s.error)
        assertFalse(s.busy)
    }
}
