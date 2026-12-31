package com.niconn.service

import com.niconn.protocol.CommandResponse
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

class IntervalShootingControllerTest {
    private class FakeIntervalSession : PtpIpSession() {
        data class Recorded(
            val opcode: Int,
            val params: List<Int>,
            val data: ByteArray = ByteArray(0),
        )

        private data class ScheduledEvent(
            val dueMs: Long,
            val code: Int,
            val params: List<Long>,
        )

        val commands = CopyOnWriteArrayList<Recorded>()

        @Volatile var initTxn: Int = DEFAULT_TXN
        @Volatile var initiateCode: Int = NkOps.OK
        @Volatile var initiateParams: List<Long> = listOf(300L, 17_943L)
        @Volatile var initiateDelayMs: Long = 0L
        @Volatile var initiateThrow: Exception? = null
        @Volatile var terminateCode: Int = NkOps.OK
        @Volatile var terminateDelayMs: Long = 0L
        @Volatile var terminateThrow: Exception? = null
        @Volatile var stopEventDelayMs: Long? = null
        @Volatile var stopEventEndFactor: Int = -1
        @Volatile var infoDelayMs: Long = 0L
        @Volatile var infoThrow: Exception? = null
        @Volatile var eventThrow: Exception? = null
        @Volatile var silentMode: Int = 0
        @Volatile var silentModeCode: Int = NkOps.OK
        @Volatile var silentModeReadThrow: Exception? = null
        @Volatile var setSilentModeCode: Int = NkOps.OK
        @Volatile var setSilentModeThrow: Exception? = null

        private val lock = Any()
        private val infoQueue = ArrayDeque<CommandResponse>()
        private var lastInfo = okInfoResponse(condition = 0, shots = 300L, timeSec = 17_943L)
        private var initiateBusyRemaining = 0
        private val scheduledEvents = ArrayList<ScheduledEvent>()

        fun enqueueInfo(condition: Int, shots: Long, timeSec: Long) {
            synchronized(lock) {
                infoQueue.addLast(okInfoResponse(condition, shots, timeSec))
            }
        }

        fun enqueueInfoRaw(response: CommandResponse) {
            synchronized(lock) {
                infoQueue.addLast(response)
            }
        }

        fun setInitiateBusy(times: Int) {
            synchronized(lock) {
                initiateBusyRemaining = times
            }
        }

        fun scheduleEventAfter(delayMs: Long, code: Int, params: List<Long>) {
            val due = nowRealMs() + delayMs.coerceAtLeast(0L)
            synchronized(lock) {
                scheduledEvents += ScheduledEvent(due, code, params)
            }
        }

        fun count(opcode: Int): Int = commands.count { it.opcode == opcode }

        fun commandParams(opcode: Int): List<List<Int>> =
            commands.filter { it.opcode == opcode }.map { it.params }

        fun commandData(opcode: Int): List<ByteArray> =
            commands.filter { it.opcode == opcode }.map { it.data }

        fun firstIndex(opcode: Int): Int = commands.indexOfFirst { it.opcode == opcode }

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            commands += Recorded(opcode, params)
            return when (opcode) {
                NkOps.GetOpenCaptureInfo -> {
                    if (infoDelayMs > 0L) delay(infoDelayMs)
                    infoThrow?.let { throw it }
                    synchronized(lock) {
                        val response = if (infoQueue.isNotEmpty()) infoQueue.removeFirst() else lastInfo
                        if (response.code == NkOps.OK) lastInfo = response
                        response
                    }
                }
                NkOps.InitiateOpenCaptureV -> {
                    if (initiateDelayMs > 0L) delay(initiateDelayMs)
                    initiateThrow?.let { throw it }
                    synchronized(lock) {
                        if (initiateBusyRemaining > 0) {
                            initiateBusyRemaining--
                            CommandResponse(NkOps.DEVICE_BUSY, 0, 0)
                        } else {
                            CommandResponse(initiateCode, initTxn, 0, params = initiateParams)
                        }
                    }
                }
                NkOps.TerminateOpenCaptureV -> {
                    if (terminateDelayMs > 0L) delay(terminateDelayMs)
                    terminateThrow?.let { throw it }
                    val code = terminateCode
                    if (code == NkOps.OK || code == NkOps.CAPTURE_ALREADY_TERMINATED) {
                        stopEventDelayMs?.let { eventDelay ->
                            scheduleEventAfter(
                                eventDelay,
                                NkOps.OPEN_CAPTURE_COMPLETE,
                                listOf(
                                    initTxn.toLong() and 0xFFFFFFFFL,
                                    stopEventEndFactor.toLong() and 0xFFFFFFFFL,
                                ),
                            )
                        }
                    }
                    CommandResponse(code, 0, 0)
                }
                NkOps.GetDevicePropValueEx -> {
                    silentModeReadThrow?.let { throw it }
                    CommandResponse(silentModeCode, 0, 0, data = byteArrayOf(silentMode.toByte()))
                }
                NkOps.GetEventEx -> {
                    eventThrow?.let { throw it }
                    synchronized(lock) {
                        val now = nowRealMs()
                        val due = scheduledEvents.filter { it.dueMs <= now }
                        if (due.isEmpty()) {
                            CommandResponse(NkOps.OK, 0, 0)
                        } else {
                            scheduledEvents.removeAll(due.toSet())
                            CommandResponse(
                                NkOps.OK,
                                0,
                                0,
                                data = encodeEvents(due.map { it.code to it.params }),
                            )
                        }
                    }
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

        private fun okInfoResponse(condition: Int, shots: Long, timeSec: Long): CommandResponse =
            CommandResponse(
                NkOps.OK,
                0,
                0,
                data = encodeOpenCaptureInfo(condition, shots, timeSec),
            )

        private companion object {
            const val DEFAULT_TXN = 0xAD
        }
    }

    private fun newController(
        session: FakeIntervalSession,
        eventPollMs: Long = 10L,
        progressTickMs: Long = 10L,
        openInfoPollMs: Long = 10L,
        startRetryMs: Long = 20L,
        maxStartRetries: Int = 3,
        stopTimeoutMs: Long = 500L,
        electronicShutter: Boolean = false,
    ): IntervalShootingController = IntervalShootingController(
        session = session,
        eventPollMs = eventPollMs,
        progressTickMs = progressTickMs,
        openInfoPollMs = openInfoPollMs,
        startRetryMs = startRetryMs,
        maxStartRetries = maxStartRetries,
        stopTimeoutMs = stopTimeoutMs,
        electronicShutter = electronicShutter,
    )

    private suspend fun awaitProgress(
        controller: IntervalShootingController,
        timeoutMs: Long = 3_000L,
        predicate: (IntervalShootingProgress) -> Boolean,
    ): IntervalShootingProgress {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val p = controller.progress.value
            if (predicate(p)) return p
            delay(5L)
        }
        error("timeout waiting for progress; last=${controller.progress.value}")
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(5L)
        }
        error("timeout waiting for condition")
    }

    @Test
    fun `readIntervalPlan parses idle configuration`() = runBlocking {
        val session = FakeIntervalSession()
        val plan = readIntervalPlan(session)
        assertNotNull(plan)
        val info = plan!!
        assertEquals(300, info.totalShots)
        assertEquals(17_943L, info.totalTimeSec)
        assertEquals(0, info.condition)
        assertFalse(info.active)
        assertEquals(60L, info.estimatedIntervalSec)
        assertEquals(listOf(listOf(1)), session.commandParams(NkOps.GetOpenCaptureInfo))
    }

    @Test
    fun `readIntervalPlan parses active condition`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        val plan = readIntervalPlan(session)
        assertNotNull(plan)
        val info = plan!!
        assertEquals(299, info.totalShots)
        assertEquals(17_940L, info.totalTimeSec)
        assertEquals(1, info.condition)
        assertTrue(info.active)
        assertEquals(60L, info.estimatedIntervalSec)
    }

    @Test
    fun `readIntervalPlan returns null on error malformed data or connection failure`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfoRaw(CommandResponse(NkOps.GENERAL_ERROR, 0, 0))
        assertNull(readIntervalPlan(session))

        session.enqueueInfoRaw(CommandResponse(NkOps.OK, 0, 0, data = byteArrayOf(1, 2, 3)))
        assertNull(readIntervalPlan(session))

        session.infoThrow = IOException("connection closed")
        assertNull(readIntervalPlan(session))
    }

    @Test
    fun `estimated interval rounds and returns null when unavailable`() {
        assertEquals(60L, IntervalPlanInfo(300, 17_943L).estimatedIntervalSec)
        assertEquals(3L, IntervalPlanInfo(3, 10L).estimatedIntervalSec)
        assertEquals(4L, IntervalPlanInfo(3, 11L).estimatedIntervalSec)
        assertNull(IntervalPlanInfo(0, 100L).estimatedIntervalSec)
        assertNull(IntervalPlanInfo(10, 0L).estimatedIntervalSec)
    }

    @Test
    fun `start initiates shooting tracks active info and completes on matching event`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        session.enqueueInfo(1, 298L, 17_938L)
        val controller = newController(session, openInfoPollMs = 120L)
        try {
            controller.start()
            val shooting = awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING &&
                    it.totalShots == 300 &&
                    it.totalTimeSec == 17_943L &&
                    it.shotsTaken >= 1
            }
            assertTrue(shooting.startedAtWallMs > 0L)
            assertEquals(listOf(listOf(1)), session.commandParams(NkOps.InitiateOpenCaptureV))
            assertEquals(NkOps.GetEventEx, session.commands.first().opcode)
            assertEquals(listOf(0), session.commands.first().params)

            val first = awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING &&
                    it.shotsTaken == 1 &&
                    it.remainingTimeSec == 17_940L
            }
            assertEquals(17_940_000L, first.remainingMs)

            val second = awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING &&
                    it.shotsTaken == 2 &&
                    it.remainingTimeSec == 17_938L
            }
            assertTrue(second.shotsTaken >= first.shotsTaken)
            assertEquals(17_938_000L, second.remainingMs)

            session.scheduleEventAfter(
                0L,
                NkOps.OPEN_CAPTURE_COMPLETE,
                listOf(0xADL, 0L),
            )
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            assertEquals(300, done.shotsTaken)
            assertEquals(300, done.totalShots)
            assertEquals(0L, done.remainingTimeSec)
            assertEquals(0L, done.remainingMs)
            assertEquals(0, done.endFactor)
            assertNull(done.error)
            assertTrue(done.elapsedMs >= 0L)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `stop sends terminate once and preserves progress on completion event`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        session.stopEventDelayMs = 80L
        session.stopEventEndFactor = -1
        val controller = newController(session, stopTimeoutMs = 700L)
        try {
            controller.start()
            awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING &&
                    it.shotsTaken == 1 &&
                    it.remainingTimeSec == 17_940L
            }
            controller.stop()
            assertEquals(IntervalShootingPhase.STOPPING, controller.progress.value.phase)
            val stopped = awaitProgress(controller) { it.phase == IntervalShootingPhase.STOPPED }
            assertEquals(1, stopped.shotsTaken)
            assertEquals(17_940L, stopped.remainingTimeSec)
            assertEquals(17_940_000L, stopped.remainingMs)
            assertEquals(-1, stopped.endFactor)
            assertNull(stopped.error)
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
            assertTrue(session.commandParams(NkOps.TerminateOpenCaptureV).single().isEmpty())
            delay(80L)
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
            assertEquals(IntervalShootingPhase.STOPPED, controller.progress.value.phase)
            assertEquals(1, controller.progress.value.shotsTaken)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `stop timeout marks stopped when no completion event arrives`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        session.stopEventDelayMs = null
        val controller = newController(session, stopTimeoutMs = 100L)
        try {
            controller.start()
            awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING && it.shotsTaken == 1
            }
            controller.stop()
            val stopped = awaitProgress(controller, timeoutMs = 1_500L) {
                it.phase == IntervalShootingPhase.STOPPED
            }
            assertEquals(1, stopped.shotsTaken)
            assertEquals(17_940L, stopped.remainingTimeSec)
            assertEquals(17_940_000L, stopped.remainingMs)
            assertNull(stopped.endFactor)
            assertNull(stopped.error)
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `stop during initiate retry marks stopped without terminate`() = runBlocking {
        val session = FakeIntervalSession()
        session.setInitiateBusy(100)
        val controller = newController(
            session,
            startRetryMs = 200L,
            maxStartRetries = 50,
        )
        try {
            controller.start()
            awaitCondition { session.count(NkOps.InitiateOpenCaptureV) >= 1 }
            controller.stop()
            val stopped = awaitProgress(controller, timeoutMs = 1_500L) {
                it.phase == IntervalShootingPhase.STOPPED
            }
            assertNull(stopped.error)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
            delay(80L)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
            assertTrue(session.count(NkOps.InitiateOpenCaptureV) <= 2)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `stop during in flight failing initiate marks stopped without terminate`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateDelayMs = 80L
        session.initiateCode = NkOps.ACCESS_DENIED
        val controller = newController(session)
        try {
            controller.start()
            awaitCondition { session.count(NkOps.InitiateOpenCaptureV) >= 1 }
            controller.stop()
            val stopped = awaitProgress(controller, timeoutMs = 1_500L) {
                it.phase == IntervalShootingPhase.STOPPED
            }
            assertNull(stopped.error)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
            assertEquals(IntervalShootingPhase.STOPPED, controller.progress.value.phase)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `stop during in flight successful initiate sends terminate and stops`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateDelayMs = 60L
        session.stopEventDelayMs = 20L
        session.stopEventEndFactor = -1
        val controller = newController(session, stopTimeoutMs = 400L)
        try {
            controller.start()
            awaitCondition { session.count(NkOps.InitiateOpenCaptureV) >= 1 }
            controller.stop()
            val stopped = awaitProgress(controller, timeoutMs = 1_500L) {
                it.phase == IntervalShootingPhase.STOPPED
            }
            assertEquals(300, stopped.totalShots)
            assertEquals(17_943L, stopped.totalTimeSec)
            assertNull(stopped.error)
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `initiate access denied surfaces code and hint`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateCode = NkOps.ACCESS_DENIED
        val controller = newController(session)
        try {
            controller.start()
            val failed = awaitProgress(controller) { it.phase == IntervalShootingPhase.ERROR }
            val message = failed.error
            assertNotNull(message)
            val text = message!!
            assertTrue(text.contains("200F"))
            assertTrue(
                text.contains("HDR") ||
                    text.contains("Bulb") ||
                    text.contains("bracketing", ignoreCase = true),
            )
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `initiate store full surfaces code and hint`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateCode = NkOps.STORE_FULL
        val controller = newController(session)
        try {
            controller.start()
            val failed = awaitProgress(controller) { it.phase == IntervalShootingPhase.ERROR }
            val message = failed.error
            assertNotNull(message)
            val text = message!!
            assertTrue(text.contains("200C"))
            assertTrue(
                text.contains("存储卡") ||
                    text.contains("memory card", ignoreCase = true) ||
                    text.contains("card", ignoreCase = true) ||
                    text.contains("full", ignoreCase = true),
            )
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `mismatched completion txn is ignored`() = runBlocking {
        val session = FakeIntervalSession()
        val controller = newController(session, eventPollMs = 10L, openInfoPollMs = 50L)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0x99L, 0L))
            delay(80L)
            assertEquals(IntervalShootingPhase.SHOOTING, controller.progress.value.phase)
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            assertEquals(0, done.endFactor)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `end factor 1 marks card full error`() = runBlocking {
        val session = FakeIntervalSession()
        val controller = newController(session)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 1L))
            val failed = awaitProgress(controller) { it.phase == IntervalShootingPhase.ERROR }
            assertEquals(1, failed.endFactor)
            val message = failed.error
            assertNotNull(message)
            val text = message!!
            assertTrue(
                text.contains("存储卡") ||
                    text.contains("card", ignoreCase = true) ||
                    text.contains("full", ignoreCase = true),
            )
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `condition stop without completion event marks completed`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        session.enqueueInfo(0, 300L, 17_943L)
        val controller = newController(
            session,
            eventPollMs = 10L,
            progressTickMs = 10L,
            openInfoPollMs = 20L,
        )
        try {
            controller.start()
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            assertEquals(300, done.shotsTaken)
            assertEquals(300, done.totalShots)
            assertEquals(0L, done.remainingTimeSec)
            assertEquals(0L, done.remainingMs)
            assertNull(done.endFactor)
            assertNull(done.error)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `abort for disconnect marks error without terminate and ignores events`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        val controller = newController(session)
        try {
            controller.start()
            awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING && it.shotsTaken == 1
            }
            controller.abortForDisconnect()
            val aborted = controller.progress.value
            assertEquals(IntervalShootingPhase.ERROR, aborted.phase)
            val message = aborted.error
            assertNotNull(message)
            val text = message!!
            assertTrue(text.contains("连接") || text.contains("connection", ignoreCase = true))
            assertTrue(text.contains("间隔拍摄") || text.contains("shooting", ignoreCase = true))
            assertEquals(1, aborted.shotsTaken)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))

            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            delay(60L)
            assertEquals(aborted, controller.progress.value)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `abort for disconnect leaves existing terminal progress unchanged`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateCode = NkOps.ACCESS_DENIED
        val controller = newController(session)
        try {
            controller.start()
            val failed = awaitProgress(controller) { it.phase == IntervalShootingPhase.ERROR }
            controller.abortForDisconnect()
            assertEquals(failed, controller.progress.value)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `cancel stops background updates`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        val controller = newController(session)
        try {
            controller.start()
            awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING &&
                    it.shotsTaken == 1 &&
                    it.remainingTimeSec == 17_940L
            }
            controller.cancel()
            val snapshot = controller.progress.value
            assertEquals(IntervalShootingPhase.SHOOTING, snapshot.phase)
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            delay(80L)
            assertEquals(snapshot, controller.progress.value)
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `unsupported open capture info falls back to observed events and completes`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfoRaw(CommandResponse(NkOps.GENERAL_ERROR, 0, 0))
        val controller = newController(session)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OBJECT_ADDED, listOf(1L))
            session.scheduleEventAfter(0L, NkOps.OBJECT_ADDED, listOf(2L))
            val counted = awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING && it.shotsTaken == 2
            }
            assertNull(counted.remainingTimeSec)
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            assertEquals(300, done.shotsTaken)
            assertEquals(0L, done.remainingMs)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `initiate connection failure marks error saying camera may still shoot`() = runBlocking {
        val session = FakeIntervalSession()
        session.initiateThrow = IOException("connection closed")
        val controller = newController(session)
        try {
            controller.start()
            val failed = awaitProgress(controller) { it.phase == IntervalShootingPhase.ERROR }
            val message = failed.error
            assertNotNull(message)
            val text = message!!
            assertTrue(text.contains("连接") || text.contains("connection", ignoreCase = true))
            assertTrue(text.contains("间隔拍摄") || text.contains("shooting", ignoreCase = true))
            assertEquals(0, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `terminate rejection marks error with code`() = runBlocking {
        val session = FakeIntervalSession()
        session.enqueueInfo(1, 299L, 17_940L)
        session.terminateCode = NkOps.GENERAL_ERROR
        val controller = newController(session)
        try {
            controller.start()
            awaitProgress(controller) {
                it.phase == IntervalShootingPhase.SHOOTING && it.shotsTaken == 1
            }
            controller.stop()
            val failed = awaitProgress(controller, timeoutMs = 1_500L) {
                it.phase == IntervalShootingPhase.ERROR
            }
            val message = failed.error
            assertNotNull(message)
            assertTrue(message!!.contains("2002"))
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter applies before initiate and restores after completion`() = runBlocking {
        val session = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            awaitCondition { session.count(NkOps.SetDevicePropValueEx) == 2 }

            assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
            assertEquals(
                listOf(listOf(SILENT_MODE_PROPERTY)),
                session.commandParams(NkOps.GetDevicePropValueEx),
            )
            val sets = session.commandData(NkOps.SetDevicePropValueEx)
            assertEquals(2, sets.size)
            assertArrayEquals(byteArrayOf(1), sets[0])
            assertArrayEquals(byteArrayOf(0), sets[1])
            assertEquals(
                listOf(listOf(SILENT_MODE_PROPERTY), listOf(SILENT_MODE_PROPERTY)),
                session.commandParams(NkOps.SetDevicePropValueEx),
            )
            assertEquals(0, session.silentMode)
            assertTrue(
                session.firstIndex(NkOps.GetDevicePropValueEx) <
                    session.firstIndex(NkOps.SetDevicePropValueEx),
            )
            assertTrue(
                session.firstIndex(NkOps.SetDevicePropValueEx) <
                    session.firstIndex(NkOps.InitiateOpenCaptureV),
            )
            assertTrue(
                session.firstIndex(NkOps.InitiateOpenCaptureV) <
                    session.commands.indexOfLast { it.opcode == NkOps.SetDevicePropValueEx },
            )
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter restores original when stopped`() = runBlocking {
        val session = FakeIntervalSession().apply {
            silentMode = 0
            stopEventDelayMs = 30L
            stopEventEndFactor = -1
        }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            awaitCondition { session.count(NkOps.SetDevicePropValueEx) == 1 }
            controller.stop()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.STOPPED }
            awaitCondition { session.count(NkOps.SetDevicePropValueEx) == 2 }

            val sets = session.commandData(NkOps.SetDevicePropValueEx)
            assertEquals(2, sets.size)
            assertArrayEquals(byteArrayOf(1), sets[0])
            assertArrayEquals(byteArrayOf(0), sets[1])
            assertEquals(0, session.silentMode)
            assertEquals(1, session.count(NkOps.TerminateOpenCaptureV))
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter already on sends no Set commands`() = runBlocking {
        val session = FakeIntervalSession().apply { silentMode = 1 }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            delay(40L)
            assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
            assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
            assertEquals(1, session.silentMode)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter read failure skips apply and restore and still starts`() = runBlocking {
        val session = FakeIntervalSession().apply {
            silentMode = 0
            silentModeCode = NkOps.GENERAL_ERROR
        }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            delay(40L)
            assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
            assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
            assertEquals(1, session.count(NkOps.InitiateOpenCaptureV))
            assertEquals(0, session.silentMode)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter read exception skips apply and still starts`() = runBlocking {
        val session = FakeIntervalSession().apply {
            silentMode = 0
            silentModeReadThrow = IOException("read failed")
        }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            delay(40L)
            assertEquals(1, session.count(NkOps.GetDevicePropValueEx))
            assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
            assertEquals(1, session.count(NkOps.InitiateOpenCaptureV))
            assertEquals(0, session.silentMode)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter disabled sends no SilentMode commands`() = runBlocking {
        val session = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(session, electronicShutter = false)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            delay(40L)
            assertEquals(0, session.count(NkOps.GetDevicePropValueEx))
            assertEquals(0, session.count(NkOps.SetDevicePropValueEx))
            assertEquals(0, session.silentMode)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter set failure does not block shooting`() = runBlocking {
        val session = FakeIntervalSession().apply {
            silentMode = 0
            setSilentModeThrow = IOException("set failed")
        }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            assertNull(done.error)
            assertEquals(1, session.count(NkOps.InitiateOpenCaptureV))
            assertEquals(0, session.silentMode)
        } finally {
            controller.cancel()
        }
    }

    @Test
    fun `electronic shutter restore failure does not alter terminal state`() = runBlocking {
        val session = FakeIntervalSession().apply { silentMode = 0 }
        val controller = newController(session, electronicShutter = true)
        try {
            controller.start()
            awaitProgress(controller) { it.phase == IntervalShootingPhase.SHOOTING }
            awaitCondition { session.count(NkOps.SetDevicePropValueEx) == 1 }
            assertEquals(1, session.silentMode)
            session.setSilentModeCode = NkOps.GENERAL_ERROR
            session.scheduleEventAfter(0L, NkOps.OPEN_CAPTURE_COMPLETE, listOf(0xADL, 0L))
            val done = awaitProgress(controller) { it.phase == IntervalShootingPhase.COMPLETED }
            awaitCondition { session.count(NkOps.SetDevicePropValueEx) == 2 }
            assertEquals(done, controller.progress.value)
            assertEquals(IntervalShootingPhase.COMPLETED, controller.progress.value.phase)
            assertNull(controller.progress.value.error)
            assertEquals(1, session.silentMode)
        } finally {
            controller.cancel()
        }
    }
}

private const val SILENT_MODE_PROPERTY = 0x0001D011

private fun nowRealMs(): Long = System.nanoTime() / 1_000_000L

private fun encodeOpenCaptureInfo(condition: Int, shots: Long, timeSec: Long): ByteArray =
    ByteBuffer.allocate(12)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort(100.toShort())
        .putShort(condition.toShort())
        .putInt(shots.toInt())
        .putInt(timeSec.toInt())
        .array()

private fun encodeEvents(events: List<Pair<Int, List<Long>>>): ByteArray {
    val size = 4 + events.sumOf { 4 + it.second.size * 4 }
    val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    buffer.putInt(events.size)
    for ((code, params) in events) {
        buffer.putShort(code.toShort())
        buffer.putShort(params.size.toShort())
        for (param in params) {
            buffer.putInt(param.toInt())
        }
    }
    return buffer.array()
}
