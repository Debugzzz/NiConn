package com.niconn.service

import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppIntervalControllerTest {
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

    private class FakeIntervalSession : PtpIpSession() {
        data class Recorded(
            val opcode: Int,
            val params: List<Int>,
            val data: ByteArray = ByteArray(0),
        )

        val commands = CopyOnWriteArrayList<Recorded>()
        private val lock = Any()
        private val initiateQueue = ArrayDeque<Int>()
        private val deviceReadyQueue = ArrayDeque<Int>()

        @Volatile var startLiveViewCode: Int = NkOps.OK
        @Volatile var afDriveCode: Int = NkOps.OK
        @Volatile var defaultDeviceReadyCode: Int = NkOps.OK
        @Volatile var startLiveViewDelayMs: Long = 0L
        @Volatile var startLiveViewThrow: Exception? = null
        @Volatile var afDriveThrow: Exception? = null
        @Volatile var initiateThrow: Exception? = null
        @Volatile var deviceReadyThrow: Exception? = null
        @Volatile var silentMode: Int = 0
        @Volatile var silentModeCode: Int = NkOps.OK
        @Volatile var silentModeReadThrow: Exception? = null
        @Volatile var setSilentModeCode: Int = NkOps.OK
        @Volatile var setSilentModeThrow: Exception? = null

        fun enqueueInitiates(vararg codes: Int) {
            synchronized(lock) { codes.forEach { initiateQueue.addLast(it) } }
        }

        fun enqueueDeviceReady(vararg codes: Int) {
            synchronized(lock) { codes.forEach { deviceReadyQueue.addLast(it) } }
        }

        fun count(opcode: Int): Int = commands.count { it.opcode == opcode }

        fun paramsFor(opcode: Int): List<List<Int>> =
            commands.filter { it.opcode == opcode }.map { it.params }

        fun firstIndex(opcode: Int): Int = commands.indexOfFirst { it.opcode == opcode }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += Recorded(opcode, params)
            return when (opcode) {
                NkOps.StartLiveView -> {
                    val delayMs = startLiveViewDelayMs
                    if (delayMs > 0L) delay(delayMs)
                    startLiveViewThrow?.let { throw it }
                    CommandResponse(startLiveViewCode, 0, 0)
                }
                NkOps.AfDrive -> {
                    afDriveThrow?.let { throw it }
                    CommandResponse(afDriveCode, 0, 0)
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
                NkOps.GetDevicePropValueEx -> {
                    silentModeReadThrow?.let { throw it }
                    val data = byteArrayOf(silentMode.toByte())
                    CommandResponse(silentModeCode, 0, 0, data)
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
            return when (opcode) {
                NkOps.SetDevicePropValueEx -> {
                    setSilentModeThrow?.let { throw it }
                    val code = setSilentModeCode
                    if (code == NkOps.OK) {
                        silentMode = data.firstOrNull()?.toInt()?.and(0xFF) ?: silentMode
                    }
                    CommandResponse(code, 0, 0)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }
    }

    private fun newController(
        session: FakeIntervalSession,
        intervalMs: Long,
        totalShots: Int,
        preFocus: Boolean = false,
        electronicShutter: Boolean = false,
        tickMs: Long = 5L,
        deviceReadyPollMs: Long = 5L,
        captureReadyTimeoutMs: Long = 1_000L,
    ): AppIntervalController = AppIntervalController(
        session = session,
        intervalMs = intervalMs,
        totalShots = totalShots,
        preFocus = preFocus,
        electronicShutter = electronicShutter,
        tickMs = tickMs,
        deviceReadyPollMs = deviceReadyPollMs,
        captureReadyTimeoutMs = captureReadyTimeoutMs,
    )

    private suspend fun awaitProgress(
        controller: AppIntervalController,
        timeoutMs: Long = 2_000L,
        predicate: (AppIntervalProgress) -> Boolean,
    ): AppIntervalProgress {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val p = controller.progress.value
            if (predicate(p)) return p
            delay(4L)
        }
        error("timeout waiting for progress; last=${controller.progress.value}")
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 2_000L,
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(4L)
        }
        error("timeout waiting for condition")
    }

    @Test
    fun `start exposes preparing progress synchronously and stop cancels it`() = runBlocking {
        val fake = FakeIntervalSession().apply { startLiveViewDelayMs = 500L }
        val controller = newController(
            fake,
            intervalMs = 100L,
            totalShots = 3,
            preFocus = true,
        )
        val before = System.currentTimeMillis()
        controller.start()
        val initial = controller.progress.value
        assertEquals(AppIntervalPhase.PREPARING, initial.phase)
        assertEquals(0, initial.shotsTaken)
        assertEquals(3, initial.totalShots)
        assertEquals(100L, initial.intervalMs)
        assertEquals(0L, initial.msUntilNextShot)
        assertEquals(0L, initial.elapsedMs)
        assertEquals(200L, initial.remainingMs)
        assertTrue(initial.startedAtWallMs >= before)
        assertNull(initial.error)

        controller.stop()
        val stopped = controller.progress.value
        assertEquals(AppIntervalPhase.STOPPED, stopped.phase)
        assertEquals(0, stopped.shotsTaken)
        assertEquals(0L, stopped.msUntilNextShot)
        assertEquals(0L, stopped.remainingMs)
        assertNull(stopped.error)
    }

    @Test
    fun `completes planned shots and reports progress`() = runBlocking {
        val fake = FakeIntervalSession()
        val controller = newController(
            fake,
            intervalMs = 30L,
            totalShots = 3,
            preFocus = false,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(AppIntervalPhase.COMPLETED, done.phase)
        assertEquals(3, done.shotsTaken)
        assertEquals(3, done.totalShots)
        assertEquals(30L, done.intervalMs)
        assertEquals(0L, done.msUntilNextShot)
        assertEquals(0L, done.remainingMs)
        assertTrue(done.elapsedMs >= 0L)
        assertTrue(done.startedAtWallMs > 0L)
        assertNull(done.error)

        assertEquals(3, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(3, fake.count(NkOps.DeviceReady))
        assertEquals(
            List(3) { listOf(-1, 0) },
            fake.paramsFor(NkOps.InitiateCaptureRecInMedia),
        )
    }

    @Test
    fun `preFocus runs once and before first capture`() = runBlocking {
        val fake = FakeIntervalSession()
        val controller = newController(
            fake,
            intervalMs = 30L,
            totalShots = 2,
            preFocus = true,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(2, done.shotsTaken)
        assertEquals(1, fake.count(NkOps.StartLiveView))
        assertEquals(1, fake.count(NkOps.AfDrive))
        assertEquals(2, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(4, fake.count(NkOps.DeviceReady))

        val liveIndex = fake.firstIndex(NkOps.StartLiveView)
        val afIndex = fake.firstIndex(NkOps.AfDrive)
        val captureIndex = fake.firstIndex(NkOps.InitiateCaptureRecInMedia)
        assertEquals(0, liveIndex)
        assertTrue(liveIndex < afIndex)
        assertTrue(afIndex < captureIndex)
    }

    @Test
    fun `preFocus polls busy DeviceReady before and after focus`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueDeviceReady(
            NkOps.DEVICE_BUSY,
            0xA200,
            NkOps.OK,
            NkOps.DEVICE_BUSY,
            0xA201,
            0xA207,
            NkOps.OK,
            NkOps.OK,
        )
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = true,
            deviceReadyPollMs = 1L,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(8, fake.count(NkOps.DeviceReady))
        assertEquals(1, fake.count(NkOps.StartLiveView))
        assertEquals(1, fake.count(NkOps.AfDrive))
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `preFocus failure is logged but does not abort shooting`() = runBlocking {
        val fake = FakeIntervalSession().apply {
            startLiveViewThrow = IOException("live view unavailable")
            afDriveCode = NkOps.OUT_OF_FOCUS
        }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = true,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertNull(done.error)
        assertEquals(1, fake.count(NkOps.StartLiveView))
        assertEquals(1, fake.count(NkOps.AfDrive))
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `pause freezes countdown and elapsed then resume completes`() = runBlocking {
        val fake = FakeIntervalSession()
        val controller = newController(
            fake,
            intervalMs = 180L,
            totalShots = 2,
            preFocus = false,
            tickMs = 4L,
            deviceReadyPollMs = 4L,
        )
        controller.start()
        awaitProgress(controller, 1_000L) {
            it.phase == AppIntervalPhase.WAITING && it.shotsTaken == 1 && it.msUntilNextShot > 0L
        }

        controller.pause()
        val paused = awaitProgress(controller, 500L) {
            it.phase == AppIntervalPhase.PAUSED
        }
        assertTrue(paused.msUntilNextShot > 0L)
        assertEquals(1, paused.shotsTaken)
        val frozenUntil = paused.msUntilNextShot
        val frozenElapsed = paused.elapsedMs

        delay(100L)
        val stillPaused = controller.progress.value
        assertEquals(AppIntervalPhase.PAUSED, stillPaused.phase)
        assertEquals(frozenUntil, stillPaused.msUntilNextShot)
        assertEquals(frozenElapsed, stillPaused.elapsedMs)
        assertEquals(1, stillPaused.shotsTaken)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))

        controller.resume()
        val done = awaitProgress(controller, 1_500L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(2, done.shotsTaken)
        assertEquals(2, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertTrue(done.elapsedMs >= frozenElapsed)
    }

    @Test
    fun `stop cancels remaining shots and preserves shots taken`() = runBlocking {
        val fake = FakeIntervalSession()
        val controller = newController(
            fake,
            intervalMs = 150L,
            totalShots = 5,
            preFocus = false,
            tickMs = 4L,
            deviceReadyPollMs = 4L,
        )
        controller.start()
        awaitProgress(controller, 1_000L) {
            it.phase == AppIntervalPhase.WAITING && it.shotsTaken == 1 && it.msUntilNextShot > 0L
        }
        controller.stop()
        val stopped = controller.progress.value
        assertEquals(AppIntervalPhase.STOPPED, stopped.phase)
        assertEquals(1, stopped.shotsTaken)
        assertEquals(0L, stopped.msUntilNextShot)
        assertEquals(0L, stopped.remainingMs)
        assertNull(stopped.error)

        controller.stop()
        assertEquals(stopped, controller.progress.value)

        delay(200L)
        assertEquals(stopped, controller.progress.value)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `stop after completion keeps completed`() = runBlocking {
        val fake = FakeIntervalSession()
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
        )
        controller.start()
        val completed = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, completed.shotsTaken)
        assertEquals(0L, completed.remainingMs)
        assertEquals(0L, completed.msUntilNextShot)

        controller.stop()
        assertEquals(completed, controller.progress.value)
        assertEquals(AppIntervalPhase.COMPLETED, controller.progress.value.phase)
    }

    @Test
    fun `capture rejection shows error then retry continues`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueInitiates(NkOps.ACCESS_DENIED)
        val controller = newController(
            fake,
            intervalMs = 30L,
            totalShots = 2,
            preFocus = false,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals(0, error.shotsTaken)
        assertEquals(2, error.totalShots)
        assertEquals("相机拒绝拍摄（0x200F）", error.error)

        controller.retry()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(2, done.shotsTaken)
        assertNull(done.error)
        assertEquals(3, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `error mid sequence retains shots and retry finishes remaining`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueInitiates(NkOps.OK, NkOps.ACCESS_DENIED)
        val controller = newController(
            fake,
            intervalMs = 30L,
            totalShots = 3,
            preFocus = false,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals(1, error.shotsTaken)
        assertEquals(3, error.totalShots)
        assertEquals("相机拒绝拍摄（0x200F）", error.error)

        controller.retry()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(3, done.shotsTaken)
        assertNull(done.error)
        assertEquals(4, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `stop after error clears error and prevents retry`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueInitiates(NkOps.ACCESS_DENIED)
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
        )
        controller.start()
        awaitProgress(controller, 2_000L) { it.phase == AppIntervalPhase.ERROR }

        controller.stop()
        val stopped = controller.progress.value
        assertEquals(AppIntervalPhase.STOPPED, stopped.phase)
        assertEquals(0, stopped.shotsTaken)
        assertEquals(0L, stopped.remainingMs)
        assertEquals(0L, stopped.msUntilNextShot)
        assertNull(stopped.error)

        controller.retry()
        delay(40L)
        assertEquals(AppIntervalPhase.STOPPED, controller.progress.value.phase)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `capture retries Device_BUSY before succeeding`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueInitiates(
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.OK,
        )
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
            deviceReadyPollMs = 5L,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(4, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `capture gives up after five busy retries`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueInitiates(
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
            NkOps.DEVICE_BUSY,
        )
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
            deviceReadyPollMs = 5L,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals("相机拒绝拍摄（0x2019）", error.error)
        assertEquals(0, error.shotsTaken)
        assertEquals(6, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `capture DeviceReady timeout reports error`() = runBlocking {
        val fake = FakeIntervalSession().apply {
            defaultDeviceReadyCode = NkOps.DEVICE_BUSY
        }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
            tickMs = 4L,
            deviceReadyPollMs = 5L,
            captureReadyTimeoutMs = 50L,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals("等待相机完成拍摄超时", error.error)
        assertEquals(0, error.shotsTaken)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertTrue(fake.count(NkOps.DeviceReady) >= 2)
    }

    @Test
    fun `device ready non busy error reports error`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueDeviceReady(NkOps.GENERAL_ERROR)
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals("等待相机完成拍摄失败（0x2002）", error.error)
        assertEquals(0, error.shotsTaken)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `connection exception reports localized error`() = runBlocking {
        val fake = FakeIntervalSession().apply {
            initiateThrow = IOException("socket closed")
        }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
        )
        controller.start()
        val error = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.ERROR
        }
        assertEquals("与相机的连接中断：socket closed", error.error)
        assertEquals(0, error.shotsTaken)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
    }

    @Test
    fun `DeviceReady polls through busy codes then succeeds`() = runBlocking {
        val fake = FakeIntervalSession()
        fake.enqueueDeviceReady(0xA200, NkOps.DEVICE_BUSY, 0xA201, 0xA207, NkOps.OK)
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            preFocus = false,
            deviceReadyPollMs = 5L,
            captureReadyTimeoutMs = 1_000L,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(5, fake.count(NkOps.DeviceReady))
    }

    @Test
    fun `electronic shutter applies before capture and restores after completion`() = runBlocking {
        val fake = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            electronicShutter = true,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        awaitCondition { fake.count(NkOps.SetDevicePropValueEx) == 2 }

        assertEquals(1, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(
            listOf(listOf(SILENT_MODE_PROPERTY)),
            fake.paramsFor(NkOps.GetDevicePropValueEx),
        )
        val sets = fake.commands.filter { it.opcode == NkOps.SetDevicePropValueEx }
        assertEquals(2, sets.size)
        assertArrayEquals(byteArrayOf(1), sets[0].data)
        assertArrayEquals(byteArrayOf(0), sets[1].data)
        sets.forEach { assertEquals(listOf(SILENT_MODE_PROPERTY), it.params) }
        assertEquals(0, fake.silentMode)
        assertTrue(fake.firstIndex(NkOps.GetDevicePropValueEx) < fake.firstIndex(NkOps.SetDevicePropValueEx))
        assertTrue(fake.firstIndex(NkOps.SetDevicePropValueEx) < fake.firstIndex(NkOps.InitiateCaptureRecInMedia))
        val lastSetIndex = fake.commands.indexOfLast { it.opcode == NkOps.SetDevicePropValueEx }
        assertTrue(fake.firstIndex(NkOps.InitiateCaptureRecInMedia) < lastSetIndex)
    }

    @Test
    fun `electronic shutter restores original when stopped while running`() = runBlocking {
        val fake = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(
            fake,
            intervalMs = 150L,
            totalShots = 5,
            electronicShutter = true,
            tickMs = 4L,
            deviceReadyPollMs = 4L,
        )
        controller.start()
        awaitCondition { fake.count(NkOps.SetDevicePropValueEx) == 1 }
        controller.stop()
        assertEquals(AppIntervalPhase.STOPPED, controller.progress.value.phase)
        awaitCondition { fake.count(NkOps.SetDevicePropValueEx) == 2 }

        val sets = fake.commands.filter { it.opcode == NkOps.SetDevicePropValueEx }
        assertEquals(2, sets.size)
        assertArrayEquals(byteArrayOf(1), sets[0].data)
        assertArrayEquals(byteArrayOf(0), sets[1].data)
        assertEquals(1, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, fake.silentMode)
    }

    @Test
    fun `electronic shutter already on sends no Set commands`() = runBlocking {
        val fake = FakeIntervalSession().apply { silentMode = 1 }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            electronicShutter = true,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(1, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, fake.count(NkOps.SetDevicePropValueEx))
        assertEquals(1, fake.silentMode)
    }

    @Test
    fun `electronic shutter read failure skips apply and restore and keeps shooting`() = runBlocking {
        val fake = FakeIntervalSession().apply {
            silentMode = 0
            silentModeCode = NkOps.GENERAL_ERROR
        }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            electronicShutter = true,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(1, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, fake.count(NkOps.SetDevicePropValueEx))
        assertEquals(1, fake.count(NkOps.InitiateCaptureRecInMedia))
        assertEquals(0, fake.silentMode)
    }

    @Test
    fun `electronic shutter disabled sends no SilentMode commands`() = runBlocking {
        val fake = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            electronicShutter = false,
        )
        controller.start()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        assertEquals(0, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, fake.count(NkOps.SetDevicePropValueEx))
        assertEquals(0, fake.silentMode)
    }

    @Test
    fun `electronic shutter reapplies on retry after error`() = runBlocking {
        val fake = FakeIntervalSession().apply { silentMode = 0 }
        fake.enqueueInitiates(NkOps.ACCESS_DENIED)
        val controller = newController(
            fake,
            intervalMs = 20L,
            totalShots = 1,
            electronicShutter = true,
        )
        controller.start()
        awaitProgress(controller, 2_000L) { it.phase == AppIntervalPhase.ERROR }
        awaitCondition { fake.count(NkOps.SetDevicePropValueEx) == 2 }
        assertEquals(0, fake.silentMode)

        controller.retry()
        val done = awaitProgress(controller, 2_000L) {
            it.phase == AppIntervalPhase.COMPLETED
        }
        assertEquals(1, done.shotsTaken)
        awaitCondition { fake.count(NkOps.SetDevicePropValueEx) == 4 }

        val sets = fake.commands.filter { it.opcode == NkOps.SetDevicePropValueEx }
        assertArrayEquals(byteArrayOf(1), sets[0].data)
        assertArrayEquals(byteArrayOf(0), sets[1].data)
        assertArrayEquals(byteArrayOf(1), sets[2].data)
        assertArrayEquals(byteArrayOf(0), sets[3].data)
        assertEquals(2, fake.count(NkOps.GetDevicePropValueEx))
        assertEquals(0, fake.silentMode)
    }

    @Test
    fun `constructor rejects non positive interval or shots`() {
        val fake = FakeIntervalSession()
        var intervalRejected = false
        try {
            AppIntervalController(fake, intervalMs = 0L, totalShots = 1)
        } catch (e: IllegalArgumentException) {
            intervalRejected = true
        }
        assertTrue(intervalRejected)

        var shotsRejected = false
        try {
            AppIntervalController(fake, intervalMs = 1_000L, totalShots = 0)
        } catch (e: IllegalArgumentException) {
            shotsRejected = true
        }
        assertTrue(shotsRejected)
    }

    private companion object {
        const val SILENT_MODE_PROPERTY = 0x0001D011
    }
}
