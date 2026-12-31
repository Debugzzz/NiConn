package com.niconn.service

import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.NkOps
import com.niconn.protocol.OpenCaptureCodec
import com.niconn.protocol.PtpIpSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToLong

enum class IntervalShootingPhase {
    IDLE,
    STARTING,
    SHOOTING,
    STOPPING,
    COMPLETED,
    STOPPED,
    ERROR;

    val isActive: Boolean get() = this == STARTING || this == SHOOTING || this == STOPPING
    val isOngoing: Boolean get() = isActive
    val isTerminal: Boolean get() = this == COMPLETED || this == STOPPED || this == ERROR
}

/** 相机菜单当前间隔拍摄配置（空闲时）或剩余进度（拍摄中时，由 GetOpenCaptureInfo 返回）。 */
data class IntervalPlanInfo(
    val totalShots: Int,
    val totalTimeSec: Long,
    val condition: Int = 0, // 0 Stop/idle, 1 interval timer active, 2 focus shift active
) {
    val active: Boolean get() = condition == 1

    /** 约每多少秒一张（仅作展示估算）：总时长 / 张数，四舍五入；无法计算返回 null。 */
    val estimatedIntervalSec: Long?
        get() {
            if (totalShots <= 0 || totalTimeSec <= 0L) return null
            return (totalTimeSec.toDouble() / totalShots.toDouble()).roundToLong()
        }
}

/** 读取相机当前间隔拍摄配置/状态（GetOpenCaptureInfo [1]）。连接失败/不支持返回 null。 */
suspend fun readIntervalPlan(session: PtpIpSession): IntervalPlanInfo? {
    val response = try {
        session.sendCommand(NkOps.GetOpenCaptureInfo, listOf(1))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return null
    }
    if (response.code != NkOps.OK) return null
    val info = OpenCaptureCodec.parseOpenCaptureInfo(response.data) ?: return null
    return IntervalPlanInfo(
        totalShots = info.numberOfShots.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        totalTimeSec = info.shootingTimeSec.coerceAtLeast(0L),
        condition = info.condition,
    )
}

data class IntervalShootingProgress(
    val phase: IntervalShootingPhase = IntervalShootingPhase.IDLE,
    val shotsTaken: Int = 0,
    val totalShots: Int = 0,
    val totalTimeSec: Long = 0L,
    /** 相机 GetOpenCaptureInfo 返回的剩余秒数；未知时为 null。 */
    val remainingTimeSec: Long? = null,
    val elapsedMs: Long = 0L,
    val remainingMs: Long = 0L,
    val startedAtWallMs: Long = 0L,
    val endFactor: Int? = null,
    val error: String? = null,
)

/**
 * Z50II 机内间隔拍摄控制器：
 *
 * - 只通过 InitiateOpenCaptureV / TerminateOpenCaptureV / GetOpenCaptureInfo / GetEventEx
 *   读取配置与进度并启停相机内置间隔拍摄，不修改相机菜单参数；
 * - 可选电子快门（[electronicShutter]）：启动前临时将 SilentMode 切为 On(1) 并在结束/停止/
 *   失败后恢复原值；相机菜单中的间隔拍摄参数仍不修改；
 * - 不扫描、不下载任何照片/视频；
 * - stop() 只标记并唤醒主循环，由主循环发送一次 TerminateOpenCaptureV，再等待
 *   OpenCaptureComplete 或超时；cancel()/abortForDisconnect() 不发送命令。
 */
class IntervalShootingController(
    private val session: PtpIpSession,
    private val eventPollMs: Long = 500L,
    private val progressTickMs: Long = 500L,
    private val openInfoPollMs: Long = 500L,
    private val startRetryMs: Long = 800L,
    private val maxStartRetries: Int = 4,
    private val stopTimeoutMs: Long = 8_000L,
    private val electronicShutter: Boolean = false,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
    private val wallClock: () -> Long = { System.currentTimeMillis() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val _progress = MutableStateFlow(IntervalShootingProgress())
    val progress: StateFlow<IntervalShootingProgress> = _progress

    private var startCalled = false
    @Volatile private var canceled = false
    @Volatile private var aborted = false
    @Volatile private var stopRequested = false
    @Volatile private var stopRequestedAtRealMs = 0L
    @Volatile private var startedAtMono = 0L
    private var monitorJob: Job? = null

    /** 启动拍摄：同步进入 STARTING，实际协商在独立协程中进行。 */
    fun start() {
        val wall = wallClock()
        val mono = clock()
        synchronized(lock) {
            if (startCalled || canceled || aborted) return
            startCalled = true
            startedAtMono = mono
            _progress.value = IntervalShootingProgress(
                phase = IntervalShootingPhase.STARTING,
                startedAtWallMs = wall,
            )
            monitorJob = scope.launch { runSession() }
        }
    }

    /**
     * 请求停止机内间隔拍摄：立即进入 STOPPING，主循环尽快发送一次
     * TerminateOpenCaptureV，并等待 OpenCaptureComplete 或超时。
     * IDLE / 终态 / 已取消时为空操作。
     */
    fun stop() {
        synchronized(lock) {
            if (canceled || aborted) return
            val current = _progress.value
            if (!startCalled || current.phase == IntervalShootingPhase.IDLE || current.phase.isTerminal) return
            if (!stopRequested) {
                stopRequestedAtRealMs = nowRealMs()
                stopRequested = true
            }
            if (current.phase != IntervalShootingPhase.STOPPING) {
                _progress.value = current.copy(phase = IntervalShootingPhase.STOPPING, error = null)
            }
        }
    }

    /** 取消本控制器所有后台协程，不再产生任何进度或命令副作用；不发送 Terminate。 */
    fun cancel() {
        var job: Job? = null
        synchronized(lock) {
            if (canceled) return
            canceled = true
            job = monitorJob
            monitorJob = null
        }
        job?.cancel()
        scope.cancel()
    }

    /**
     * 连接断开时的兜底终止：标记终态 ERROR（若尚未终态）与提示，
     * 取消监控，不尝试发送 Terminate（相机可能仍在机内拍摄）。
     */
    fun abortForDisconnect() {
        var job: Job? = null
        synchronized(lock) {
            aborted = true
            job = monitorJob
            monitorJob = null
            if (!canceled) {
                val current = _progress.value
                if (!current.phase.isTerminal) {
                    val elapsed = if (current.phase.isActive) {
                        maxOf(current.elapsedMs, elapsedNow())
                    } else {
                        current.elapsedMs
                    }
                    _progress.value = current.copy(
                        phase = IntervalShootingPhase.ERROR,
                        elapsedMs = elapsed,
                        error = disconnectAbortMessage(),
                    )
                }
            }
        }
        job?.cancel()
        scope.cancel()
    }

    private fun updateProgressLocked(transform: (IntervalShootingProgress) -> IntervalShootingProgress) {
        synchronized(lock) {
            if (canceled || aborted) return
            val current = _progress.value
            val next = transform(current)
            if (next != current) _progress.value = next
        }
    }

    private fun nowRealMs(): Long = System.nanoTime() / 1_000_000L

    private fun elapsedNow(): Long = (clock() - startedAtMono).coerceAtLeast(0L)

    private fun isClosed(): Boolean = canceled || aborted

    private suspend fun delayResponsive(totalMs: Long, stopSensitive: Boolean): Boolean {
        var left = totalMs.coerceAtLeast(0L)
        while (left > 0L) {
            if (isClosed()) return false
            if (stopSensitive && stopRequested) return false
            val step = minOf(left, CHUNK_MS)
            delay(step)
            left -= step
        }
        return !isClosed() && !(stopSensitive && stopRequested)
    }

    private fun emitActiveTick(observedAdds: Int, hasCameraInfo: Boolean) {
        val elapsed = elapsedNow()
        updateProgressLocked { p ->
            if (p.phase != IntervalShootingPhase.SHOOTING || stopRequested) {
                return@updateProgressLocked p
            }
            val elapsedMs = maxOf(p.elapsedMs, elapsed)
            val shots = if (hasCameraInfo) {
                p.shotsTaken
            } else {
                val estimate = timeBasedShots(elapsedMs, p.totalShots, p.totalTimeSec)
                val combined = maxOf(p.shotsTaken, observedAdds, estimate)
                if (p.totalShots > 0) combined.coerceAtMost(p.totalShots) else combined
            }
            val remainingMs = p.remainingTimeSec?.let { secondsToMs(it) } ?: when {
                p.totalTimeSec > 0L -> (secondsToMs(p.totalTimeSec) - elapsedMs).coerceAtLeast(0L)
                else -> p.remainingMs
            }
            p.copy(
                shotsTaken = shots,
                elapsedMs = elapsedMs,
                remainingMs = remainingMs,
            )
        }
    }

    private fun timeBasedShots(elapsedMs: Long, totalShots: Int, totalTimeSec: Long): Int {
        if (totalShots <= 0 || totalTimeSec <= 0L || elapsedMs <= 0L) return 0
        val estimate = (elapsedMs.toDouble() / 1000.0) *
            totalShots.toDouble() / totalTimeSec.toDouble()
        if (estimate.isNaN() || estimate <= 0.0) return 0
        return estimate.toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun secondsToMs(seconds: Long): Long {
        if (seconds <= 0L) return 0L
        return if (seconds > Long.MAX_VALUE / 1000L) Long.MAX_VALUE else seconds * 1000L
    }

    private sealed interface InitiateOutcome {
        data class Success(val response: CommandResponse) : InitiateOutcome
        data class Failure(val code: Int) : InitiateOutcome
        data class ConnectionLost(val error: Exception) : InitiateOutcome
        data object StoppedBeforeSuccess : InitiateOutcome
    }

    private suspend fun initiateWithRetry(): InitiateOutcome {
        var retries = 0
        val maxRetries = maxStartRetries.coerceAtLeast(0)
        while (true) {
            if (isClosed() || stopRequested) return InitiateOutcome.StoppedBeforeSuccess
            val response = try {
                session.sendCommand(NkOps.InitiateOpenCaptureV, listOf(1))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return InitiateOutcome.ConnectionLost(e)
            }
            if (isClosed()) return InitiateOutcome.StoppedBeforeSuccess
            if (response.code == NkOps.OK) return InitiateOutcome.Success(response)
            if (stopRequested) return InitiateOutcome.StoppedBeforeSuccess
            if (response.code == NkOps.DEVICE_BUSY && retries < maxRetries) {
                retries++
                AppLog.d(TAG, "InitiateOpenCaptureV busy, retry $retries/$maxRetries")
                if (!delayResponsive(startRetryMs, stopSensitive = true)) {
                    return InitiateOutcome.StoppedBeforeSuccess
                }
                continue
            }
            return InitiateOutcome.Failure(response.code)
        }
    }

    private suspend fun runSession() {
        var silentModeOriginal: Int? = null
        try {
            if (isClosed()) return
            if (stopRequested) {
                if (!isClosed()) finalizeStopped(null)
                return
            }
            if (electronicShutter) {
                val original = readSilentMode()
                if (original == 1) {
                    AppLog.d(TAG, "electronic shutter already on")
                } else if (original != null && !isClosed() && !stopRequested) {
                    silentModeOriginal = original
                    if (writeSilentMode(1, "apply")) {
                        AppLog.d(TAG, "electronic shutter applied SilentMode=1 (original=$original)")
                    }
                }
                if (isClosed()) return
                if (stopRequested) {
                    finalizeStopped(null)
                    return
                }
            }
            try {
                val drained = session.sendCommand(NkOps.GetEventEx, listOf(0))
                if (drained.code != NkOps.OK) {
                    AppLog.d(TAG, "drain stale events code=0x%04X".format(drained.code))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isClosed()) finalizeConnectionError()
                return
            }
            if (isClosed()) return
            if (stopRequested) {
                finalizeStopped(null)
                return
            }
            when (val initiate = initiateWithRetry()) {
                InitiateOutcome.StoppedBeforeSuccess -> {
                    if (!isClosed()) finalizeStopped(null)
                    return
                }
                is InitiateOutcome.Failure -> {
                    if (!isClosed()) {
                        if (stopRequested) finalizeStopped(null)
                        else finalizeStartError(initiate.code)
                    }
                    return
                }
                is InitiateOutcome.ConnectionLost -> {
                    if (!isClosed()) finalizeConnectionError()
                    return
                }
                is InitiateOutcome.Success -> {
                    val response = initiate.response
                    val initTxn = response.txn.toLong() and 0xFFFFFFFFL
                    val totalShots = (response.params.getOrNull(0) ?: 0L)
                        .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                    val totalTimeSec = (response.params.getOrNull(1) ?: 0L).coerceAtLeast(0L)
                    if (isClosed()) return
                    updateProgressLocked { p ->
                        if (p.phase.isTerminal) return@updateProgressLocked p
                        p.copy(
                            phase = if (stopRequested) {
                                IntervalShootingPhase.STOPPING
                            } else {
                                IntervalShootingPhase.SHOOTING
                            },
                            totalShots = totalShots,
                            totalTimeSec = totalTimeSec,
                            elapsedMs = maxOf(p.elapsedMs, elapsedNow()),
                            error = null,
                        )
                    }
                    runMonitor(initTxn, totalShots, totalTimeSec)
                    return
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isClosed()) finalizeConnectionError()
        } finally {
            val original = silentModeOriginal
            if (original != null && !aborted) {
                withContext(NonCancellable) {
                    restoreSilentMode(original)
                }
            }
        }
    }

    /** 读取 SilentMode Ex 属性（0x0001D011）；失败/空数据/异常只记录日志并返回 null。 */
    private suspend fun readSilentMode(): Int? {
        val response = try {
            session.sendCommand(NkOps.GetDevicePropValueEx, listOf(SILENT_MODE_PROPERTY))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "electronic shutter read SilentMode failed: ${e.message}")
            return null
        }
        if (response.code != NkOps.OK) {
            AppLog.d(
                TAG,
                "electronic shutter read SilentMode failed code=0x%04X".format(Locale.US, response.code),
            )
            return null
        }
        if (response.data.isEmpty()) {
            AppLog.d(TAG, "electronic shutter read SilentMode returned empty data")
            return null
        }
        return response.data[0].toInt() and 0xFF
    }

    /** 写入 SilentMode Ex 属性；失败/异常只记录日志并返回 false。 */
    private suspend fun writeSilentMode(value: Int, action: String): Boolean {
        val response = try {
            session.sendCommandWithData(
                NkOps.SetDevicePropValueEx,
                listOf(SILENT_MODE_PROPERTY),
                byteArrayOf(value.toByte()),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "electronic shutter $action SilentMode=$value failed: ${e.message}")
            return false
        }
        if (response.code != NkOps.OK) {
            AppLog.d(
                TAG,
                "electronic shutter $action SilentMode=$value failed code=0x%04X"
                    .format(Locale.US, response.code),
            )
            return false
        }
        return true
    }

    /** 恢复 SilentMode 原值；失败只记录日志，不抛异常。 */
    private suspend fun restoreSilentMode(original: Int) {
        if (writeSilentMode(original, "restore")) {
            AppLog.d(TAG, "electronic shutter restored SilentMode=$original")
        }
    }

    private data class EndEvent(val endFactor: Int)

    private sealed interface EventPoll {
        data class Ok(val added: Int, val completion: EndEvent?) : EventPoll
        data class ConnectionLost(val error: Exception) : EventPoll
    }

    private suspend fun pollEventsOnce(initTxn: Long): EventPoll {
        val response = try {
            session.sendCommand(NkOps.GetEventEx, listOf(0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return EventPoll.ConnectionLost(e)
        }
        if (response.code != NkOps.OK) {
            if (response.code != NkOps.DEVICE_BUSY) {
                AppLog.d(TAG, "GetEventEx code=0x%04X".format(response.code))
            }
            return EventPoll.Ok(0, null)
        }
        var added = 0
        var completion: EndEvent? = null
        for (event in OpenCaptureCodec.parseEvents(response.data)) {
            when (event.code) {
                NkOps.OBJECT_ADDED -> added++
                NkOps.OPEN_CAPTURE_COMPLETE -> {
                    val txn = event.params.getOrNull(0) ?: -1L
                    if (txn == initTxn) {
                        if (completion == null) {
                            val endFactor = event.params.getOrNull(1)?.toInt() ?: 0
                            completion = EndEvent(endFactor)
                        }
                    } else {
                        AppLog.d(TAG, "ignore OpenCaptureComplete txn=$txn expected=$initTxn")
                    }
                }
            }
        }
        return EventPoll.Ok(added, completion)
    }

    private suspend fun runMonitor(
        initTxn: Long,
        initialTotalShots: Int,
        initialTotalTimeSec: Long,
    ) {
        var totalShots = initialTotalShots
        var totalTimeSec = initialTotalTimeSec
        var observedAdds = 0
        var sawActiveCondition = false
        var hasCameraInfo = false
        var openInfoSupported = true
        var terminateSent = false
        var terminateAccepted = false
        var terminateError: String? = null

        val eventInterval = eventPollMs.coerceAtLeast(1L)
        val infoInterval = openInfoPollMs.coerceAtLeast(1L)
        val progressInterval = progressTickMs.coerceAtLeast(1L)

        var nextEventAt = 0L
        var nextInfoAt = 0L
        var nextProgressAt = nowRealMs() + progressInterval

        while (true) {
            if (isClosed()) return

            // 1. stop requested: send TerminateOpenCaptureV exactly once.
            if (stopRequested && !terminateSent) {
                if (isClosed()) return
                terminateSent = true
                val response = try {
                    session.sendCommand(NkOps.TerminateOpenCaptureV)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isClosed()) {
                        if (terminateAccepted) finalizeStopped(null)
                        else finalizeConnectionError()
                    }
                    return
                }
                if (isClosed()) return
                when (response.code) {
                    NkOps.OK, NkOps.CAPTURE_ALREADY_TERMINATED -> {
                        terminateAccepted = true
                        nextEventAt = 0L
                    }
                    else -> {
                        val message = terminateRejectedMessage(response.code)
                        terminateError = message
                        if (!isClosed()) finalizeError(message, null)
                        return
                    }
                }
            }
            if (isClosed()) return
            if (stopRequested && !terminateSent) continue

            val now = nowRealMs()

            // 2. event polling (ObjectAdded fallback + OpenCaptureComplete).
            if (now >= nextEventAt) {
                val poll = pollEventsOnce(initTxn)
                nextEventAt = nowRealMs() + eventInterval
                when (poll) {
                    is EventPoll.ConnectionLost -> {
                        if (!isClosed()) {
                            if (stopRequested) {
                                if (terminateAccepted) finalizeStopped(null)
                                else finalizeConnectionError()
                            } else {
                                finalizeConnectionError()
                            }
                        }
                        return
                    }
                    is EventPoll.Ok -> {
                        if (poll.added > 0) observedAdds += poll.added
                        val completion = poll.completion
                        if (completion != null) {
                            if (!isClosed()) {
                                finalizeEventCompletion(
                                    endFactor = completion.endFactor,
                                    observedAdds = observedAdds,
                                    totalShots = totalShots,
                                )
                            }
                            return
                        }
                    }
                }
            }
            if (isClosed()) return
            if (stopRequested && !terminateSent) continue

            // 3. stopping: wait for completion event or timeout, freezing snapshot.
            if (stopRequested) {
                val deadline = stopRequestedAtRealMs + stopTimeoutMs.coerceAtLeast(0L)
                if (nowRealMs() >= deadline) {
                    if (!isClosed()) {
                        if (terminateAccepted) {
                            finalizeStopped(null)
                        } else {
                            finalizeError(
                                terminateError ?: AppLanguage.tr(
                                    "停止拍摄超时",
                                    "Timed out stopping shooting",
                                ),
                                null,
                            )
                        }
                    }
                    return
                }
            } else {
                // 4. GetOpenCaptureInfo polling (immediately after start, then every interval).
                if (openInfoSupported && now >= nextInfoAt) {
                    val infoResult = try {
                        session.sendCommand(NkOps.GetOpenCaptureInfo, listOf(1))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!isClosed()) finalizeConnectionError()
                        return
                    }
                    nextInfoAt = nowRealMs() + infoInterval
                    if (isClosed()) return
                    if (stopRequested) continue
                    if (infoResult.code == NkOps.OK) {
                        val info = OpenCaptureCodec.parseOpenCaptureInfo(infoResult.data)
                        if (info == null) {
                            openInfoSupported = false
                        } else if (info.condition == OpenCaptureCodec.CONDITION_INTERVAL_TIMER) {
                            sawActiveCondition = true
                            hasCameraInfo = true
                            val remainingShots = info.numberOfShots
                                .coerceIn(0L, Int.MAX_VALUE.toLong())
                                .toInt()
                            if (totalShots <= 0) {
                                val derived = maxOf(remainingShots, observedAdds)
                                if (derived > 0) totalShots = derived
                            }
                            val computedShots = if (totalShots > 0) {
                                (totalShots - remainingShots).coerceIn(0, totalShots)
                            } else {
                                observedAdds
                            }
                            val remainingSec = info.shootingTimeSec.coerceAtLeast(0L)
                            val remainingMs = secondsToMs(remainingSec)
                            val elapsed = elapsedNow()
                            updateProgressLocked { p ->
                                if (p.phase.isTerminal) return@updateProgressLocked p
                                val monotonicShots = if (totalShots > 0) {
                                    maxOf(p.shotsTaken, computedShots).coerceAtMost(totalShots)
                                } else {
                                    maxOf(p.shotsTaken, computedShots)
                                }
                                p.copy(
                                    shotsTaken = monotonicShots,
                                    totalShots = if (totalShots > 0) totalShots else p.totalShots,
                                    totalTimeSec = if (totalTimeSec > 0L) totalTimeSec else p.totalTimeSec,
                                    remainingTimeSec = remainingSec,
                                    remainingMs = remainingMs,
                                    elapsedMs = maxOf(p.elapsedMs, elapsed),
                                )
                            }
                        } else if (
                            info.condition == OpenCaptureCodec.CONDITION_STOP &&
                            sawActiveCondition
                        ) {
                            // Camera stopped on its own (condition back to 0): check events once.
                            when (val poll = pollEventsOnce(initTxn)) {
                                is EventPoll.ConnectionLost -> {
                                    if (!isClosed()) finalizeConnectionError()
                                    return
                                }
                                is EventPoll.Ok -> {
                                    if (poll.added > 0) observedAdds += poll.added
                                    val completion = poll.completion
                                    if (!isClosed()) {
                                        if (completion != null) {
                                            finalizeEventCompletion(
                                                endFactor = completion.endFactor,
                                                observedAdds = observedAdds,
                                                totalShots = totalShots,
                                            )
                                        } else {
                                            finalizeConditionStopped(observedAdds, totalShots)
                                        }
                                    }
                                    return
                                }
                            }
                        }
                    } else {
                        openInfoSupported = false
                        if (infoResult.code != NkOps.DEVICE_BUSY) {
                            AppLog.d(TAG, "GetOpenCaptureInfo code=0x%04X".format(infoResult.code))
                        }
                    }
                }
                if (isClosed()) return
                if (stopRequested && !terminateSent) continue

                // 5. periodic progress tick.
                val tickNow = nowRealMs()
                if (tickNow >= nextProgressAt) {
                    nextProgressAt = tickNow + progressInterval
                    emitActiveTick(observedAdds, hasCameraInfo)
                }
                if (isClosed()) return
                if (stopRequested && !terminateSent) continue
            }

            // 6. sleep in small chunks, waking for the next due action or stop deadline.
            val sleepNow = nowRealMs()
            val nextDue = if (stopRequested) {
                val deadline = stopRequestedAtRealMs + stopTimeoutMs.coerceAtLeast(0L)
                minOf(nextEventAt, deadline)
            } else {
                var next = minOf(nextEventAt, nextProgressAt)
                if (openInfoSupported) next = minOf(next, nextInfoAt)
                next
            }
            val sleepMs = (nextDue - sleepNow).coerceAtLeast(1L).coerceAtMost(CHUNK_MS)
            delay(sleepMs)
        }
    }

    private fun finalizeEventCompletion(
        endFactor: Int,
        observedAdds: Int,
        totalShots: Int,
    ) {
        updateProgressLocked { p ->
            if (p.phase.isTerminal) return@updateProgressLocked p
            val elapsed = maxOf(p.elapsedMs, elapsedNow())
            if (stopRequested) {
                p.copy(
                    phase = IntervalShootingPhase.STOPPED,
                    elapsedMs = elapsed,
                    endFactor = endFactor,
                    error = null,
                )
            } else if (endFactor == 0) {
                val shots = if (totalShots > 0) totalShots else observedAdds
                p.copy(
                    phase = IntervalShootingPhase.COMPLETED,
                    shotsTaken = shots,
                    totalShots = if (totalShots > 0) totalShots else p.totalShots,
                    remainingTimeSec = 0L,
                    remainingMs = 0L,
                    elapsedMs = elapsed,
                    endFactor = endFactor,
                    error = null,
                )
            } else {
                p.copy(
                    phase = IntervalShootingPhase.ERROR,
                    elapsedMs = elapsed,
                    endFactor = endFactor,
                    error = endFactorMessage(endFactor),
                )
            }
        }
    }

    private fun finalizeConditionStopped(observedAdds: Int, totalShots: Int) {
        updateProgressLocked { p ->
            if (p.phase.isTerminal) return@updateProgressLocked p
            val elapsed = maxOf(p.elapsedMs, elapsedNow())
            if (stopRequested) {
                p.copy(
                    phase = IntervalShootingPhase.STOPPED,
                    elapsedMs = elapsed,
                    error = null,
                )
            } else {
                val shots = if (totalShots > 0) totalShots else observedAdds
                p.copy(
                    phase = IntervalShootingPhase.COMPLETED,
                    shotsTaken = shots,
                    totalShots = if (totalShots > 0) totalShots else p.totalShots,
                    remainingTimeSec = 0L,
                    remainingMs = 0L,
                    elapsedMs = elapsed,
                    endFactor = null,
                    error = null,
                )
            }
        }
    }

    private fun finalizeStopped(endFactor: Int?) {
        updateProgressLocked { p ->
            if (p.phase.isTerminal) return@updateProgressLocked p
            p.copy(
                phase = IntervalShootingPhase.STOPPED,
                elapsedMs = maxOf(p.elapsedMs, elapsedNow()),
                endFactor = endFactor ?: p.endFactor,
                error = null,
            )
        }
    }

    private fun finalizeError(message: String, endFactor: Int?) {
        updateProgressLocked { p ->
            if (p.phase.isTerminal) return@updateProgressLocked p
            p.copy(
                phase = IntervalShootingPhase.ERROR,
                elapsedMs = maxOf(p.elapsedMs, elapsedNow()),
                endFactor = endFactor ?: p.endFactor,
                error = message,
            )
        }
    }

    private fun finalizeStartError(code: Int) {
        finalizeError(startRejectedMessage(code), null)
    }

    private fun finalizeConnectionError() {
        finalizeError(connectionLostMessage(), null)
    }

    private fun startRejectedMessage(code: Int): String {
        val base = String.format(
            Locale.US,
            AppLanguage.tr("相机拒绝启动（0x%04X）", "Camera rejected start (0x%04X)"),
            code,
        )
        val hint = when (code) {
            NkOps.ACCESS_DENIED -> AppLanguage.tr(
                "：当前拍摄条件不允许（如 HDR、包围曝光、Bulb、镜头回缩等）",
                ": current shooting settings do not allow it (e.g. HDR, bracketing, Bulb, or lens retracting)",
            )
            NkOps.STORE_FULL -> AppLanguage.tr(
                "：存储卡空间不足",
                ": memory card is full",
            )
            NkOps.STORE_READ_ONLY -> AppLanguage.tr(
                "：存储卡已锁定（只读）",
                ": memory card is locked (read-only)",
            )
            NkOps.STORE_NOT_AVAILABLE -> AppLanguage.tr(
                "：存储卡不可用（未插卡、正在初始化或电量不足）",
                ": memory card unavailable (no card, initializing, or battery low)",
            )
            NkOps.DEVICE_BUSY -> AppLanguage.tr("：相机忙碌", ": camera is busy")
            else -> ""
        }
        return base + hint
    }

    private fun terminateRejectedMessage(code: Int): String = String.format(
        Locale.US,
        AppLanguage.tr("相机拒绝停止（0x%04X）", "Camera rejected stop (0x%04X)"),
        code,
    )

    private fun endFactorMessage(endFactor: Int): String {
        val unsigned = endFactor.toLong() and 0xFFFFFFFFL
        return when (endFactor) {
            1 -> String.format(
                Locale.US,
                AppLanguage.tr(
                    "拍摄中止：存储卡已满（结束原因 0x%08X）",
                    "Shooting stopped: memory card is full (end factor 0x%08X)",
                ),
                unsigned,
            )
            2 -> String.format(
                Locale.US,
                AppLanguage.tr(
                    "拍摄中止：相机缓存（SDRAM）已满（结束原因 0x%08X）",
                    "Shooting stopped: camera SDRAM is full (end factor 0x%08X)",
                ),
                unsigned,
            )
            -1 -> String.format(
                Locale.US,
                AppLanguage.tr(
                    "拍摄中止：其他原因（结束原因 0x%08X）",
                    "Shooting stopped: other reason (end factor 0x%08X)",
                ),
                unsigned,
            )
            else -> String.format(
                Locale.US,
                AppLanguage.tr(
                    "拍摄中止：未知原因（结束原因 0x%08X）",
                    "Shooting stopped: unknown reason (end factor 0x%08X)",
                ),
                unsigned,
            )
        }
    }

    private fun connectionLostMessage(): String = AppLanguage.tr(
        "与相机的连接中断，相机可能仍在间隔拍摄，请检查相机",
        "Camera connection lost. The camera may still be shooting interval shots; check the camera",
    )

    private fun disconnectAbortMessage(): String = connectionLostMessage()

    private companion object {
        const val TAG = "INTERVAL_SHOOT"
        const val CHUNK_MS = 20L
        const val SILENT_MODE_PROPERTY = 0x0001D011
    }
}
