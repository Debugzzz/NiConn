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
    private data class StringWriteCall(val opcode: Int, val code: Int, val text: String)

    private class FakeParamsSession : PtpIpSession() {
        private val userModeSpec = PropSpecs.PropSpec(0xD0FC, PropType.UINT8)
        private val specs: Map<Int, PropSpecs.PropSpec> =
            (ParamKey.entries.map { it.spec } + PropSpecs.EXPOSURE_MODE + userModeSpec + PropSpecs.SILENT_MODE)
                .associateBy { it.code }

        val commands = CopyOnWriteArrayList<Pair<Int, List<Int>>>()
        val writeCalls = CopyOnWriteArrayList<WriteCall>()
        val stringWriteCalls = CopyOnWriteArrayList<StringWriteCall>()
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
        private val stringValues = LinkedHashMap<Int, String>()
        private val stringOptions = LinkedHashMap<Int, List<String>>()

        fun set(code: Int, value: Long) = synchronized(lock) { values[code] = value }
        fun value(code: Int): Long? = synchronized(lock) { values[code] }
        fun setOptions(code: Int, list: List<Long>) = synchronized(lock) { options[code] = list }
        fun setStringProp(code: Int, current: String, options: List<String>) = synchronized(lock) {
            stringValues[code] = current
            stringOptions[code] = options
        }
        fun stringValue(code: Int): String? = synchronized(lock) { stringValues[code] }
        fun setStringOptions(code: Int, list: List<String>) = synchronized(lock) {
            stringOptions[code] = list
        }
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
            set(PropSpecs.ISO_AUTO_CONTROL.code, 1L)
            set(PropSpecs.ISO_AUTO_HIGH_LIMIT.code, 51200L)
            set(PropSpecs.ISO_AUTO_SHUTTER_TIME.code, 0x0001003CL)
            set(PropSpecs.SHUTTER_TYPE.code, 2L)
            set(PropSpecs.WHITE_BALANCE.code, 0x0005L)
            set(Specs.METERING.code, 0x0002L)
            set(PropSpecs.ACTIVE_D_LIGHTING.code, 3L)
            set(PropSpecs.COLOR_SPACE.code, 0L)
            set(PropSpecs.TONE_MODE.code, 0L)
            set(PropSpecs.HDR_MODE.code, 1L)
            set(PropSpecs.HDR_STRENGTH.code, 0xFFFFL)
            set(PropSpecs.FOCUS_MODE.code, 0L)
            set(PropSpecs.AF_AREA_MODE.code, 0x8010L)
            set(PropSpecs.SILENT_MODE.code, 0L)
            // 第二/三级参数默认值（来自相机探测）。
            set(PropSpecs.EXPOSURE_EV_STEP.code, 2L)
            set(PropSpecs.ISO_STEP.code, 2L)
            set(PropSpecs.EXPOSURE_DELAY.code, 0L)
            set(PropSpecs.FLICKER_REDUCTION_SETTING.code, 0L)
            set(PropSpecs.DECREASE_FLICKER.code, 255L)
            setStringProp(
                PropSpecs.IMAGE_SIZE.code,
                "5568x3712",
                listOf("5568x3712", "4176x2784", "2784x1856"),
            )
            set(PropSpecs.COMPRESSION_SETTING.code, 12L)
            set(PropSpecs.RAW_COMPRESSION_TYPE.code, 0L)
            set(PropSpecs.NOISE_REDUCTION.code, 0L)
            set(PropSpecs.NOISE_REDUCTION_HI_ISO.code, 3L)
            set(PropSpecs.VIGNETTE_CONTROL.code, 3L)
            set(PropSpecs.AUTO_DISTORTION.code, 1L)
            set(PropSpecs.DIFFRACTION_COMPENSATION.code, 1L)
            set(PropSpecs.VIBRATION_REDUCTION.code, 0L)
            set(PropSpecs.AF_SUBJECT_DETECTION.code, 1L)
            set(PropSpecs.DYNAMIC_AF_ON_AF_C.code, 0L)
            set(PropSpecs.DYNAMIC_AF_ON_AF_S.code, 3L)
            set(PropSpecs.AF_STILL_LOCK_ON_ACROSS.code, 3L)
            set(PropSpecs.WIDE_AREA_AF_C1.code, 3843L)
            set(PropSpecs.WIDE_AREA_AF_C2.code, 775L)
            set(PropSpecs.INTERNAL_FLASH_MODE.code, 0L)
            set(PropSpecs.FLASH_COMPENSATION.code, 0L)
            set(PropSpecs.FLASH_SYNC_SPEED.code, 65736L)
            set(PropSpecs.FLASH_SLOW_SPEED_LIMIT.code, 65596L)
        }

        fun countOpcode(opcode: Int): Int = commands.count { it.first == opcode }

        private fun encodeString(text: String): ByteArray {
            val bytes = text.toByteArray(Charsets.UTF_16LE)
            return byteArrayOf((bytes.size / 2).toByte()) + bytes
        }

        private fun encodeDesc(
            spec: PropSpecs.PropSpec,
            current: Long,
            extendedCode: Boolean = false,
        ): ByteArray {
            val type = spec.type.mtoCode
            val codeBytes = if (extendedCode) 4 else 2
            if (spec.type == PropType.STR) {
                val currentText = synchronized(lock) { stringValues[spec.code] }.orEmpty()
                val stringOpts = synchronized(lock) { stringOptions[spec.code].orEmpty() }
                val defaultBytes = encodeString(currentText)
                val currentBytes = encodeString(currentText)
                val optionBytes = stringOpts.map(::encodeString)
                val size = codeBytes + 2 + 1 + defaultBytes.size + currentBytes.size +
                    1 + 2 + optionBytes.sumOf { it.size }
                val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
                if (extendedCode) buffer.putInt(spec.code) else buffer.putShort(spec.code.toShort())
                buffer.putShort(type.toShort())
                buffer.put(if (spec.code in readOnlyCodes) 0 else 1)
                buffer.put(defaultBytes)
                buffer.put(currentBytes)
                buffer.put(2) // FormFlag = Enumeration
                buffer.putShort(stringOpts.size.toShort())
                optionBytes.forEach { buffer.put(it) }
                return buffer.array()
            }
            val dts = when (type) {
                0x0001, 0x0002 -> 1
                0x0003, 0x0004 -> 2
                else -> 4
            }
            val opts = synchronized(lock) { options[spec.code].orEmpty() }
            val buffer = ByteBuffer.allocate(codeBytes + 2 + 1 + dts * 2 + 1 + 2 + dts * opts.size)
                .order(ByteOrder.LITTLE_ENDIAN)
            if (extendedCode) buffer.putInt(spec.code) else buffer.putShort(spec.code.toShort())
            buffer.putShort(type.toShort())
            buffer.put(if (spec.code in readOnlyCodes) 0 else 1)
            fun putValue(v: Long) {
                when (type) {
                    0x0001, 0x0002 -> buffer.put(v.toByte())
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
                NkOps.GetDevicePropDesc, NkOps.GetDevicePropDescEx -> {
                    val code = params.firstOrNull() ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code in failDescCodes) return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val extended = opcode == NkOps.GetDevicePropDescEx
                    if (spec.type == PropType.STR) {
                        synchronized(lock) { stringValues[code] }
                            ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                        return CommandResponse(NkOps.OK, 0, 0, encodeDesc(spec, 0L, extendedCode = extended))
                    }
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(
                        NkOps.OK,
                        0,
                        0,
                        encodeDesc(spec, current, extendedCode = extended),
                    )
                }
                NkOps.GetDevicePropValue, NkOps.GetDevicePropValueEx -> {
                    val code = params.firstOrNull() ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code in failReadCodes) return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    if (spec.type == PropType.STR) {
                        val text = synchronized(lock) { stringValues[code] }
                            ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                        return CommandResponse(NkOps.OK, 0, 0, DevicePropValueCodec.encodeString(text))
                    }
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val data = when (spec.type) {
                        PropType.INT8 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT8, current)
                        PropType.UINT8 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT8, current)
                        PropType.UINT16 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT16, current)
                        PropType.INT16 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT16, current)
                        PropType.INT32 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_INT32, current)
                        PropType.UINT32 -> DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT32, current)
                        PropType.STR -> ByteArray(0)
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
            if (spec.type == PropType.STR) {
                val text = DevicePropValueCodec.decodeString(data)
                    ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                stringWriteCalls += StringWriteCall(opcode, code, text)
                if (rejectAllWrites || code in failWriteCodes) {
                    return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                }
                synchronized(lock) { stringValues[code] = text }
                return CommandResponse(NkOps.OK, 0, 0)
            }
            val value = when (spec.type) {
                PropType.INT8 -> DevicePropValueCodec.decodeInt8(data)
                PropType.UINT8 -> DevicePropValueCodec.decodeUInt8(data).toLong()
                PropType.UINT16 -> DevicePropValueCodec.decodeUInt16(data).toLong()
                PropType.INT16 -> DevicePropValueCodec.decodeInt16(data).toLong()
                PropType.INT32 -> DevicePropValueCodec.decodeInt32(data).toLong()
                PropType.UINT32 -> DevicePropValueCodec.decodeUInt32(data)
                PropType.STR -> 0L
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
    fun refreshReadsModeAndAllParams() = runTest(dispatcher.scheduler) {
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
        assertEquals(41, s.items.size)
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
    fun refreshReadsNewParamsWithCameraValuesAndOptions() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.ISO_AUTO_CONTROL.code, 1L)
            setOptions(PropSpecs.ISO_AUTO_CONTROL.code, listOf(0L, 1L))
            set(PropSpecs.ISO_AUTO_HIGH_LIMIT.code, 51200L)
            setOptions(PropSpecs.ISO_AUTO_HIGH_LIMIT.code, listOf(100L, 51200L, 204800L))
            set(PropSpecs.ISO_AUTO_SHUTTER_TIME.code, 0x0001003CL)
            setOptions(
                PropSpecs.ISO_AUTO_SHUTTER_TIME.code,
                listOf(0x0001003CL, 0x000107D0L, 0xFFFFFFFFL),
            )
            set(PropSpecs.SHUTTER_TYPE.code, 2L)
            setOptions(PropSpecs.SHUTTER_TYPE.code, listOf(0L, 1L, 2L))
            set(PropSpecs.ACTIVE_D_LIGHTING.code, 3L)
            setOptions(PropSpecs.ACTIVE_D_LIGHTING.code, listOf(0L, 2L, 3L, 4L, 5L, 0xFFFFL))
            set(PropSpecs.COLOR_SPACE.code, 0L)
            setOptions(PropSpecs.COLOR_SPACE.code, listOf(0L, 1L))
            set(PropSpecs.TONE_MODE.code, 0L)
            setOptions(PropSpecs.TONE_MODE.code, listOf(0L, 2L))
            set(PropSpecs.HDR_MODE.code, 1L)
            setOptions(PropSpecs.HDR_MODE.code, listOf(0L, 1L, 0x101L))
            set(PropSpecs.HDR_STRENGTH.code, 0xFFFFL)
            setOptions(PropSpecs.HDR_STRENGTH.code, listOf(2L, 3L, 4L, 5L, 0xFFFFL))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.connected)
        assertTrue(s.loaded)
        assertEquals(41, s.items.size)

        val expected = mapOf(
            ParamKey.ISO_AUTO to (1L to listOf(0L, 1L)),
            ParamKey.ISO_AUTO_HIGH_LIMIT to (51200L to listOf(100L, 51200L, 204800L)),
            ParamKey.ISO_AUTO_MIN_SHUTTER to (
                0x0001003CL to listOf(0x0001003CL, 0x000107D0L, 0xFFFFFFFFL)
            ),
            ParamKey.SHUTTER_TYPE to (2L to listOf(0L, 1L, 2L)),
            ParamKey.ACTIVE_D_LIGHTING to (3L to listOf(0L, 2L, 3L, 4L, 5L, 0xFFFFL)),
            ParamKey.COLOR_SPACE to (0L to listOf(0L, 1L)),
            ParamKey.TONE_MODE to (0L to listOf(0L, 2L)),
            ParamKey.HDR_MODE to (1L to listOf(0L, 1L, 0x101L)),
            ParamKey.HDR_STRENGTH to (0xFFFFL to listOf(2L, 3L, 4L, 5L, 0xFFFFL)),
        )
        for ((key, expectedValue) in expected) {
            val item = s.items[key]
            assertNotNull("missing $key", item)
            assertEquals("$key raw", expectedValue.first, item!!.rawValue)
            assertEquals("$key options", expectedValue.second, item.options)
            assertFalse("$key readOnly", item.readOnlyByCamera)
            assertNull("$key lock", ParamsRules.lockReason(s, key))
        }
    }

    @Test
    fun refreshReadsSecondAndThirdTierParams() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            setStringOptions(
                PropSpecs.IMAGE_SIZE.code,
                listOf("5568x3712", "4176x2784", "2784x1856"),
            )
            setOptions(PropSpecs.COMPRESSION_SETTING.code, listOf(0L, 2L, 4L, 12L))
            setOptions(PropSpecs.WIDE_AREA_AF_C1.code, listOf(3585L, 3843L, 4100L))
            setOptions(PropSpecs.FLASH_SYNC_SPEED.code, listOf(65596L, 65736L))
            setOptions(PropSpecs.FLASH_COMPENSATION.code, listOf(-18L, -6L, 0L, 6L, 18L))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.connected)
        assertTrue(s.loaded)
        assertEquals(41, s.items.size)

        val expectedRaw = mapOf(
            ParamKey.EXPOSURE_EV_STEP to 2L,
            ParamKey.ISO_STEP to 2L,
            ParamKey.EXPOSURE_DELAY to 0L,
            ParamKey.FLICKER_REDUCTION to 0L,
            ParamKey.FLICKER_FREQUENCY to 255L,
            ParamKey.IMAGE_SIZE to 0L,
            ParamKey.COMPRESSION to 12L,
            ParamKey.RAW_COMPRESSION to 0L,
            ParamKey.NOISE_REDUCTION to 0L,
            ParamKey.NOISE_REDUCTION_HI_ISO to 3L,
            ParamKey.VIGNETTE_CONTROL to 3L,
            ParamKey.AUTO_DISTORTION to 1L,
            ParamKey.DIFFRACTION_COMPENSATION to 1L,
            ParamKey.VIBRATION_REDUCTION to 0L,
            ParamKey.AF_SUBJECT_DETECTION to 1L,
            ParamKey.AF_C_PRIORITY to 0L,
            ParamKey.AF_S_PRIORITY to 3L,
            ParamKey.AF_LOCK_ON to 3L,
            ParamKey.WIDE_AREA_AF_C1 to 3843L,
            ParamKey.WIDE_AREA_AF_C2 to 775L,
            ParamKey.INTERNAL_FLASH_MODE to 0L,
            ParamKey.FLASH_COMPENSATION to 0L,
            ParamKey.FLASH_SYNC_SPEED to 65736L,
            ParamKey.FLASH_SLOW_SPEED_LIMIT to 65596L,
        )
        for ((key, raw) in expectedRaw) {
            val item = s.items[key]
            assertNotNull("missing $key", item)
            assertEquals("$key raw", raw, item!!.rawValue)
            assertFalse("$key readOnly", item.readOnlyByCamera)
        }

        val imageSize = s.items[ParamKey.IMAGE_SIZE]!!
        assertEquals(listOf(0L, 1L, 2L), imageSize.options)
        assertEquals(
            mapOf(0L to "5568x3712", 1L to "4176x2784", 2L to "2784x1856"),
            imageSize.optionLabels,
        )
        assertEquals(listOf(0L, 2L, 4L, 12L), s.items[ParamKey.COMPRESSION]?.options)
        assertEquals(listOf(3585L, 3843L, 4100L), s.items[ParamKey.WIDE_AREA_AF_C1]?.options)
        assertEquals(listOf(65596L, 65736L), s.items[ParamKey.FLASH_SYNC_SPEED]?.options)
        assertEquals(
            listOf(-18L, -6L, 0L, 6L, 18L),
            s.items[ParamKey.FLASH_COMPENSATION]?.options,
        )
    }

    @Test
    fun refreshReadsInt8AndExPropertiesFromCamera() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.FLASH_COMPENSATION.code, -6L)
            setOptions(PropSpecs.FLASH_COMPENSATION.code, listOf(-18L, -6L, 0L, 6L, 18L))
            set(PropSpecs.AF_SUBJECT_DETECTION.code, 2L)
            setOptions(
                PropSpecs.AF_SUBJECT_DETECTION.code,
                listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L),
            )
            setOptions(PropSpecs.WIDE_AREA_AF_C1.code, listOf(3585L, 3843L, 4100L))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertEquals(41, s.items.size)

        assertEquals(-6L, s.items[ParamKey.FLASH_COMPENSATION]?.rawValue)
        assertEquals(
            listOf(-18L, -6L, 0L, 6L, 18L),
            s.items[ParamKey.FLASH_COMPENSATION]?.options,
        )
        assertEquals(2L, s.items[ParamKey.AF_SUBJECT_DETECTION]?.rawValue)
        assertEquals(
            listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L),
            s.items[ParamKey.AF_SUBJECT_DETECTION]?.options,
        )
        assertEquals(3843L, s.items[ParamKey.WIDE_AREA_AF_C1]?.rawValue)
        assertEquals(listOf(3585L, 3843L, 4100L), s.items[ParamKey.WIDE_AREA_AF_C1]?.options)

        val exDescCodes = fake.commands
            .filter { it.first == NkOps.GetDevicePropDescEx }
            .map { it.second.first() }
            .toSet()
        val exCodes = setOf(
            PropSpecs.TONE_MODE.code,
            PropSpecs.AF_SUBJECT_DETECTION.code,
            PropSpecs.WIDE_AREA_AF_C1.code,
            PropSpecs.WIDE_AREA_AF_C2.code,
        )
        assertTrue(exDescCodes.containsAll(exCodes))
        val normalDescCodes = fake.commands
            .filter { it.first == NkOps.GetDevicePropDesc }
            .map { it.second.first() }
            .toSet()
        assertTrue(normalDescCodes.none { it in exCodes })
    }

    @Test
    fun cameraReadOnlyMarksNewParamReadOnly() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        fake.readOnlyCodes += PropSpecs.ISO_AUTO_HIGH_LIMIT.code
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value
        assertTrue(s.items[ParamKey.ISO_AUTO_HIGH_LIMIT]!!.readOnlyByCamera)
        assertEquals(
            ParamLock.CAMERA_READ_ONLY,
            ParamsRules.lockReason(s, ParamKey.ISO_AUTO_HIGH_LIMIT),
        )
        assertFalse(s.items[ParamKey.HDR_MODE]!!.readOnlyByCamera)
        assertNull(ParamsRules.lockReason(s, ParamKey.HDR_MODE))
    }

    @Test
    fun cameraGetSetZeroMarksNewParamReadOnly() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            readOnlyCodes += PropSpecs.AF_SUBJECT_DETECTION.code
            readOnlyCodes += PropSpecs.VIBRATION_REDUCTION.code
            readOnlyCodes += PropSpecs.IMAGE_SIZE.code
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val s = vm.state.value

        val readOnlyKeys = listOf(
            ParamKey.AF_SUBJECT_DETECTION,
            ParamKey.VIBRATION_REDUCTION,
            ParamKey.IMAGE_SIZE,
        )
        for (key in readOnlyKeys) {
            val item = s.items[key]
            assertNotNull("missing $key", item)
            assertTrue("$key readOnly", item!!.readOnlyByCamera)
            assertEquals(
                "$key lock",
                ParamLock.CAMERA_READ_ONLY,
                ParamsRules.lockReason(s, key),
            )
        }
        assertFalse(s.items[ParamKey.FLASH_COMPENSATION]!!.readOnlyByCamera)
        assertNull(ParamsRules.lockReason(s, ParamKey.FLASH_COMPENSATION))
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
    fun setValueWritesNewParamsVia1016AndRefreshesState() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.ISO_AUTO_CONTROL.code, 0L)
            set(PropSpecs.HDR_MODE.code, 0L)
            set(PropSpecs.HDR_STRENGTH.code, 3L)
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(0L, vm.state.value.items[ParamKey.ISO_AUTO]?.rawValue)
        assertEquals(ParamLock.ISO_AUTO_OFF, ParamsRules.lockReason(vm.state.value, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertEquals(ParamLock.HDR_OFF, ParamsRules.lockReason(vm.state.value, ParamKey.HDR_STRENGTH))

        vm.setValue(ParamKey.ISO_AUTO, 1L)
        advanceUntilIdle()
        var s = vm.state.value
        assertEquals(1L, s.items[ParamKey.ISO_AUTO]?.rawValue)
        assertEquals(1L, fake.value(PropSpecs.ISO_AUTO_CONTROL.code))
        assertNull(ParamsRules.lockReason(s, ParamKey.ISO_AUTO_HIGH_LIMIT))
        assertFalse(s.busy)
        assertNull(s.error)
        var write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(0x1016, write.opcode)
        assertEquals(PropSpecs.ISO_AUTO_CONTROL.code, write.code)
        assertEquals(1L, write.value)

        vm.setValue(ParamKey.HDR_MODE, 0x101L)
        advanceUntilIdle()
        s = vm.state.value
        assertEquals(0x101L, s.items[ParamKey.HDR_MODE]?.rawValue)
        assertEquals(0x101L, fake.value(PropSpecs.HDR_MODE.code))
        assertNull(ParamsRules.lockReason(s, ParamKey.HDR_STRENGTH))
        assertFalse(s.busy)
        write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(0x1016, write.opcode)
        assertEquals(PropSpecs.HDR_MODE.code, write.code)
        assertEquals(0x101L, write.value)
    }

    @Test
    fun setToneModeWritesViaExAndReadOnlyFromDescEx() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            set(PropSpecs.TONE_MODE.code, 0L)
            setOptions(PropSpecs.TONE_MODE.code, listOf(0L, 2L))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        var s = vm.state.value
        assertEquals(0L, s.items[ParamKey.TONE_MODE]?.rawValue)
        assertEquals(listOf(0L, 2L), s.items[ParamKey.TONE_MODE]?.options)
        assertFalse(s.items[ParamKey.TONE_MODE]!!.readOnlyByCamera)
        assertTrue(fake.countOpcode(NkOps.GetDevicePropDescEx) >= 1)

        vm.setValue(ParamKey.TONE_MODE, 2L)
        advanceUntilIdle()
        s = vm.state.value
        assertEquals(2L, s.items[ParamKey.TONE_MODE]?.rawValue)
        assertEquals(2L, fake.value(PropSpecs.TONE_MODE.code))
        assertEquals(ParamLock.HLG_TONE, ParamsRules.lockReason(s, ParamKey.COLOR_SPACE))
        val write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValueEx, write.opcode)
        assertEquals(PropSpecs.TONE_MODE.code, write.code)
        assertEquals(2L, write.value)

        val readOnlyFake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            readOnlyCodes += PropSpecs.TONE_MODE.code
        }
        val vm2 = CameraParamsViewModel { readOnlyFake }
        vm2.refreshNow()
        assertTrue(vm2.state.value.items[ParamKey.TONE_MODE]!!.readOnlyByCamera)
        assertEquals(ParamLock.CAMERA_READ_ONLY, ParamsRules.lockReason(vm2.state.value, ParamKey.TONE_MODE))
    }

    @Test
    fun setImageSizeWritesStringPayloadViaSetDevicePropValue() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply { seed(ShootMode.M.raw) }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val before = vm.state.value.items[ParamKey.IMAGE_SIZE]!!
        assertEquals(0L, before.rawValue)
        assertFalse(before.readOnlyByCamera)
        assertTrue(fake.stringWriteCalls.isEmpty())

        vm.setValue(ParamKey.IMAGE_SIZE, 1L)
        advanceUntilIdle()

        val s = vm.state.value
        val item = s.items[ParamKey.IMAGE_SIZE]!!
        assertEquals(1L, item.rawValue)
        assertEquals(listOf(0L, 1L, 2L), item.options)
        assertEquals(
            mapOf(0L to "5568x3712", 1L to "4176x2784", 2L to "2784x1856"),
            item.optionLabels,
        )
        assertFalse(item.readOnlyByCamera)
        assertEquals("4176x2784", fake.stringValue(PropSpecs.IMAGE_SIZE.code))
        val write = fake.stringWriteCalls.single()
        assertEquals(NkOps.SetDevicePropValue, write.opcode)
        assertEquals(PropSpecs.IMAGE_SIZE.code, write.code)
        assertEquals("4176x2784", write.text)
        assertTrue(
            fake.commands.any {
                it.first == NkOps.SetDevicePropValue &&
                    it.second == listOf(PropSpecs.IMAGE_SIZE.code)
            },
        )
        assertFalse(s.busy)
        assertNull(s.error)
    }

    @Test
    fun rejectedImageSizeWriteKeepsOldValueAndShowsError() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            failWriteCodes += PropSpecs.IMAGE_SIZE.code
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        vm.setValue(ParamKey.IMAGE_SIZE, 2L)
        runCurrent()

        assertEquals("5568x3712", fake.stringValue(PropSpecs.IMAGE_SIZE.code))
        assertEquals(
            "设置失败：相机拒绝了该参数（可能当前模式不允许）",
            vm.state.value.error,
        )
        assertEquals(0L, vm.state.value.items[ParamKey.IMAGE_SIZE]?.rawValue)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun setAfSubjectDetectionWritesViaExAndUpdatesState() = runTest(dispatcher.scheduler) {
        val fake = FakeParamsSession().apply {
            seed(ShootMode.M.raw)
            setOptions(PropSpecs.AF_SUBJECT_DETECTION.code, listOf(0L, 1L, 2L, 3L))
        }
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(1L, vm.state.value.items[ParamKey.AF_SUBJECT_DETECTION]?.rawValue)

        vm.setValue(ParamKey.AF_SUBJECT_DETECTION, 3L)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(3L, s.items[ParamKey.AF_SUBJECT_DETECTION]?.rawValue)
        assertEquals(3L, fake.value(PropSpecs.AF_SUBJECT_DETECTION.code))
        val write = fake.writeCalls.last()
        assertEquals(NkOps.SetDevicePropValueEx, write.opcode)
        assertEquals(PropSpecs.AF_SUBJECT_DETECTION.code, write.code)
        assertEquals(3L, write.value)
        assertFalse(s.busy)
        assertNull(s.error)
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
        assertEquals(41, vm.state.value.items.size)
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
        fake.blockCommandAt = 47
        // 写入(1) + 写入内回读的拍摄模式与 41 条参数 desc(2..43) + SilentMode Ex(44) + 优化校准读取(45..46) 后，轮询首条 desc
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
        assertEquals(41, s.items.size)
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
