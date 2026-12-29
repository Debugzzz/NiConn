package com.niconn.tools.bulb

import com.niconn.protocol.CommandResponse
import com.niconn.protocol.DevicePropValueCodec
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.PropSpecs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BulbCameraControllerTest {
    private class FakeSession : PtpIpSession() {
        data class Cmd(val opcode: Int, val params: List<Int>)

        val events = mutableListOf<String>()
        val commands = mutableListOf<Cmd>()
        val propWrites = mutableListOf<Pair<Int, Long>>()
        val props = mutableMapOf<Int, Long>(
            PropSpecs.EXPOSURE_MODE.code to BulbFormat.MODE_A,
            PropSpecs.SHUTTER.code to 10_000L,
            PropSpecs.SHUTTER_SPEED.code to 0x0001000AL,
        )
        val failingReads = mutableSetOf<Int>()
        val failingWrites = mutableMapOf<Int, Int>()
        var initiateCode = NkOps.OK
        var terminateCode = NkOps.OK
        val deviceReadyQueue = ArrayDeque<Int>()
        var deviceReadyOverride: Int? = null
        val throwOnOpcode = mutableMapOf<Int, Throwable>()
        private var exposing = false

        override suspend fun sendCommand(opcode: Int, params: List<Int>): CommandResponse {
            throwOnOpcode.remove(opcode)?.let { throw it }
            if (opcode == NkOps.GetDevicePropValue) {
                val code = params.firstOrNull() ?: 0
                events += "read:${code.toString(16)}"
                if (code in failingReads) {
                    return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                }
                val value = props[code]
                    ?: return CommandResponse(NkOps.DEVICE_PROP_NOT_SUPPORTED, 0, 0)
                val data = if (code == PropSpecs.EXPOSURE_MODE.code) {
                    DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT16, value)
                } else {
                    DevicePropValueCodec.encode(DevicePropValueCodec.TYPE_UINT32, value)
                }
                return CommandResponse(NkOps.OK, 0, 0, data = data)
            }
            events += "cmd:${opcode.toString(16)}(${params.joinToString(",")})"
            commands += Cmd(opcode, params)
            return when (opcode) {
                NkOps.DeviceReady -> {
                    val override = deviceReadyOverride
                    val code = when {
                        override != null -> override
                        deviceReadyQueue.isNotEmpty() -> deviceReadyQueue.removeFirst()
                        exposing -> NkOps.BULB_RELEASE_BUSY
                        else -> NkOps.OK
                    }
                    CommandResponse(code, 0, 0)
                }
                NkOps.InitiateCaptureRecInMedia -> {
                    if (initiateCode == NkOps.OK) exposing = true
                    CommandResponse(initiateCode, 0, 0)
                }
                NkOps.TerminateCapture -> {
                    if (terminateCode == NkOps.OK ||
                        terminateCode == NkOps.CAPTURE_ALREADY_TERMINATED
                    ) {
                        exposing = false
                    }
                    CommandResponse(terminateCode, 0, 0)
                }
                else -> CommandResponse(NkOps.OK, 0, 0)
            }
        }

        override suspend fun sendCommandWithData(
            opcode: Int,
            params: List<Int>,
            data: ByteArray,
        ): CommandResponse {
            throwOnOpcode.remove(opcode)?.let { throw it }
            val code = params.firstOrNull() ?: 0
            val value = if (code == PropSpecs.EXPOSURE_MODE.code) {
                DevicePropValueCodec.decodeUInt16(data).toLong()
            } else {
                DevicePropValueCodec.decodeUInt32(data)
            }
            events += "write:${code.toString(16)}=$value"
            propWrites += code to value
            val remainingFailures = failingWrites[code] ?: 0
            if (remainingFailures > 0) {
                failingWrites[code] = remainingFailures - 1
                return CommandResponse(NkOps.DEVICE_BUSY, 0, 0)
            }
            props[code] = value
            return CommandResponse(NkOps.OK, 0, 0)
        }

        fun commandCount(opcode: Int): Int = commands.count { it.opcode == opcode }

        fun commandParams(opcode: Int): List<List<Int>> =
            commands.filter { it.opcode == opcode }.map { it.params }
    }

    private class FakeTimeline {
        var nowMs: Long = 0L
        var sleeps: Int = 0

        fun clock(): Long = nowMs

        suspend fun sleep(ms: Long) {
            sleeps++
            if (ms > 0L) nowMs += ms
        }
    }

    private fun newController(
        session: FakeSession,
        timeline: FakeTimeline = FakeTimeline(),
        pollIntervalMs: Long = 10L,
        startTimeoutMs: Long = 100L,
        stopReadyTimeoutMs: Long = 100L,
    ): BulbCameraController = BulbCameraController(
        session = session,
        pollIntervalMs = pollIntervalMs,
        startTimeoutMs = startTimeoutMs,
        stopReadyTimeoutMs = stopReadyTimeoutMs,
        clock = { timeline.clock() },
        sleeper = { ms -> timeline.sleep(ms) },
    )

    private suspend fun captureError(block: suspend () -> Unit): BulbCameraException? =
        try {
            block()
            null
        } catch (e: BulbCameraException) {
            e
        }

    @Test
    fun `start arms bulb and stop terminates and restores in order`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.DEVICE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val timeline = FakeTimeline()
        val controller = newController(session, timeline)

        val original = controller.startCapture()
        assertEquals(
            BulbCameraSnapshot(BulbFormat.MODE_A, 10_000L, 0x0001000AL),
            original,
        )
        assertTrue(controller.isCapturing)
        assertTrue(controller.isExposing)

        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.OK)
        controller.stopCapture()

        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(
            listOf(-1, 0),
            session.commandParams(NkOps.InitiateCaptureRecInMedia).single(),
        )
        assertEquals(listOf(0, 0), session.commandParams(NkOps.TerminateCapture).single())
        assertEquals(4, session.commandCount(NkOps.DeviceReady))
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
        assertEquals(
            listOf(
                "read:500e",
                "read:500d",
                "read:d100",
                "write:500e=1",
                "write:500d=4294967295",
                "write:d100=4294967295",
                "cmd:9207(-1,0)",
                "cmd:90c8()",
                "cmd:90c8()",
                "cmd:920c(0,0)",
                "cmd:90c8()",
                "cmd:90c8()",
                "write:500d=10000",
                "write:d100=65546",
                "write:500e=3",
            ),
            session.events,
        )
        assertTrue(timeline.sleeps in 1..4)
    }

    @Test
    fun `device ready continues on busy responses until bulb release busy`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.OK)
        session.deviceReadyQueue.addLast(NkOps.DEVICE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.SILENT_RELEASE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val controller = newController(session)

        controller.startCapture()
        assertTrue(controller.isExposing)
        assertEquals(4, session.commandCount(NkOps.DeviceReady))
        controller.stopCapture()
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
    }

    @Test
    fun `property write failure aborts before initiate and restores originals`() = runBlocking {
        val session = FakeSession()
        session.failingWrites[PropSpecs.SHUTTER.code] = 1
        val controller = newController(session)

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.WRITE_SHUTTER_FAILED, error?.error)
        assertEquals(0, session.commandCount(NkOps.InitiateCaptureRecInMedia))
        assertEquals(0, session.commandCount(NkOps.TerminateCapture))
        assertEquals(0, session.commandCount(NkOps.DeviceReady))
        assertFalse(controller.isCapturing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
        assertEquals(
            listOf(
                "write:500e=1",
                "write:500d=4294967295",
                "write:500d=10000",
                "write:d100=65546",
                "write:500e=3",
            ),
            session.events.drop(3),
        )
    }

    @Test
    fun `mode write failure aborts and restores originals`() = runBlocking {
        val session = FakeSession()
        session.failingWrites[PropSpecs.EXPOSURE_MODE.code] = 1
        val controller = newController(session)

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.WRITE_EXPOSURE_MODE_FAILED, error?.error)
        assertEquals(0, session.commandCount(NkOps.InitiateCaptureRecInMedia))
        assertEquals(0, session.commandCount(NkOps.TerminateCapture))
        assertFalse(controller.isCapturing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
    }

    @Test
    fun `initiate rejection fails without terminate and restores`() = runBlocking {
        val session = FakeSession()
        session.initiateCode = NkOps.DEVICE_BUSY
        val controller = newController(session)

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.INITIATE_REJECTED, error?.error)
        assertEquals(NkOps.DEVICE_BUSY, error?.responseCode)
        assertEquals(1, session.commandCount(NkOps.InitiateCaptureRecInMedia))
        assertEquals(0, session.commandCount(NkOps.TerminateCapture))
        assertEquals(0, session.commandCount(NkOps.DeviceReady))
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])

        controller.stopCapture()
        assertEquals(0, session.commandCount(NkOps.TerminateCapture))
    }

    @Test
    fun `device ready error terminates and restores`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.GENERAL_ERROR)
        val controller = newController(session)

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.DEVICE_READY_FAILED, error?.error)
        assertEquals(NkOps.GENERAL_ERROR, error?.responseCode)
        assertEquals(listOf(listOf(0, 0)), session.commandParams(NkOps.TerminateCapture))
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])

        controller.stopCapture()
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
    }

    @Test
    fun `device ready timeout terminates restores and does not hang`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyOverride = NkOps.DEVICE_BUSY
        val timeline = FakeTimeline()
        val controller = newController(
            session = session,
            timeline = timeline,
            pollIntervalMs = 10L,
            startTimeoutMs = 30L,
            stopReadyTimeoutMs = 20L,
        )

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.START_TIMEOUT, error?.error)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertEquals(1, session.commandCount(NkOps.InitiateCaptureRecInMedia))
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
        assertTrue(timeline.sleeps in 1..16)
        assertTrue(session.commandCount(NkOps.DeviceReady) in 1..8)
    }

    @Test
    fun `device ready exception terminates and restores`() = runBlocking {
        val session = FakeSession()
        session.throwOnOpcode[NkOps.DeviceReady] = IOException("connection closed")
        val controller = newController(session)

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.DEVICE_READY_FAILED, error?.error)
        assertTrue(error?.cause is IOException)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
    }

    @Test
    fun `cancellation during exposure still terminates and restores`() = runBlocking {
        val session = FakeSession()
        session.throwOnOpcode[NkOps.DeviceReady] = CancellationException("cancelled")
        val controller = newController(session)

        val thrown = try {
            controller.startCapture()
            null
        } catch (e: Throwable) {
            e
        }
        assertTrue(thrown is CancellationException)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
    }

    @Test
    fun `unreadable original property is skipped on restore`() = runBlocking {
        val session = FakeSession()
        session.failingReads += PropSpecs.SHUTTER_SPEED.code
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val controller = newController(session)

        val original = controller.startCapture()
        assertNull(original.shutterSpeed)
        assertEquals(BulbFormat.MODE_A, original.exposureMode)
        assertEquals(10_000L, original.shutter)

        val writesBeforeStop = session.propWrites.size
        controller.stopCapture()
        val restoreWrites = session.propWrites.drop(writesBeforeStop)
        assertEquals(
            listOf(
                PropSpecs.SHUTTER.code to 10_000L,
                PropSpecs.EXPOSURE_MODE.code to BulbFormat.MODE_A,
            ),
            restoreWrites,
        )
        assertFalse(restoreWrites.any { it.first == PropSpecs.SHUTTER_SPEED.code })
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
    }

    @Test
    fun `stop waits for camera ready and repeated stop is idempotent`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val controller = newController(session)
        controller.startCapture()
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        session.deviceReadyQueue.addLast(NkOps.OK)

        controller.stopCapture()

        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertEquals(4, session.commandCount(NkOps.DeviceReady))
        val terminateIndex = session.events.indexOf("cmd:920c(0,0)")
        val lastReadyIndex = session.events.indexOfLast { it == "cmd:90c8()" }
        val firstRestoreIndex = session.events.indexOf("write:500d=10000")
        assertTrue(terminateIndex in 0 until lastReadyIndex)
        assertTrue(lastReadyIndex < firstRestoreIndex)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])

        val eventCount = session.events.size
        val writeCount = session.propWrites.size
        controller.stopCapture()
        assertEquals(eventCount, session.events.size)
        assertEquals(writeCount, session.propWrites.size)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
    }

    @Test
    fun `stop ready polling timeout still restores without throwing`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val timeline = FakeTimeline()
        val controller = newController(
            session = session,
            timeline = timeline,
            pollIntervalMs = 10L,
            startTimeoutMs = 50L,
            stopReadyTimeoutMs = 20L,
        )
        controller.startCapture()
        repeat(50) { session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY) }

        controller.stopCapture()

        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
        assertEquals(4, session.commandCount(NkOps.DeviceReady))
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])
    }

    @Test
    fun `terminate failure still restores and subsequent stop is noop`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val controller = newController(session)
        controller.startCapture()
        session.terminateCode = NkOps.GENERAL_ERROR

        val error = captureError { controller.stopCapture() }
        assertEquals(BulbCameraError.TERMINATE_FAILED, error?.error)
        assertEquals(NkOps.GENERAL_ERROR, error?.responseCode)
        assertFalse(controller.isCapturing)
        assertFalse(controller.isExposing)
        assertEquals(BulbFormat.MODE_A, session.props[PropSpecs.EXPOSURE_MODE.code])
        assertEquals(10_000L, session.props[PropSpecs.SHUTTER.code])
        assertEquals(0x0001000AL, session.props[PropSpecs.SHUTTER_SPEED.code])

        val eventCount = session.events.size
        val writeCount = session.propWrites.size
        controller.stopCapture()
        assertEquals(eventCount, session.events.size)
        assertEquals(writeCount, session.propWrites.size)
        assertEquals(1, session.commandCount(NkOps.TerminateCapture))
    }

    @Test
    fun `second start while active is rejected`() = runBlocking {
        val session = FakeSession()
        session.deviceReadyQueue.addLast(NkOps.BULB_RELEASE_BUSY)
        val controller = newController(session)
        controller.startCapture()
        val writesBefore = session.propWrites.size

        val error = captureError { controller.startCapture() }
        assertEquals(BulbCameraError.ALREADY_ACTIVE, error?.error)
        assertTrue(controller.isExposing)
        assertEquals(writesBefore, session.propWrites.size)

        controller.stopCapture()
        assertFalse(controller.isCapturing)
    }
}
