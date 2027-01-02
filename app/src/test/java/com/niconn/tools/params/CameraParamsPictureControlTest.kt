package com.niconn.tools.params

import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropSpecs
import com.niconn.service.PropType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CameraParamsPictureControlTest {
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

    private data class WriteRecord(
        val opcode: Int,
        val params: List<Int>,
        val data: ByteArray,
    )

    private class FakePcSession : PtpIpSession() {
        private val specs: Map<Int, PropSpecs.PropSpec> =
            (ParamKey.entries.map { it.spec } + PropSpecs.EXPOSURE_MODE)
                .associateBy { it.code }

        val commands = CopyOnWriteArrayList<Pair<Int, List<Int>>>()
        val writes = CopyOnWriteArrayList<WriteRecord>()

        @Volatile var activeItem: Int = 1
        @Volatile var activeReadOnly: Boolean = false
        @Volatile var pcSupported: Boolean = true
        @Volatile var rejectPcWrites: Boolean = false
        @Volatile var rejectActiveWrite: Boolean = false
        @Volatile var blockPcWritesForever: Boolean = false
        @Volatile var activeEnumValues: List<Int>? = null
        @Volatile var failActiveDesc: Boolean = false
        @Volatile var failDataList: Boolean = false
        @Volatile var failCapabilityList: Boolean = false
        @Volatile var failData: Boolean = false
        @Volatile var failCapability: Boolean = false
        @Volatile var hideFromDataList: Set<Int> = emptySet()
        @Volatile var blockAtOpcode: Int? = null
        @Volatile var blockGate: CompletableDeferred<Unit>? = null

        private val lock = Any()
        private val values = LinkedHashMap<Int, Long>()
        private val defaultDataByItem = LinkedHashMap<Int, PictureControlData>()
        private val currentDataByItem = LinkedHashMap<Int, PictureControlData>()
        private val capabilityByItem = LinkedHashMap<Int, PictureControlCapability>()

        fun seed(mode: Long = ShootMode.A.raw) {
            set(PropSpecs.EXPOSURE_MODE.code, mode)
            set(PropSpecs.APERTURE.code, 280L)
            set(PropSpecs.SHUTTER.code, 40L)
            set(PropSpecs.ISO.code, 400L)
            set(PropSpecs.EV.code, 0L)
            set(PropSpecs.WHITE_BALANCE.code, 0x0005L)
            set(Specs.METERING.code, 0x0002L)
            set(PropSpecs.FOCUS_MODE.code, 0L)
            set(PropSpecs.AF_AREA_MODE.code, 0x8010L)
        }

        fun set(code: Int, value: Long) = synchronized(lock) { values[code] = value }
        fun value(code: Int): Long? = synchronized(lock) { values[code] }

        fun seedItem(
            item: Int,
            defaultData: PictureControlData,
            currentData: PictureControlData = defaultData,
            capability: PictureControlCapability = capability(),
        ) = synchronized(lock) {
            defaultDataByItem[item] = defaultData
            currentDataByItem[item] = currentData
            capabilityByItem[item] = capability
        }

        fun countOpcode(opcode: Int): Int = commands.count { it.first == opcode }

        fun pcSetWrites(): List<WriteRecord> =
            writes.filter { it.opcode == PictureControlController.OP_SET_DATA }

        private fun encodeDesc(
            spec: PropSpecs.PropSpec,
            current: Long,
            getSet: Boolean,
        ): ByteArray {
            val type = spec.type.mtoCode
            val dts = when (type) {
                0x0001, 0x0002 -> 1
                0x0003, 0x0004 -> 2
                else -> 4
            }
            val enumValues: List<Long> = if (spec.code == PictureControlSpecs.ACTIVE_ITEM.code) {
                activeEnumValues?.map { it.toLong() } ?: emptyList()
            } else {
                emptyList()
            }
            val buffer = ByteBuffer.allocate(2 + 2 + 1 + dts * 2 + 1 + 2 + dts * enumValues.size)
                .order(ByteOrder.LITTLE_ENDIAN)
            buffer.putShort(spec.code.toShort())
            buffer.putShort(type.toShort())
            buffer.put(if (getSet) 1 else 0)
            fun putValue(v: Long) {
                when (type) {
                    0x0001, 0x0002 -> buffer.put(v.toByte())
                    0x0003, 0x0004 -> buffer.putShort(v.toShort())
                    else -> buffer.putInt(v.toInt())
                }
            }
            putValue(current)
            putValue(current)
            buffer.put(2) // FormFlag = Enumeration
            buffer.putShort(enumValues.size.toShort())
            enumValues.forEach { putValue(it) }
            return buffer.array()
        }

        private fun encodeCapability(cap: PictureControlCapability): ByteArray {
            val out = ByteArray(28)
            CAPABILITY_FIELDS.forEachIndexed { index, field ->
                out[index] = (cap.flags[field] ?: 0).toByte()
            }
            out[12] = cap.defaultQuickSharpLevel.toByte()
            return out
        }

        private fun listPayload(elements: List<ByteArray>): ByteArray {
            val buffer = ByteBuffer.allocate(4 + elements.sumOf { it.size })
                .order(ByteOrder.LITTLE_ENDIAN)
            buffer.putInt(elements.size)
            elements.forEach { buffer.put(it) }
            return buffer.array()
        }

        private fun dataListElement(
            item: Int,
            defaultData: PictureControlData,
            currentData: PictureControlData,
        ): ByteArray {
            val defaultBytes = PictureControlCodec.encodeData(defaultData)
            val currentBytes = PictureControlCodec.encodeData(currentData)
            val size = 4 + defaultBytes.size + currentBytes.size
            return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(size.toShort())
                .putShort(item.toShort())
                .put(defaultBytes)
                .put(currentBytes)
                .array()
        }

        private fun capabilityElement(item: Int, capability: PictureControlCapability): ByteArray {
            val capBytes = encodeCapability(capability)
            return ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(32)
                .putShort(item.toShort())
                .put(capBytes)
                .array()
        }

        private fun buildDataList(): ByteArray = synchronized(lock) {
            val elements = defaultDataByItem.keys.filter { it !in hideFromDataList }.map { item ->
                dataListElement(
                    item,
                    defaultDataByItem.getValue(item),
                    currentDataByItem[item] ?: defaultDataByItem.getValue(item),
                )
            }
            listPayload(elements)
        }

        private fun buildCapabilityList(): ByteArray = synchronized(lock) {
            val elements = capabilityByItem.map { (item, cap) ->
                capabilityElement(item, cap)
            }
            listPayload(elements)
        }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += opcode to params
            if (opcode == blockAtOpcode) blockGate?.await()
            return when (opcode) {
                NkOps.GetDevicePropDesc -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code == PictureControlSpecs.ACTIVE_ITEM.code) {
                        if (!pcSupported || failActiveDesc) {
                            return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                        }
                        return CommandResponse(
                            NkOps.OK,
                            0,
                            0,
                            encodeDesc(
                                PictureControlSpecs.ACTIVE_ITEM,
                                activeItem.toLong(),
                                getSet = !activeReadOnly,
                            ),
                        )
                    }
                    val spec = specs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(
                        NkOps.OK,
                        0,
                        0,
                        encodeDesc(spec, current, getSet = true),
                    )
                }
                NkOps.GetDevicePropValue -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code == PictureControlSpecs.ACTIVE_ITEM.code) {
                        if (!pcSupported) {
                            return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                        }
                        return CommandResponse(
                            NkOps.OK,
                            0,
                            0,
                            DevicePropValueCodec.encode(
                                DevicePropValueCodec.TYPE_UINT16,
                                activeItem.toLong(),
                            ),
                        )
                    }
                    val spec = specs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val current = synchronized(lock) { values[code] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(
                        NkOps.OK,
                        0,
                        0,
                        DevicePropValueCodec.encode(spec.type.mtoCode, current),
                    )
                }
                PictureControlController.OP_GET_DATA_LIST -> {
                    if (!pcSupported || failDataList) {
                        return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    CommandResponse(NkOps.OK, 0, 0, buildDataList())
                }
                PictureControlController.OP_GET_DATA -> {
                    if (!pcSupported || failData) {
                        return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    val item = params.getOrNull(0)
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val wantDefault = (params.getOrNull(1) ?: 0) != 0
                    val data = synchronized(lock) {
                        if (wantDefault) defaultDataByItem[item] else currentDataByItem[item]
                    } ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(NkOps.OK, 0, 0, PictureControlCodec.encodeData(data))
                }
                PictureControlController.OP_GET_CAPABILITY -> {
                    if (!pcSupported || failCapability) {
                        return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    val item = params.getOrNull(0)
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val cap = synchronized(lock) { capabilityByItem[item] }
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    CommandResponse(NkOps.OK, 0, 0, encodeCapability(cap))
                }
                PictureControlController.OP_GET_CAPABILITY_LIST -> {
                    if (!pcSupported || failCapabilityList) {
                        return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    CommandResponse(NkOps.OK, 0, 0, buildCapabilityList())
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            writes += WriteRecord(opcode, params, data.copyOf())
            return when (opcode) {
                NkOps.SetDevicePropValue -> {
                    val code = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    if (code == PictureControlSpecs.ACTIVE_ITEM.code) {
                        if (rejectActiveWrite) {
                            return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                        }
                        if (!pcSupported) {
                            return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                        }
                        activeItem = DevicePropValueCodec.decodeUInt16(data)
                        return CommandResponse(NkOps.OK, 0, 0)
                    }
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
                    return CommandResponse(NkOps.OK, 0, 0)
                }
                PictureControlController.OP_SET_DATA -> {
                    if (blockPcWritesForever) delay(Long.MAX_VALUE)
                    if (rejectPcWrites) {
                        return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                    }
                    if (!pcSupported) {
                        return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    }
                    val item = params.firstOrNull()
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    val parsed = PictureControlCodec.parseData(data)
                        ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    synchronized(lock) { currentDataByItem[item] = parsed }
                    return CommandResponse(NkOps.OK, 0, 0)
                }
                else -> return CommandResponse(NkOps.OK, 0, 0)
            }
        }

        companion object {
            private val CAPABILITY_FIELDS = listOf(
                PictureControlField.APPLY_LEVEL,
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

            fun capability(value: Int = 0x81): PictureControlCapability =
                PictureControlCapability(
                    flags = CAPABILITY_FIELDS.associateWith { value },
                    defaultQuickSharpLevel = -128,
                )
        }
    }

    private fun sampleData(
        base: Int = 1,
        contrast: Int = 0,
        brightness: Int = 2,
        saturation: Int = 6,
        registrationName: String = "STD",
    ) = PictureControlData(
        base = base,
        registrationName = registrationName,
        applyLevel = 0,
        quickSharpFlag = 1,
        quickSharp = -128,
        sharpening = 3,
        middleRangeSharpening = -4,
        clarity = 5,
        contrast = contrast,
        brightness = brightness,
        saturation = saturation,
        hue = -3,
        filterEffects = 1,
        toning = 2,
        toningDensity = 10,
    )

    private fun seededFake(
        mode: Long = ShootMode.A.raw,
        activeItem: Int = 1,
    ): FakePcSession = FakePcSession().apply {
        seed(mode)
        this.activeItem = activeItem
        seedItem(1, sampleData(base = 1, contrast = 0), sampleData(base = 1, contrast = 2))
        seedItem(2, sampleData(base = 2, contrast = 0), sampleData(base = 2, contrast = 4))
        seedItem(201, sampleData(base = 201, contrast = -2), sampleData(base = 201, contrast = 6))
    }

    @Test
    fun refreshLoadsCatalogDataDefaultCapabilityAndItems() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 2)
        val vm = CameraParamsViewModel { fake }

        vm.refreshNow()

        val pc = vm.state.value.pictureControl
        assertTrue(pc.loaded)
        assertFalse(pc.unsupported)
        assertEquals(2, pc.item)
        assertEquals(sampleData(base = 2, contrast = 4), pc.data)
        assertEquals(sampleData(base = 2, contrast = 0), pc.defaultData)
        assertEquals(FakePcSession.capability(), pc.capability)
        assertEquals(listOf(1, 2, 201), pc.items)
        assertFalse(pc.readOnly)
        assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
        assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_CAPABILITY_LIST))

        // 目录已缓存，后续轮询不重复请求列表。
        vm.refreshNow()
        assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
        assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_CAPABILITY_LIST))
    }

    @Test
    fun selectInAModeWritesActiveItemAndRefreshes() = runTest(dispatcher.scheduler) {
        val fake = seededFake(mode = ShootMode.A.raw, activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(1, vm.state.value.pictureControl.item)

        vm.selectPictureControl(2)
        advanceUntilIdle()

        assertEquals(2, fake.activeItem)
        val activeWrite = fake.writes.last { it.params == listOf(PictureControlSpecs.ACTIVE_ITEM.code) }
        assertEquals(NkOps.SetDevicePropValue, activeWrite.opcode)
        assertEquals(2, DevicePropValueCodec.decodeUInt16(activeWrite.data))
        val pc = vm.state.value.pictureControl
        assertEquals(2, pc.item)
        assertEquals(sampleData(base = 2, contrast = 4), pc.data)
        assertEquals(sampleData(base = 2, contrast = 0), pc.defaultData)
        assertEquals(FakePcSession.capability(), pc.capability)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)

        // 选中项已相同，忽略重复写入。
        val writesBefore = fake.writes.size
        vm.selectPictureControl(2)
        advanceUntilIdle()
        assertEquals(writesBefore, fake.writes.size)
    }

    @Test
    fun sceneModeLocksSelectUpdateAndReset() = runTest(dispatcher.scheduler) {
        val fake = seededFake(mode = 0x8018L, activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        assertEquals(ShootMode.SCENE, vm.state.value.effectiveMode)
        val writesBefore = fake.writes.size

        vm.selectPictureControl(2)
        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        vm.resetPictureControl()
        advanceUntilIdle()

        assertEquals(writesBefore, fake.writes.size)
        assertEquals(1, fake.activeItem)
        assertEquals(2, vm.state.value.pictureControl.data?.contrast)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test
    fun updateFieldWrites90CdAndRefreshesNewValue() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val original = vm.state.value.pictureControl.data!!

        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        advanceUntilIdle()

        val write = fake.pcSetWrites().single()
        assertEquals(PictureControlController.OP_SET_DATA, write.opcode)
        assertEquals(listOf(1, 1, 0), write.params)
        val sent = PictureControlCodec.parseData(write.data)!!
        assertEquals(4, sent.contrast)
        assertEquals(original.copy(contrast = 4), sent)

        val pc = vm.state.value.pictureControl
        assertEquals(4, pc.data?.contrast)
        assertEquals(original.brightness, pc.data?.brightness)
        assertEquals(original.saturation, pc.data?.saturation)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test
    fun resetSendsDefaultData() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val defaultData = vm.state.value.pictureControl.defaultData!!

        vm.resetPictureControl()
        advanceUntilIdle()

        val write = fake.pcSetWrites().single()
        assertEquals(PictureControlController.OP_SET_DATA, write.opcode)
        assertEquals(listOf(1, 1, 0), write.params)
        assertEquals(defaultData, PictureControlCodec.parseData(write.data))
        assertEquals(defaultData, vm.state.value.pictureControl.data)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test
    fun rejectedPcWriteShowsErrorResetsBusyAndAllowsRetry() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()
        val before = vm.state.value.pictureControl.data

        fake.rejectPcWrites = true
        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        runCurrent()

        var state = vm.state.value
        assertEquals("设置失败：相机拒绝了该优化校准参数", state.error)
        assertFalse(state.busy)
        assertEquals(before, state.pictureControl.data)

        // 失败后仍可再次操作。
        fake.rejectPcWrites = false
        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        runCurrent()
        state = vm.state.value
        assertEquals(4, state.pictureControl.data?.contrast)
        assertFalse(state.busy)
        assertNull(state.error)
    }

    @Test
    fun rejectedSelectShowsSelectErrorAndResetsBusy() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        fake.rejectActiveWrite = true
        vm.selectPictureControl(2)
        runCurrent()

        val state = vm.state.value
        assertEquals(
            "设置失败：相机拒绝了该优化校准（可能当前模式不允许）",
            state.error,
        )
        assertFalse(state.busy)
        assertEquals(1, state.pictureControl.item)
        assertEquals(1, fake.activeItem)
    }

    @Test
    fun pcUnsupportedDoesNotBreakParamsOrSetGlobalError() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        fake.pcSupported = false
        val vm = CameraParamsViewModel { fake }

        // 连续失败达到阈值才判定为“相机不支持”（避免瞬时超时误报）
        repeat(3) { vm.refreshNow() }

        val state = vm.state.value
        assertTrue(state.connected)
        assertTrue(state.loaded)
        assertNull(state.error)
        assertEquals(8, state.items.size)
        assertEquals(ShootMode.A.raw, state.modeRaw)
        assertEquals(400L, state.items[ParamKey.ISO]?.rawValue)
        assertFalse(state.pictureControl.loaded)
        assertTrue(state.pictureControl.unsupported)
    }

    @Test
    fun pcWriteTimeoutResetsBusyAndAllowsNextOperation() = runTest(dispatcher.scheduler) {
        val fake = seededFake(activeItem = 1)
        val vm = CameraParamsViewModel { fake }
        vm.refreshNow()

        fake.blockPcWritesForever = true
        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        runCurrent()
        assertTrue(vm.state.value.busy)

        advanceTimeBy(CameraParamsViewModel.COMMAND_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertTrue(vm.state.value.error!!.contains("超时"))

        fake.blockPcWritesForever = false
        vm.updatePictureControlField(PictureControlField.CONTRAST, 4)
        advanceUntilIdle()
        assertEquals(4, vm.state.value.pictureControl.data?.contrast)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test
    fun pollingUpdatesItemsAndNamesFromLiveDescValuesAndCurrentRegistrationName() =
        runTest(dispatcher.scheduler) {
            val fake = seededFake(activeItem = 1)
            val vm = CameraParamsViewModel { fake }
            vm.refreshNow()
            assertEquals(listOf(1, 2, 201), vm.state.value.pictureControl.items)

            fake.activeEnumValues = listOf(1, 3, 201)
            fake.seedItem(3, sampleData(base = 3))
            fake.seedItem(
                1,
                sampleData(base = 1),
                sampleData(base = 1, registrationName = "Renamed"),
            )
            vm.refreshNow()
            val pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 201), pc.items)
            assertFalse(pc.items.contains(2))
            assertEquals("Renamed", pc.names[1])
        }

    @Test
    fun refreshPictureControlCatalogForcesCameraQueryUsesDescValuesAndNames() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3, 201, 209)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(
                    201,
                    sampleData(base = 201, registrationName = "MyLook"),
                    sampleData(base = 201, registrationName = "MyLook"),
                )
                seedItem(209, sampleData(base = 209, registrationName = "MyCustom"))
            }
            val vm = CameraParamsViewModel { fake }
            vm.refreshNow()
            assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
            assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_CAPABILITY_LIST))

            vm.refreshPictureControlCatalog()
            assertTrue(vm.state.value.pictureControl.querying)
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertFalse(pc.querying)
            assertTrue(pc.loaded)
            assertFalse(pc.unsupported)
            // 即使目录已缓存，也必须实时重新请求 0x9443/0x9444。
            assertEquals(2, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
            assertEquals(2, fake.countOpcode(PictureControlController.OP_GET_CAPABILITY_LIST))
            assertEquals(listOf(1, 3, 201, 209), pc.items)
            assertFalse(pc.items.contains(2))
            assertFalse(pc.items.contains(101))
            assertEquals("MyLook", pc.names[201])
            assertEquals("MyCustom", pc.names[209])
            // 自定义/云创注册名不受界面语言过滤，中文/英文模式均显示相机实际命名。
            assertEquals("MyLook", PictureControlFormat.itemName(201, customName = pc.names[201]))
            assertEquals("MyLook", PictureControlFormat.itemName(201, english = true, customName = pc.names[201]))
        }

    @Test
    fun refreshPictureControlCatalogQueryingStaysTrueWhileBlockedAndResetsAfterFailure() =
        runTest(dispatcher.scheduler) {
            val fake = seededFake(activeItem = 1)
            val vm = CameraParamsViewModel { fake }
            vm.refreshNow()
            val before = vm.state.value.pictureControl

            val gate = CompletableDeferred<Unit>()
            fake.blockAtOpcode = PictureControlController.OP_GET_DATA_LIST
            fake.blockGate = gate
            vm.refreshPictureControlCatalog()
            assertTrue(vm.state.value.pictureControl.querying)
            runCurrent()
            assertTrue(vm.state.value.pictureControl.querying)
            gate.complete(Unit)
            fake.blockAtOpcode = null
            advanceUntilIdle()
            assertFalse(vm.state.value.pictureControl.querying)

            // 查询失败：保留上次数据，不误报 unsupported，querying 复位。
            fake.pcSupported = false
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            val after = vm.state.value.pictureControl
            assertFalse(after.querying)
            assertFalse(after.unsupported)
            assertTrue(after.loaded)
            assertEquals(before.item, after.item)
            assertEquals(before.data, after.data)
            assertEquals(before.items, after.items)
            assertEquals(before.names, after.names)
        }

    @Test
    fun refreshPictureControlCatalogItemsFallbackToDataListWhenDescValuesEmpty() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = emptyList()
                seedItem(1, sampleData(base = 1))
                seedItem(4, sampleData(base = 4))
                seedItem(201, sampleData(base = 201))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertFalse(pc.querying)
            assertEquals(listOf(1, 4, 201), pc.items)
            assertEquals(1, pc.item)
        }

    @Test
    fun refreshPictureControlCatalogUsesOnlyCurrentItemWhenDescAndDataListFail() =
        runTest(dispatcher.scheduler) {
            val fake = seededFake(activeItem = 1)
            fake.failActiveDesc = true
            fake.failDataList = true
            fake.activeEnumValues = null
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertFalse(pc.querying)
            assertEquals(1, pc.item)
            assertEquals(listOf(1), pc.items)
            assertFalse(pc.unsupported)
        }

    @Test
    fun refreshPictureControlCatalogAppendsCurrentItemWhenNotInList() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 201
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(
                    201,
                    sampleData(base = 201, registrationName = "MyLook"),
                    sampleData(base = 201, registrationName = "MyLook"),
                )
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(201, pc.item)
            assertTrue(pc.items.containsAll(listOf(1, 3, 201)))
            assertEquals("MyLook", pc.names[201])
        }

    @Test
    fun refreshPictureControlCatalogFetchesRegistrationNameForDescItemsMissingFromDataList() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 201)
                hideFromDataList = setOf(201)
                seedItem(1, sampleData(base = 1))
                seedItem(
                    201,
                    sampleData(base = 201, registrationName = "MyLook"),
                    sampleData(base = 201, registrationName = "MyLook"),
                )
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 201), pc.items)
            assertEquals("MyLook", pc.names[201])
        }

    @Test
    fun refreshPictureControlCatalogMergesCloudExtrasFromDataListAndPollingRetainsThem() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
                seedItem(302, sampleData(base = 302, registrationName = "Nostalgic Film"))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            var pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 301, 302), pc.items)
            assertEquals("Golden Hour", pc.names[301])
            assertEquals("Nostalgic Film", pc.names[302])
            assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))

            // 后续轮询不再请求 0x9443，但 desc.values 不含的云创项仍必须保留。
            vm.refreshNow()
            pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 301, 302), pc.items)
            assertEquals("Golden Hour", pc.names[301])
            assertEquals("Nostalgic Film", pc.names[302])
            assertEquals(1, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
        }

    @Test
    fun refreshPictureControlCatalogReplacesExtrasWhenCloudItemsAddedOrRemoved() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
                hideFromDataList = setOf(301)
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            assertEquals(listOf(1, 3), vm.state.value.pictureControl.items)

            fake.hideFromDataList = emptySet()
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            var pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 301), pc.items)
            assertEquals("Golden Hour", pc.names[301])

            fake.hideFromDataList = setOf(301)
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3), pc.items)
            assertFalse(pc.items.contains(301))
            assertEquals(3, fake.countOpcode(PictureControlController.OP_GET_DATA_LIST))
        }

    @Test
    fun refreshPictureControlCatalogDataListFailureKeepsOldExtras() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
            }
            val vm = CameraParamsViewModel { fake }
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            assertEquals(listOf(1, 3, 301), vm.state.value.pictureControl.items)

            fake.failDataList = true
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            var pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 301), pc.items)
            assertEquals("Golden Hour", pc.names[301])

            // 恢复成功且云创项被移除后，extras 必须按新列表替换。
            fake.failDataList = false
            fake.hideFromDataList = setOf(301)
            vm.refreshPictureControlCatalog()
            advanceUntilIdle()
            pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3), pc.items)
            assertFalse(pc.items.contains(301))
        }

    @Test
    fun refreshPictureControlCatalogDescEmptyUsesAllDataListItemsIncludingCloudExtras() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = emptyList()
                seedItem(1, sampleData(base = 1))
                seedItem(4, sampleData(base = 4))
                seedItem(201, sampleData(base = 201, registrationName = "MyLook"))
                seedItem(209, sampleData(base = 209, registrationName = "MyCustom"))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
                seedItem(302, sampleData(base = 302, registrationName = "Nostalgic Film"))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 4, 201, 209, 301, 302), pc.items)
            assertEquals("Golden Hour", pc.names[301])
            assertEquals("Nostalgic Film", pc.names[302])
        }

    @Test
    fun refreshPictureControlCatalogIncludesCustomAndCloudExtraNumbersFromDataList() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(209, sampleData(base = 209, registrationName = "MyCustom"))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
                seedItem(302, sampleData(base = 302, registrationName = "Nostalgic Film"))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 209, 301, 302), pc.items)
            assertEquals("MyCustom", pc.names[209])
            assertEquals("Golden Hour", pc.names[301])
            assertEquals("Nostalgic Film", pc.names[302])
        }

    @Test
    fun refreshPictureControlCatalogKeepsCurrentCloudItemEvenWhenMissingFromDescAndDataList() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 301
                activeEnumValues = listOf(1, 3)
                hideFromDataList = setOf(301)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(301, sampleData(base = 301, registrationName = "Golden Hour"))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(301, pc.item)
            assertEquals(listOf(1, 3, 301), pc.items)
            assertEquals("Golden Hour", pc.names[301])
        }

    @Test
    fun refreshPictureControlCatalogSkipsEmptyRegistrationNameForExtraItems() =
        runTest(dispatcher.scheduler) {
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                activeEnumValues = listOf(1, 3)
                seedItem(1, sampleData(base = 1))
                seedItem(3, sampleData(base = 3))
                seedItem(301, sampleData(base = 301, registrationName = ""))
            }
            val vm = CameraParamsViewModel { fake }

            vm.refreshPictureControlCatalog()
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(listOf(1, 3, 301), pc.items)
            assertFalse(pc.names.containsKey(301))
            assertEquals(
                "优化校准 301",
                PictureControlFormat.itemName(301, english = false, customName = pc.names[301]),
            )
        }

    @Test
    fun selectPictureControlForcesRequeryOfNewItemDataDefaultAndCapability() =
        runTest(dispatcher.scheduler) {
            val oldCap2 = FakePcSession.capability(0x81)
            val newCap2 = PictureControlCapability(
                flags = PictureControlField.entries
                    .filter { it != PictureControlField.QUICK_SHARP_FLAG }
                    .associateWith { 0 }
                    .toMutableMap()
                    .apply {
                        put(PictureControlField.APPLY_LEVEL, 0x80)
                        put(PictureControlField.SHARPENING, 0x01)
                    },
                defaultQuickSharpLevel = 2,
            )
            val fake = FakePcSession().apply {
                seed()
                activeItem = 1
                seedItem(1, sampleData(base = 1), sampleData(base = 1, contrast = 2))
                seedItem(
                    2,
                    sampleData(base = 2, contrast = 0),
                    sampleData(base = 2, contrast = 4),
                    oldCap2,
                )
            }
            val vm = CameraParamsViewModel { fake }
            vm.refreshNow()
            assertEquals(oldCap2, vm.state.value.pictureControl.capability)

            // 初始目录缓存后相机端数据/能力发生变化，切换时不得继续显示旧缓存。
            val newDefault2 = sampleData(base = 2, contrast = 8, brightness = 4)
            val newCurrent2 = sampleData(base = 2, contrast = 12, brightness = 6)
            fake.seedItem(2, newDefault2, newCurrent2, newCap2)

            vm.selectPictureControl(2)
            advanceUntilIdle()

            val pc = vm.state.value.pictureControl
            assertEquals(2, pc.item)
            assertEquals(newCurrent2, pc.data)
            assertEquals(newDefault2, pc.defaultData)
            assertEquals(newCap2, pc.capability)
            assertTrue(
                fake.commands.count {
                    it.first == PictureControlController.OP_GET_CAPABILITY && it.second.firstOrNull() == 2
                } >= 1,
            )
            assertTrue(
                fake.commands.count {
                    it.first == PictureControlController.OP_GET_DATA &&
                        it.second.getOrNull(0) == 2 &&
                        it.second.getOrNull(1) == 1
                } >= 1,
            )
            assertFalse(pc.querying)
            assertFalse(vm.state.value.busy)
            assertNull(vm.state.value.error)
        }
}
