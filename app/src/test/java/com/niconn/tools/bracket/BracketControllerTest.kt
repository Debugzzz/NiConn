package com.niconn.tools.bracket

import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropSpecs
import com.niconn.service.PropType
import com.niconn.tools.bulb.BulbFormat
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BracketControllerTest {
    private var previousEnglish = false

    @Before
    fun setUp() {
        previousEnglish = AppLanguage.isEnglish.value
        AppLanguage.isEnglish.value = false
    }

    @After
    fun tearDown() {
        AppLanguage.isEnglish.value = previousEnglish
    }

    private class FakeBracketSession : PtpIpSession() {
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
        private val initiateQueue = ArrayDeque<Int>()
        private val deviceReadyQueue = ArrayDeque<Int>()

        val failReadCodes = mutableSetOf<Int>()
        val throwReadCodes = mutableSetOf<Int>()
        val runtimeReadThrowCodes = mutableSetOf<Int>()
        val failWriteCodes = mutableSetOf<Int>()
        val throwWriteCodes = mutableSetOf<Int>()
        val failWriteAfterFirstCodes = mutableSetOf<Int>()
        private val writeSuccessCounts = HashMap<Int, Int>()

        @Volatile var enableReadOverride: Long? = null
        @Volatile var defaultDeviceReadyCode: Int = NkOps.OK
        @Volatile var initiateThrow: Exception? = null
        @Volatile var deviceReadyThrow: Exception? = null

        @Volatile var silentMode: Int = 0
        @Volatile var silentModeReadCode: Int = NkOps.OK
        @Volatile var silentModeWriteCode: Int = NkOps.OK
        @Volatile var silentModeReadThrow: Exception? = null
        @Volatile var silentModeWriteThrow: Exception? = null
        @Volatile var silentModeReadDataOverride: ByteArray? = null

        fun set(code: Int, value: Long) {
            synchronized(lock) { values[code] = value }
        }

        fun value(code: Int): Long? = synchronized(lock) { values[code] }

        fun enqueueInitiates(vararg codes: Int) {
            synchronized(lock) { codes.forEach { initiateQueue.addLast(it) } }
        }

        fun enqueueDeviceReady(vararg codes: Int) {
            synchronized(lock) { codes.forEach { deviceReadyQueue.addLast(it) } }
        }

        fun count(opcode: Int): Int = commands.count { it.opcode == opcode }

        fun paramsFor(opcode: Int): List<List<Int>> =
            commands.filter { it.opcode == opcode }.map { it.params }

        fun writes(): List<Pair<Int, Long>> =
            commands.filter { it.opcode == NkOps.SetDevicePropValue }.map { rec ->
                val code = rec.params.first()
                val spec = specs[code] ?: error("unknown prop 0x${code.toString(16)}")
                code to decodeValue(spec.type, rec.data)
            }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += Recorded(opcode, params)
            return when (opcode) {
                NkOps.GetDevicePropValue -> {
                    val code = params.first()
                    if (code in runtimeReadThrowCodes) throw IllegalStateException("read boom")
                    if (code in throwReadCodes) throw IOException("read failed")
                    if (code in failReadCodes) return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
                    val spec = specs[code]
                        ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                    val override = enableReadOverride
                    val value = if (code == PropSpecs.ENABLE_BRACKETING.code && override != null) {
                        override
                    } else {
                        synchronized(lock) { values[code] }
                            ?: return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                    }
                    val data = DevicePropValueCodec.encode(spec.type.mtoCode, value)
                    CommandResponse(NkOps.OK, 0, 0, data)
                }
                NkOps.GetDevicePropValueEx -> {
                    silentModeReadThrow?.let { throw it }
                    if (silentModeReadCode != NkOps.OK) {
                        CommandResponse(silentModeReadCode, 0, 0)
                    } else {
                        val data = silentModeReadDataOverride ?: byteArrayOf(silentMode.toByte())
                        CommandResponse(NkOps.OK, 0, 0, data)
                    }
                }
                NkOps.InitiateCaptureRecInMedia -> {
                    initiateThrow?.let { throw it }
                    val code = synchronized(lock) {
                        if (initiateQueue.isNotEmpty()) initiateQueue.removeFirst() else NkOps.OK
                    }
                    CommandResponse(code, 0, 0)
                }
                NkOps.DeviceReady -> {
                    deviceReadyThrow?.let { throw it }
                    val code = synchronized(lock) {
                        if (deviceReadyQueue.isNotEmpty()) {
                            deviceReadyQueue.removeFirst()
                        } else {
                            defaultDeviceReadyCode
                        }
                    }
                    CommandResponse(code, 0, 0)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            commands += Recorded(opcode, params, data.copyOf())
            if (opcode == NkOps.SetDevicePropValueEx) {
                silentModeWriteThrow?.let { throw it }
                if (silentModeWriteCode != NkOps.OK) {
                    return CommandResponse(silentModeWriteCode, 0, 0)
                }
                if (params.isEmpty()) return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
                if (data.isNotEmpty()) silentMode = data[0].toInt() and 0xFF
                return CommandResponse(NkOps.OK, 0, 0)
            }
            if (opcode != NkOps.SetDevicePropValue) return CommandResponse(NkOps.OK, 0, 0)
            if (params.isEmpty()) return CommandResponse(NkOps.GENERAL_ERROR, 0, 0)
            val code = params.first()
            if (code in throwWriteCodes) throw IOException("write failed")
            if (code in failWriteCodes) return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
            val spec = specs[code] ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
            val value = decodeValue(spec.type, data)
            if (code in failWriteAfterFirstCodes) {
                val successes = synchronized(lock) { writeSuccessCounts[code] ?: 0 }
                if (successes >= 1) return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
            }
            if (!writableUnderCurrentType(code)) {
                return CommandResponse(NkOps.ACCESS_DENIED, 0, 0)
            }
            synchronized(lock) {
                values[code] = value
                writeSuccessCounts[code] = (writeSuccessCounts[code] ?: 0) + 1
            }
            return CommandResponse(NkOps.OK, 0, 0)
        }

        /** 规范要求：Pattern/Step 仅在对应 BracketingType 下可写，否则返回 ACCESS_DENIED。 */
        private fun writableUnderCurrentType(code: Int): Boolean {
            val currentType = synchronized(lock) { values[PropSpecs.BRACKETING_TYPE.code] }
            return when (code) {
                PropSpecs.AE_BRACKETING_STEP.code,
                PropSpecs.AE_BRACKETING_PATTERN.code ->
                    currentType == 0L || currentType == 1L || currentType == 2L
                PropSpecs.WB_BRACKETING_STEP.code,
                PropSpecs.WB_BRACKETING_PATTERN.code -> currentType == 3L
                PropSpecs.ADL_BRACKETING_STEP.code,
                PropSpecs.ADL_BRACKETING_PATTERN.code -> currentType == 4L
                else -> true
            }
        }

        private fun decodeValue(type: PropType, data: ByteArray): Long = when (type) {
            PropType.INT8 -> DevicePropValueCodec.decodeInt8(data)
            PropType.UINT8 -> DevicePropValueCodec.decodeUInt8(data).toLong()
            PropType.UINT16 -> DevicePropValueCodec.decodeUInt16(data).toLong()
            PropType.INT16 -> DevicePropValueCodec.decodeInt16(data).toLong()
            PropType.INT32 -> DevicePropValueCodec.decodeInt32(data).toLong()
            PropType.UINT32 -> DevicePropValueCodec.decodeUInt32(data)
            PropType.STR -> 0L
        }
    }

    private class FakeClock(var now: Long = 0L) {
        val sleeps = mutableListOf<Long>()
        val sleeper: suspend (Long) -> Unit = { ms ->
            sleeps += ms
            now += ms
        }
        val clock: () -> Long = { now }
    }

    private fun controller(
        session: FakeBracketSession,
        clock: FakeClock = FakeClock(),
        pollMs: Long = 10L,
        timeoutMs: Long = 1_000L,
    ): BracketController = BracketController(
        session = session,
        deviceReadyPollMs = pollMs,
        captureReadyTimeoutMs = timeoutMs,
        sleeper = clock.sleeper,
        clock = clock.clock,
    )

    private fun seedStatusValues(session: FakeBracketSession) {
        session.set(PropSpecs.EXPOSURE_MODE.code, 1L)
        session.set(PropSpecs.HDR_MODE.code, 0L)
        session.set(PropSpecs.EXPOSURE_EV_STEP.code, 2L)
        session.set(PropSpecs.ENABLE_BRACKETING.code, 1L)
        session.set(PropSpecs.BRACKETING_TYPE.code, 1L)
        session.set(PropSpecs.AE_BRACKETING_PATTERN.code, 0x0405L)
        session.set(PropSpecs.AE_BRACKETING_STEP.code, 6L)
        session.set(PropSpecs.BRACKETING_ORDER.code, 1L)
        session.set(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR.code, 2L)
        session.set(PropSpecs.AE_BRACKETING_COUNT.code, 3L)
        session.set(PropSpecs.WB_BRACKETING_PATTERN.code, 0x0403L)
        session.set(PropSpecs.WB_BRACKETING_STEP.code, 2L)
        session.set(PropSpecs.ADL_BRACKETING_PATTERN.code, 3L)
        session.set(PropSpecs.ADL_BRACKETING_STEP.code, 0xFFFFL)
    }

    @Test
    fun `readStatus reads all fields and tolerates partial failures`() = runBlocking {
        val fake = FakeBracketSession()
        seedStatusValues(fake)
        val status = controller(fake).readStatus()!!
        assertEquals(1L, status.exposureMode)
        assertEquals(0L, status.hdrMode)
        assertEquals(2L, status.exposureEvStep)
        assertEquals(1L, status.enableBracketing)
        assertEquals(1L, status.bracketingType)
        assertEquals(0x0405L, status.aePattern)
        assertEquals(6L, status.aeStep)
        assertEquals(1L, status.aeOrder)
        assertEquals(2L, status.selectChangeFactor)
        assertEquals(3L, status.aeNextIndex)
        assertEquals(0x0403L, status.wbPattern)
        assertEquals(2L, status.wbStep)
        assertEquals(3L, status.adlPattern)
        assertEquals(0xFFFFL, status.adlStep)
        assertTrue(status.connected)
        assertTrue(status.active)

        fake.failReadCodes += PropSpecs.HDR_MODE.code
        fake.runtimeReadThrowCodes += PropSpecs.AE_BRACKETING_PATTERN.code
        fake.set(PropSpecs.ENABLE_BRACKETING.code, 0L)
        val partial = controller(fake).readStatus()!!
        assertNull(partial.hdrMode)
        assertNull(partial.aePattern)
        assertEquals(1L, partial.exposureMode)
        assertEquals(0L, partial.enableBracketing)
        assertTrue(partial.connected)
        assertFalse(partial.active)
    }

    @Test
    fun `readStatus reads user mode only for u modes`() = runBlocking {
        listOf(
            BulbFormat.MODE_U1 to 21L,
            BulbFormat.MODE_U2 to 19L,
            BulbFormat.MODE_U3 to 22L,
        ).forEach { (mode, userModeRaw) ->
            val fake = FakeBracketSession()
            seedStatusValues(fake)
            fake.set(PropSpecs.EXPOSURE_MODE.code, mode)
            fake.set(PropSpecs.USER_MODE.code, userModeRaw)
            val status = controller(fake).readStatus()!!
            assertEquals(mode, status.exposureMode)
            assertEquals(userModeRaw, status.userMode)
            assertTrue(status.connected)
            assertTrue(
                fake.paramsFor(NkOps.GetDevicePropValue)
                    .any { it == listOf(PropSpecs.USER_MODE.code) },
            )
        }

        val failedUserFake = FakeBracketSession()
        seedStatusValues(failedUserFake)
        failedUserFake.set(PropSpecs.EXPOSURE_MODE.code, BulbFormat.MODE_U1)
        failedUserFake.set(PropSpecs.USER_MODE.code, 21L)
        failedUserFake.failReadCodes += PropSpecs.USER_MODE.code
        val failedUser = controller(failedUserFake).readStatus()!!
        assertEquals(BulbFormat.MODE_U1, failedUser.exposureMode)
        assertNull(failedUser.userMode)

        val nonUFake = FakeBracketSession()
        seedStatusValues(nonUFake)
        nonUFake.set(PropSpecs.USER_MODE.code, 22L)
        val nonU = controller(nonUFake).readStatus()!!
        assertEquals(1L, nonU.exposureMode)
        assertNull(nonU.userMode)
        assertFalse(
            nonUFake.paramsFor(NkOps.GetDevicePropValue)
                .any { it == listOf(PropSpecs.USER_MODE.code) },
        )

        val ioFake = FakeBracketSession()
        seedStatusValues(ioFake)
        ioFake.set(PropSpecs.EXPOSURE_MODE.code, BulbFormat.MODE_U1)
        ioFake.set(PropSpecs.USER_MODE.code, 21L)
        ioFake.throwReadCodes += PropSpecs.USER_MODE.code
        assertNull(controller(ioFake).readStatus())
        assertEquals(
            listOf(PropSpecs.EXPOSURE_MODE.code, PropSpecs.USER_MODE.code),
            ioFake.paramsFor(NkOps.GetDevicePropValue).map { it.first() },
        )
    }

    @Test
    fun `readStatus and readSnapshot abort on io exception`() = runBlocking {
        val statusFake = FakeBracketSession()
        seedStatusValues(statusFake)
        statusFake.throwReadCodes += PropSpecs.HDR_MODE.code
        assertNull(controller(statusFake).readStatus())
        val statusReads = statusFake.paramsFor(NkOps.GetDevicePropValue).map { it.first() }
        assertEquals(
            listOf(PropSpecs.EXPOSURE_MODE.code, PropSpecs.HDR_MODE.code),
            statusReads,
        )

        val snapshotFake = FakeBracketSession()
        seedStatusValues(snapshotFake)
        snapshotFake.throwReadCodes += PropSpecs.BRACKETING_TYPE.code
        assertNull(controller(snapshotFake).readSnapshot())
        val snapshotReads = snapshotFake.paramsFor(NkOps.GetDevicePropValue).map { it.first() }
        assertEquals(
            listOf(PropSpecs.ENABLE_BRACKETING.code, PropSpecs.BRACKETING_TYPE.code),
            snapshotReads,
        )
    }

    @Test
    fun `readStatus returns null when no key property readable`() = runBlocking {
        val fake = FakeBracketSession()
        fake.set(PropSpecs.BRACKETING_TYPE.code, 1L)
        assertNull(controller(fake).readStatus())
    }

    @Test
    fun `readSnapshot returns snapshot or null`() = runBlocking {
        val fake = FakeBracketSession()
        seedStatusValues(fake)
        val snapshot = controller(fake).readSnapshot()!!
        assertEquals(1L, snapshot.enableBracketing)
        assertEquals(1L, snapshot.bracketingType)
        assertEquals(0x0405L, snapshot.aePattern)
        assertEquals(6L, snapshot.aeStep)
        assertEquals(1L, snapshot.bracketingOrder)
        assertEquals(2L, snapshot.selectChangeFactor)
        assertEquals(0x0403L, snapshot.wbPattern)
        assertEquals(2L, snapshot.wbStep)
        assertEquals(3L, snapshot.adlPattern)
        assertEquals(0xFFFFL, snapshot.adlStep)
        assertTrue(snapshot.hasAny)

        assertNull(controller(FakeBracketSession()).readSnapshot())
    }

    @Test
    fun `apply writes ae bracketing in order and verifies enable`() = runBlocking {
        val fake = FakeBracketSession()
        controller(fake).apply(
            BracketDraft(
                type = BracketType.AE,
                aeCount = 5,
                aeStepEv = 1.0,
                aeOrder = 1,
                aeFactor = 2,
            ),
        )
        val writes = fake.writes()
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code,
                PropSpecs.BRACKETING_TYPE.code,
                PropSpecs.AE_BRACKETING_STEP.code,
                PropSpecs.AE_BRACKETING_PATTERN.code,
                PropSpecs.BRACKETING_ORDER.code,
                PropSpecs.SELECT_BRACKET_CHANGE_FACTOR.code,
                PropSpecs.ENABLE_BRACKETING.code,
            ),
            writes.map { it.first },
        )
        assertEquals(
            listOf(0L, 1L, 6L, 0x0405L, 1L, 2L, 1L),
            writes.map { it.second },
        )
        assertEquals(1L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertEquals(NkOps.GetDevicePropValue, fake.commands.last().opcode)
        assertEquals(
            listOf(PropSpecs.ENABLE_BRACKETING.code),
            fake.commands.last().params,
        )
    }

    @Test
    fun `apply writes wb and adl values`() = runBlocking {
        val wbFake = FakeBracketSession()
        controller(wbFake).apply(BracketDraft(type = BracketType.WB, wbCount = 5, wbStep = 2))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code,
                PropSpecs.BRACKETING_TYPE.code,
                PropSpecs.WB_BRACKETING_STEP.code,
                PropSpecs.WB_BRACKETING_PATTERN.code,
                PropSpecs.ENABLE_BRACKETING.code,
            ),
            wbFake.writes().map { it.first },
        )
        assertEquals(
            listOf(0L, 3L, 2L, 0x0405L, 1L),
            wbFake.writes().map { it.second },
        )

        val adlFake = FakeBracketSession()
        controller(adlFake).apply(BracketDraft(type = BracketType.ADL, adlShots = 3, adlStep = -1))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code,
                PropSpecs.BRACKETING_TYPE.code,
                PropSpecs.ADL_BRACKETING_STEP.code,
                PropSpecs.ADL_BRACKETING_PATTERN.code,
                PropSpecs.ENABLE_BRACKETING.code,
            ),
            adlFake.writes().map { it.first },
        )
        assertEquals(
            listOf(0L, 4L, 0xFFFFL, 3L, 1L),
            adlFake.writes().map { it.second },
        )
    }

    @Test
    fun `apply throws write exception when a step fails`() = runBlocking {
        val fake = FakeBracketSession()
        fake.failWriteCodes += PropSpecs.AE_BRACKETING_PATTERN.code
        var error: BracketControllerException? = null
        try {
            controller(fake).apply(BracketDraft())
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.WRITE, error!!.stage)
        assertNull(error.responseCode)
        assertEquals(0L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code,
                PropSpecs.BRACKETING_TYPE.code,
                PropSpecs.AE_BRACKETING_STEP.code,
                PropSpecs.AE_BRACKETING_PATTERN.code,
            ),
            fake.writes().map { it.first },
        )
        assertNull(fake.value(PropSpecs.AE_BRACKETING_PATTERN.code))

        val throwFake = FakeBracketSession()
        throwFake.throwWriteCodes += PropSpecs.BRACKETING_TYPE.code
        var thrown: BracketControllerException? = null
        try {
            controller(throwFake).apply(BracketDraft())
        } catch (e: BracketControllerException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertEquals(BracketStage.WRITE, thrown!!.stage)
        assertTrue(thrown.cause is IOException)
    }

    @Test
    fun `apply throws write exception when readback is not enabled`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enableReadOverride = 0L
        var error: BracketControllerException? = null
        try {
            controller(fake).apply(BracketDraft())
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.WRITE, error!!.stage)
    }

    @Test
    fun `captureOnce retries device busy and polls device ready until ok`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enqueueInitiates(NkOps.DEVICE_BUSY, NkOps.DEVICE_BUSY, NkOps.OK)
        fake.enqueueDeviceReady(0xA200, 0xA201, 0xA207, NkOps.OK)
        val clock = FakeClock()
        controller(fake, clock).captureOnce()

        assertEquals(3, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(4, fake.count(NkOps.DeviceReady))
        assertTrue(fake.paramsFor(NkOps.InitiateCaptureRecInMedia).all { it == listOf(-1, 0) })
        assertEquals(listOf(10L, 10L, 10L, 10L, 10L), clock.sleeps)
    }

    @Test
    fun `captureOnce gives up after five busy retries`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enqueueInitiates(
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
        )
        var error: BracketControllerException? = null
        try {
            controller(fake).captureOnce()
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.CAPTURE, error!!.stage)
        assertEquals(NkOps.DEVICE_BUSY, error.responseCode)
        assertEquals(6, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(0, fake.count(NkOps.DeviceReady))
    }

    @Test
    fun `captureOnce throws on rejected capture`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enqueueInitiates(NkOps.ACCESS_DENIED)
        var error: BracketControllerException? = null
        try {
            controller(fake).captureOnce()
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.CAPTURE, error!!.stage)
        assertEquals(NkOps.ACCESS_DENIED, error.responseCode)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertTrue(error.message!!.contains("0x200F"))
    }

    @Test
    fun `captureOnce times out while device ready stays busy`() = runBlocking {
        val fake = FakeBracketSession().apply { defaultDeviceReadyCode = NkOps.DEVICE_BUSY }
        val clock = FakeClock()
        var error: BracketControllerException? = null
        try {
            controller(fake, clock, pollMs = 10L, timeoutMs = 50L).captureOnce()
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.CAPTURE, error!!.stage)
        assertNull(error.responseCode)
        assertTrue(error.message!!.contains("超时"))
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertTrue(fake.count(NkOps.DeviceReady) >= 2)
    }

    @Test
    fun `captureOnce throws on device ready error and io failures`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enqueueDeviceReady(NkOps.GENERAL_ERROR)
        var error: BracketControllerException? = null
        try {
            controller(fake).captureOnce()
        } catch (e: BracketControllerException) {
            error = e
        }
        assertNotNull(error)
        assertEquals(BracketStage.CAPTURE, error!!.stage)
        assertEquals(NkOps.GENERAL_ERROR, error.responseCode)

        val ioFake = FakeBracketSession().apply { initiateThrow = IOException("socket closed") }
        var ioError: BracketControllerException? = null
        try {
            controller(ioFake).captureOnce()
        } catch (e: BracketControllerException) {
            ioError = e
        }
        assertNotNull(ioError)
        assertEquals(BracketStage.CAPTURE, ioError!!.stage)
        assertTrue(ioError.cause is IOException)
        assertTrue(ioError.message!!.contains("socket closed"))

        val readyIoFake = FakeBracketSession().apply { deviceReadyThrow = IOException("ready broken") }
        var readyError: BracketControllerException? = null
        try {
            controller(readyIoFake).captureOnce()
        } catch (e: BracketControllerException) {
            readyError = e
        }
        assertNotNull(readyError)
        assertEquals(BracketStage.CAPTURE, readyError!!.stage)
        assertTrue(readyError.cause is IOException)
    }

    @Test
    fun `settleBeforeRestore polls busy codes until ok`() = runBlocking {
        val fake = FakeBracketSession()
        fake.enqueueDeviceReady(NkOps.DEVICE_BUSY, 0xA200, 0xA201, 0xA207, NkOps.OK)
        val clock = FakeClock()
        controller(fake, clock, pollMs = 10L).settleBeforeRestore(timeoutMs = 1_000L)
        assertEquals(5, fake.count(NkOps.DeviceReady))
        assertEquals(listOf(10L, 10L, 10L, 10L), clock.sleeps)
    }

    @Test
    fun `settleBeforeRestore times out bounded without throwing`() = runBlocking {
        val fake = FakeBracketSession().apply { defaultDeviceReadyCode = NkOps.DEVICE_BUSY }
        val clock = FakeClock()
        controller(fake, clock, pollMs = 10L).settleBeforeRestore(timeoutMs = 25L)
        assertEquals(4, fake.count(NkOps.DeviceReady))
        assertEquals(listOf(10L, 10L, 5L), clock.sleeps)
    }

    @Test
    fun `settleBeforeRestore returns on error and io exception`() = runBlocking {
        val errorFake = FakeBracketSession()
        errorFake.enqueueDeviceReady(NkOps.GENERAL_ERROR)
        val errorClock = FakeClock()
        controller(errorFake, errorClock).settleBeforeRestore(timeoutMs = 1_000L)
        assertEquals(1, errorFake.count(NkOps.DeviceReady))
        assertTrue(errorClock.sleeps.isEmpty())

        val ioFake = FakeBracketSession().apply { deviceReadyThrow = IOException("gone") }
        controller(ioFake, FakeClock()).settleBeforeRestore(timeoutMs = 1_000L)
        assertEquals(1, ioFake.count(NkOps.DeviceReady))
    }

    @Test
    fun `restore groups writes by bracketing type and fully restores settings`() = runBlocking {
        val fake = FakeBracketSession()
        val snapshot = BracketSnapshot(
            enableBracketing = 1L,
            bracketingType = 0L, // AE & flash
            aePattern = 0x0405L,
            aeStep = 6L,
            bracketingOrder = 1L,
            selectChangeFactor = 2L,
            wbPattern = 0x0403L,
            wbStep = 1L,
            adlPattern = 3L,
            adlStep = 0xFFFFL,
        )
        assertTrue(controller(fake).restore(snapshot))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code to 0L,
                PropSpecs.BRACKETING_ORDER.code to 1L,
                PropSpecs.SELECT_BRACKET_CHANGE_FACTOR.code to 2L,
                PropSpecs.BRACKETING_TYPE.code to 0L,
                PropSpecs.AE_BRACKETING_STEP.code to 6L,
                PropSpecs.AE_BRACKETING_PATTERN.code to 0x0405L,
                PropSpecs.BRACKETING_TYPE.code to 3L,
                PropSpecs.WB_BRACKETING_STEP.code to 1L,
                PropSpecs.WB_BRACKETING_PATTERN.code to 0x0403L,
                PropSpecs.BRACKETING_TYPE.code to 4L,
                PropSpecs.ADL_BRACKETING_STEP.code to 0xFFFFL,
                PropSpecs.ADL_BRACKETING_PATTERN.code to 3L,
                PropSpecs.BRACKETING_TYPE.code to 0L,
                PropSpecs.ENABLE_BRACKETING.code to 1L,
            ),
            fake.writes(),
        )
        assertEquals(0L, fake.value(PropSpecs.BRACKETING_TYPE.code))
        assertEquals(1L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertEquals(1L, fake.value(PropSpecs.BRACKETING_ORDER.code))
        assertEquals(2L, fake.value(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR.code))
        assertEquals(6L, fake.value(PropSpecs.AE_BRACKETING_STEP.code))
        assertEquals(0x0405L, fake.value(PropSpecs.AE_BRACKETING_PATTERN.code))
        assertEquals(1L, fake.value(PropSpecs.WB_BRACKETING_STEP.code))
        assertEquals(0x0403L, fake.value(PropSpecs.WB_BRACKETING_PATTERN.code))
        assertEquals(0xFFFFL, fake.value(PropSpecs.ADL_BRACKETING_STEP.code))
        assertEquals(3L, fake.value(PropSpecs.ADL_BRACKETING_PATTERN.code))
    }

    @Test
    fun `restore uses temporary ae type when original type is not ae`() = runBlocking {
        val fake = FakeBracketSession()
        val snapshot = BracketSnapshot(
            enableBracketing = 1L,
            bracketingType = 3L,
            aeStep = 6L,
            aePattern = 0x0405L,
            wbStep = 2L,
            wbPattern = 0x0407L,
        )
        assertTrue(controller(fake).restore(snapshot))
        val typeValues = fake.writes()
            .filter { it.first == PropSpecs.BRACKETING_TYPE.code }
            .map { it.second }
        assertEquals(listOf(1L, 3L, 3L), typeValues)
        assertEquals(3L, fake.value(PropSpecs.BRACKETING_TYPE.code))
        assertEquals(1L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertEquals(6L, fake.value(PropSpecs.AE_BRACKETING_STEP.code))
        assertEquals(0x0405L, fake.value(PropSpecs.AE_BRACKETING_PATTERN.code))
        assertEquals(2L, fake.value(PropSpecs.WB_BRACKETING_STEP.code))
        assertEquals(0x0407L, fake.value(PropSpecs.WB_BRACKETING_PATTERN.code))
    }

    @Test
    fun `restore null closes enable and returns false`() = runBlocking {
        val fake = FakeBracketSession()
        fake.set(PropSpecs.ENABLE_BRACKETING.code, 1L)
        assertFalse(controller(fake).restore(null))
        assertEquals(listOf(PropSpecs.ENABLE_BRACKETING.code to 0L), fake.writes())
        assertEquals(0L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
    }

    @Test
    fun `restore keeps enable off when snapshot enable is null`() = runBlocking {
        val partialFake = FakeBracketSession()
        val snapshot = BracketSnapshot(aePattern = 0x0405L, wbStep = 2L)
        assertTrue(controller(partialFake).restore(snapshot))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code to 0L,
                PropSpecs.BRACKETING_TYPE.code to 1L,
                PropSpecs.AE_BRACKETING_PATTERN.code to 0x0405L,
                PropSpecs.BRACKETING_TYPE.code to 3L,
                PropSpecs.WB_BRACKETING_STEP.code to 2L,
            ),
            partialFake.writes(),
        )
        assertEquals(0L, partialFake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertEquals(0x0405L, partialFake.value(PropSpecs.AE_BRACKETING_PATTERN.code))
        assertEquals(2L, partialFake.value(PropSpecs.WB_BRACKETING_STEP.code))
    }

    @Test
    fun `restore returns false without throwing when a write fails`() = runBlocking {
        val fake = FakeBracketSession()
        fake.failWriteCodes += PropSpecs.AE_BRACKETING_PATTERN.code
        val snapshot = BracketSnapshot(
            enableBracketing = 1L,
            bracketingType = 1L,
            aePattern = 0x0405L,
        )
        assertFalse(controller(fake).restore(snapshot))
        assertEquals(1L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertNull(fake.value(PropSpecs.AE_BRACKETING_PATTERN.code))

        val throwFake = FakeBracketSession()
        throwFake.throwWriteCodes += PropSpecs.BRACKETING_TYPE.code
        assertFalse(controller(throwFake).restore(BracketSnapshot(bracketingType = 1L)))

        val finalTypeFake = FakeBracketSession()
        finalTypeFake.failWriteCodes += PropSpecs.BRACKETING_TYPE.code
        assertFalse(
            controller(finalTypeFake).restore(
                BracketSnapshot(enableBracketing = 1L, bracketingType = 1L),
            ),
        )

        val finalEnableFake = FakeBracketSession()
        finalEnableFake.failWriteAfterFirstCodes += PropSpecs.ENABLE_BRACKETING.code
        assertFalse(
            controller(finalEnableFake).restore(
                BracketSnapshot(enableBracketing = 1L, bracketingType = 1L),
            ),
        )
        assertEquals(0L, finalEnableFake.value(PropSpecs.ENABLE_BRACKETING.code))
    }

    @Test
    fun `restore stops remaining writes after io exception`() = runBlocking {
        val fake = FakeBracketSession()
        fake.throwWriteCodes += PropSpecs.AE_BRACKETING_PATTERN.code
        val snapshot = BracketSnapshot(
            enableBracketing = 1L,
            bracketingType = 1L,
            aeStep = 6L,
            aePattern = 0x0405L,
            wbStep = 1L,
            wbPattern = 0x0403L,
        )
        assertFalse(controller(fake).restore(snapshot))
        assertEquals(
            listOf(
                PropSpecs.ENABLE_BRACKETING.code,
                PropSpecs.BRACKETING_TYPE.code,
                PropSpecs.AE_BRACKETING_STEP.code,
                PropSpecs.AE_BRACKETING_PATTERN.code,
            ),
            fake.writes().map { it.first },
        )
        assertEquals(0L, fake.value(PropSpecs.ENABLE_BRACKETING.code))
        assertNull(fake.value(PropSpecs.WB_BRACKETING_PATTERN.code))
    }

    @Test
    fun `readNextIndex reads ae bracketing count safely`() = runBlocking {
        val fake = FakeBracketSession()
        fake.set(PropSpecs.AE_BRACKETING_COUNT.code, 3L)
        val controller = controller(fake)
        assertEquals(3L, controller.readNextIndex())

        fake.failReadCodes += PropSpecs.AE_BRACKETING_COUNT.code
        assertNull(controller.readNextIndex())

        fake.failReadCodes.clear()
        fake.throwReadCodes += PropSpecs.AE_BRACKETING_COUNT.code
        assertNull(controller.readNextIndex())
    }

    @Test
    fun `silent mode read write and restore round trip`() = runBlocking {
        val fake = FakeBracketSession()
        fake.silentMode = 0
        val controller = controller(fake)

        assertEquals(0, controller.readSilentMode())
        assertTrue(controller.writeSilentMode(1))
        assertEquals(1, fake.silentMode)
        controller.restoreSilentMode(0)
        assertEquals(0, fake.silentMode)

        val get = fake.commands.first { it.opcode == NkOps.GetDevicePropValueEx }
        assertEquals(listOf(SILENT_MODE_PROPERTY), get.params)
        val sets = fake.commands.filter { it.opcode == NkOps.SetDevicePropValueEx }
        assertEquals(2, sets.size)
        assertTrue(sets.all { it.params == listOf(SILENT_MODE_PROPERTY) })
        assertEquals(1, sets[0].data[0].toInt())
        assertEquals(0, sets[1].data[0].toInt())
    }

    @Test
    fun `silent mode already on reads one and needs no write`() = runBlocking {
        val fake = FakeBracketSession()
        fake.silentMode = 1
        val controller = controller(fake)

        assertEquals(1, controller.readSilentMode())
        assertEquals(0, fake.count(NkOps.SetDevicePropValueEx))
    }

    @Test
    fun `readSilentMode returns null on failure empty or exception`() = runBlocking {
        val failFake = FakeBracketSession().apply { silentModeReadCode = NkOps.ACCESS_DENIED }
        assertNull(controller(failFake).readSilentMode())

        val emptyFake = FakeBracketSession().apply { silentModeReadDataOverride = ByteArray(0) }
        assertNull(controller(emptyFake).readSilentMode())

        val throwFake = FakeBracketSession().apply { silentModeReadThrow = IOException("read failed") }
        assertNull(controller(throwFake).readSilentMode())

        val runtimeFake = FakeBracketSession().apply {
            silentModeReadThrow = IllegalStateException("read boom")
        }
        assertNull(controller(runtimeFake).readSilentMode())
    }

    @Test
    fun `writeSilentMode returns false on failure or exception`() = runBlocking {
        val failFake = FakeBracketSession().apply { silentModeWriteCode = NkOps.ACCESS_DENIED }
        assertFalse(controller(failFake).writeSilentMode(1))
        assertEquals(0, failFake.silentMode)

        val throwFake = FakeBracketSession().apply { silentModeWriteThrow = IOException("write failed") }
        assertFalse(controller(throwFake).writeSilentMode(1))
        assertEquals(0, throwFake.silentMode)
    }

    @Test
    fun `restoreSilentMode does not throw on failure or exception`() = runBlocking {
        val failFake = FakeBracketSession().apply {
            silentMode = 1
            silentModeWriteCode = NkOps.ACCESS_DENIED
        }
        controller(failFake).restoreSilentMode(0)
        assertEquals(1, failFake.silentMode)

        val throwFake = FakeBracketSession().apply {
            silentMode = 1
            silentModeWriteThrow = IOException("restore failed")
        }
        controller(throwFake).restoreSilentMode(0)
        assertEquals(1, throwFake.silentMode)
    }

    private companion object {
        const val SILENT_MODE_PROPERTY = 0x0001D011
    }
}
