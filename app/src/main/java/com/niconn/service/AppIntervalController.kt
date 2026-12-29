package com.niconn.service

import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.protocol.CommandResponse
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppIntervalPhase {
    IDLE,
    PREPARING,
    WAITING,
    CAPTURING,
    PAUSED,
    COMPLETED,
    STOPPED,
    ERROR;

    val isActive: Boolean
        get() = this == PREPARING || this == WAITING || this == CAPTURING
    val isOngoing: Boolean
        get() = isActive || this == PAUSED
}

data class AppIntervalProgress(
    val phase: AppIntervalPhase = AppIntervalPhase.IDLE,
    val shotsTaken: Int = 0,
    val totalShots: Int = 0,
    val intervalMs: Long = 0L,
    val msUntilNextShot: Long = 0L,
    val elapsedMs: Long = 0L,
    val remainingMs: Long = 0L,
    val startedAtWallMs: Long = 0L,
    val error: String? = null,
)

/**
 * App 控制的单张间隔拍摄控制器：
 *
 * - 按 [intervalMs] 的 start-to-start 节奏逐张触发相机拍摄
 *   （InitiateCaptureRecInMedia [-1, 0] + DeviceReady 轮询）；
 * - 可选首张前一次性预对焦（StartLiveView + DeviceReady + AfDrive + DeviceReady）；
 * - 支持暂停/恢复（冻结倒计时与已用时间）、停止、失败后从下一张重试；
 * - 不生成视频、不下载照片，只驱动相机拍照并维护进度。
 */
class AppIntervalController(
    private val session: PtpIpSession,
    val intervalMs: Long,
    val totalShots: Int,
    private val preFocus: Boolean = false,
    private val electronicShutter: Boolean = false,
    private val tickMs: Long = 50L,
    private val deviceReadyPollMs: Long = 100L,
    private val captureReadyTimeoutMs: Long = 10_000L,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    init {
        require(intervalMs > 0) { "intervalMs must be > 0" }
        require(totalShots > 0) { "totalShots must be > 0" }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val _progress = MutableStateFlow(AppIntervalProgress())
    val progress: StateFlow<AppIntervalProgress> = _progress

    @Volatile private var running = false
    @Volatile private var started = false
    @Volatile private var stopRequested = false
    @Volatile private var generation = 0L

    private var loopJob: Job? = null
    private var paused = false
    private var pauseRequested = false
    private var preFocusDone = false
    private var resumeDeferred: CompletableDeferred<Unit>? = null

    // 以下计时字段仅在持有 lock 时读写。
    private var accumulatedElapsedMs = 0L
    private var segmentStartMono = 0L
    private var nextShotAtMono = 0L
    private var pauseStartedMono = 0L

    private sealed interface CaptureOutcome {
        data object Success : CaptureOutcome
        data class Failed(val message: String) : CaptureOutcome
        data object Cancelled : CaptureOutcome
    }

    /** 启动拍摄：同步写入初始进度并启动后台循环。仅首次调用生效。 */
    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
            generation += 1L
            val gen = generation
            running = true
            stopRequested = false
            paused = false
            pauseRequested = false
            preFocusDone = false
            resumeDeferred = null
            val mono = clock()
            val nowWall = System.currentTimeMillis()
            accumulatedElapsedMs = 0L
            segmentStartMono = mono
            nextShotAtMono = mono
            pauseStartedMono = 0L
            _progress.value = AppIntervalProgress(
                phase = if (preFocus) AppIntervalPhase.PREPARING else AppIntervalPhase.WAITING,
                shotsTaken = 0,
                totalShots = totalShots,
                intervalMs = intervalMs,
                msUntilNextShot = 0L,
                elapsedMs = 0L,
                remainingMs = remainingIntervalsMsLocked(0),
                startedAtWallMs = nowWall,
                error = null,
            )
            loopJob = scope.launch { runLoop(gen) }
        }
    }

    /** 暂停：等待中立即进入 PAUSED 并冻结倒计时/已用时间；拍摄/准备中则在本张结束后暂停。 */
    fun pause() {
        synchronized(lock) {
            if (!running || stopRequested) return
            val p = _progress.value
            if (paused || p.phase == AppIntervalPhase.PAUSED) return
            when (p.phase) {
                AppIntervalPhase.WAITING -> enterPausedLocked(clock())
                AppIntervalPhase.PREPARING,
                AppIntervalPhase.CAPTURING,
                -> pauseRequested = true
                else -> Unit
            }
        }
    }

    /** 恢复：从暂停时冻结的剩余间隔继续，暂停期间不计入 elapsed。 */
    fun resume() {
        synchronized(lock) {
            if (!running || stopRequested) return
            if (paused) {
                val now = clock()
                val pausedDuration = (now - pauseStartedMono).coerceAtLeast(0L)
                paused = false
                pauseRequested = false
                nextShotAtMono += pausedDuration
                segmentStartMono = now
                val deferred = resumeDeferred
                resumeDeferred = null
                deferred?.complete(Unit)
                val p = _progress.value
                val msUntil = (nextShotAtMono - now).coerceAtLeast(0L)
                _progress.value = p.copy(
                    phase = AppIntervalPhase.WAITING,
                    shotsTaken = p.shotsTaken,
                    totalShots = totalShots,
                    intervalMs = intervalMs,
                    msUntilNextShot = msUntil,
                    elapsedMs = accumulatedElapsedMs,
                    remainingMs = msUntil + remainingIntervalsMsLocked(p.shotsTaken),
                    error = null,
                )
            } else if (pauseRequested) {
                pauseRequested = false
            }
        }
    }

    /** 失败后继续：保留已拍张数与已用时间，从下一张立即重试。 */
    fun retry() {
        synchronized(lock) {
            if (!started || running || stopRequested) return
            val p = _progress.value
            if (p.phase != AppIntervalPhase.ERROR) return
            generation += 1L
            val gen = generation
            running = true
            paused = false
            pauseRequested = false
            stopRequested = false
            resumeDeferred = null
            val now = clock()
            val shots = p.shotsTaken.coerceIn(0, totalShots)
            accumulatedElapsedMs = p.elapsedMs.coerceAtLeast(0L)
            segmentStartMono = now
            nextShotAtMono = now
            pauseStartedMono = 0L
            _progress.value = p.copy(
                phase = AppIntervalPhase.WAITING,
                shotsTaken = shots,
                totalShots = totalShots,
                intervalMs = intervalMs,
                msUntilNextShot = 0L,
                elapsedMs = accumulatedElapsedMs,
                remainingMs = remainingIntervalsMsLocked(shots),
                error = null,
            )
            loopJob = scope.launch { runLoop(gen) }
        }
    }

    /**
     * 停止：线程安全且幂等。取消剩余拍摄，保留已拍张数；
     * 已完成（COMPLETED）保持完成态，其余（含 ERROR）转为 STOPPED 并清空错误。
     */
    fun stop() {
        var job: Job? = null
        synchronized(lock) {
            if (!started) return
            val p = _progress.value
            if (p.phase == AppIntervalPhase.IDLE) return
            job = loopJob
            loopJob = null
            val now = clock()
            val wasRunning = running
            val wasPaused = paused
            val elapsedAtStop = when {
                p.phase == AppIntervalPhase.ERROR -> p.elapsedMs
                p.phase == AppIntervalPhase.COMPLETED -> p.elapsedMs
                wasPaused -> accumulatedElapsedMs
                wasRunning -> activeElapsedAtLocked(now)
                else -> p.elapsedMs
            }
            generation += 1L
            stopRequested = true
            running = false
            paused = false
            pauseRequested = false
            val deferred = resumeDeferred
            resumeDeferred = null
            deferred?.complete(Unit)
            if (p.phase != AppIntervalPhase.COMPLETED && p.phase != AppIntervalPhase.STOPPED) {
                _progress.value = p.copy(
                    phase = AppIntervalPhase.STOPPED,
                    elapsedMs = elapsedAtStop.coerceAtLeast(0L),
                    msUntilNextShot = 0L,
                    remainingMs = 0L,
                    error = null,
                )
            }
        }
        job?.cancel()
    }

    private fun activeElapsedAtLocked(now: Long): Long {
        val delta = (now - segmentStartMono).coerceAtLeast(0L)
        return accumulatedElapsedMs + delta
    }

    /** 当前张拍完后，后续剩余间隔总时长（shots 为已拍张数）。 */
    private fun remainingIntervalsMsLocked(shotsTaken: Int): Long {
        val remainingIntervals = (totalShots - shotsTaken - 1).coerceAtLeast(0)
        return remainingIntervals.toLong() * intervalMs
    }

    private fun isCurrentRunLocked(gen: Long): Boolean =
        running && !stopRequested && generation == gen

    private fun isCurrentRun(gen: Long): Boolean =
        running && !stopRequested && generation == gen

    private fun enterPausedLocked(now: Long) {
        if (paused) return
        val p = _progress.value
        val elapsed = activeElapsedAtLocked(now)
        accumulatedElapsedMs = elapsed
        paused = true
        pauseRequested = false
        pauseStartedMono = now
        resumeDeferred = CompletableDeferred()
        val msUntil = (nextShotAtMono - now).coerceAtLeast(0L)
        _progress.value = p.copy(
            phase = AppIntervalPhase.PAUSED,
            shotsTaken = p.shotsTaken,
            totalShots = totalShots,
            intervalMs = intervalMs,
            msUntilNextShot = msUntil,
            elapsedMs = elapsed,
            remainingMs = msUntil + remainingIntervalsMsLocked(p.shotsTaken),
            error = null,
        )
    }

    private suspend fun runLoop(gen: Long) {
        var shots = 0
        synchronized(lock) {
            if (!isCurrentRunLocked(gen)) return
            shots = _progress.value.shotsTaken.coerceIn(0, totalShots)
        }
        var silentModeApplied = false
        var silentModeOriginal = 0
        try {
            if (electronicShutter) {
                val original = applyElectronicShutter(gen)
                if (original != null) {
                    silentModeOriginal = original
                    silentModeApplied = true
                }
            }
            if (preFocus && shots == 0) {
                var shouldPreFocus = false
                synchronized(lock) {
                    if (!isCurrentRunLocked(gen)) return
                    if (!preFocusDone) {
                        preFocusDone = true
                        shouldPreFocus = true
                    }
                }
                if (shouldPreFocus) {
                    preFocusOnce(gen)
                }
                synchronized(lock) {
                    if (!isCurrentRunLocked(gen)) return
                    val p = _progress.value
                    if (p.phase == AppIntervalPhase.PREPARING) {
                        val now = clock()
                        val elapsed = activeElapsedAtLocked(now)
                        val msUntil = (nextShotAtMono - now).coerceAtLeast(0L)
                        _progress.value = p.copy(
                            phase = AppIntervalPhase.WAITING,
                            shotsTaken = shots,
                            totalShots = totalShots,
                            intervalMs = intervalMs,
                            msUntilNextShot = msUntil,
                            elapsedMs = elapsed,
                            remainingMs = msUntil + remainingIntervalsMsLocked(shots),
                            error = null,
                        )
                    }
                }
            }

            while (true) {
                if (!waitAndBeginCapture(gen, shots)) return
                when (val outcome = captureOnce(gen)) {
                    CaptureOutcome.Cancelled -> return
                    is CaptureOutcome.Failed -> {
                        var applied = false
                        synchronized(lock) {
                            if (isCurrentRunLocked(gen)) {
                                running = false
                                pauseRequested = false
                                val now = clock()
                                val elapsed = activeElapsedAtLocked(now)
                                accumulatedElapsedMs = elapsed
                                val p = _progress.value
                                _progress.value = p.copy(
                                    phase = AppIntervalPhase.ERROR,
                                    shotsTaken = shots,
                                    totalShots = totalShots,
                                    intervalMs = intervalMs,
                                    msUntilNextShot = 0L,
                                    elapsedMs = elapsed,
                                    remainingMs = remainingIntervalsMsLocked(shots),
                                    error = outcome.message,
                                )
                                applied = true
                            }
                        }
                        if (applied) {
                            AppLog.d(TAG, "shot ${shots + 1}/$totalShots failed: ${outcome.message}")
                        }
                        return
                    }
                    CaptureOutcome.Success -> {
                        var loggedShot: Int? = null
                        var completed = false
                        synchronized(lock) {
                            if (!isCurrentRunLocked(gen)) return
                            shots += 1
                            val now = clock()
                            val elapsed = activeElapsedAtLocked(now)
                            val p = _progress.value
                            if (shots >= totalShots) {
                                running = false
                                pauseRequested = false
                                accumulatedElapsedMs = elapsed
                                _progress.value = p.copy(
                                    phase = AppIntervalPhase.COMPLETED,
                                    shotsTaken = shots,
                                    totalShots = totalShots,
                                    intervalMs = intervalMs,
                                    msUntilNextShot = 0L,
                                    elapsedMs = elapsed,
                                    remainingMs = 0L,
                                    error = null,
                                )
                                completed = true
                            } else {
                                val msUntil = (nextShotAtMono - now).coerceAtLeast(0L)
                                _progress.value = p.copy(
                                    phase = AppIntervalPhase.WAITING,
                                    shotsTaken = shots,
                                    totalShots = totalShots,
                                    intervalMs = intervalMs,
                                    msUntilNextShot = msUntil,
                                    elapsedMs = elapsed,
                                    remainingMs = msUntil + remainingIntervalsMsLocked(shots),
                                    error = null,
                                )
                            }
                            loggedShot = shots
                        }
                        AppLog.d(TAG, "shot $loggedShot/$totalShots captured")
                        if (completed) return
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            synchronized(lock) {
                if (isCurrentRunLocked(gen)) {
                    running = false
                    pauseRequested = false
                    val now = clock()
                    val elapsed = activeElapsedAtLocked(now)
                    accumulatedElapsedMs = elapsed
                    val p = _progress.value
                    _progress.value = p.copy(
                        phase = AppIntervalPhase.ERROR,
                        shotsTaken = p.shotsTaken,
                        totalShots = totalShots,
                        intervalMs = intervalMs,
                        msUntilNextShot = 0L,
                        elapsedMs = elapsed,
                        remainingMs = remainingIntervalsMsLocked(p.shotsTaken),
                        error = connectionLostMessage(e),
                    )
                }
            }
        } finally {
            if (silentModeApplied) {
                val original = silentModeOriginal
                withContext(NonCancellable) {
                    restoreElectronicShutter(original)
                }
            }
        }
    }

    /** 电子快门：读取 SilentMode，必要时切到 On(1)，返回需要恢复的原值；失败返回 null。 */
    private suspend fun applyElectronicShutter(gen: Long): Int? {
        if (!isCurrentRun(gen)) return null
        val readResponse = try {
            session.sendCommand(NkOps.GetDevicePropValueEx, listOf(SILENT_MODE_PROPERTY))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "electronic shutter read SilentMode failed: ${e.message}")
            return null
        }
        if (readResponse.code != NkOps.OK) {
            AppLog.d(
                TAG,
                "electronic shutter read SilentMode failed code=0x%04X".format(Locale.US, readResponse.code),
            )
            return null
        }
        if (readResponse.data.isEmpty()) {
            AppLog.d(TAG, "electronic shutter read SilentMode returned empty data")
            return null
        }
        val original = readResponse.data[0].toInt() and 0xFF
        if (original == 1) {
            AppLog.d(TAG, "electronic shutter already on")
            return null
        }
        if (!isCurrentRun(gen)) return null
        val setResponse = try {
            session.sendCommandWithData(
                NkOps.SetDevicePropValueEx,
                listOf(SILENT_MODE_PROPERTY),
                byteArrayOf(1),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "electronic shutter apply SilentMode=1 failed: ${e.message}")
            return null
        }
        if (setResponse.code != NkOps.OK) {
            AppLog.d(
                TAG,
                "electronic shutter apply SilentMode=1 failed code=0x%04X".format(Locale.US, setResponse.code),
            )
            return null
        }
        AppLog.d(TAG, "electronic shutter applied SilentMode=1 (original=$original)")
        return original
    }

    private suspend fun restoreElectronicShutter(original: Int) {
        try {
            val response = session.sendCommandWithData(
                NkOps.SetDevicePropValueEx,
                listOf(SILENT_MODE_PROPERTY),
                byteArrayOf(original.toByte()),
            )
            if (response.code == NkOps.OK) {
                AppLog.d(TAG, "electronic shutter restored SilentMode=$original")
            } else {
                AppLog.d(
                    TAG,
                    "electronic shutter restore SilentMode=$original failed code=0x%04X"
                        .format(Locale.US, response.code),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "electronic shutter restore SilentMode=$original failed: ${e.message}")
        }
    }

    /**
     * 等待下一张到点并切换到 CAPTURING。
     * 返回 true 表示已发出 CAPTURING，可调用 [captureOnce]；false 表示已停止/取消。
     */
    private suspend fun waitAndBeginCapture(gen: Long, shots: Int): Boolean {
        while (true) {
            var deferredToAwait: CompletableDeferred<Unit>? = null
            var waitMs = 0L
            var beginCapture = false
            synchronized(lock) {
                if (!isCurrentRunLocked(gen)) return false
                if (paused) {
                    deferredToAwait = resumeDeferred ?: CompletableDeferred<Unit>().also {
                        resumeDeferred = it
                    }
                } else if (pauseRequested) {
                    enterPausedLocked(clock())
                    deferredToAwait = resumeDeferred
                } else {
                    val now = clock()
                    val msUntil = (nextShotAtMono - now).coerceAtLeast(0L)
                    val elapsed = activeElapsedAtLocked(now)
                    val p = _progress.value
                    if (msUntil <= 0L) {
                        nextShotAtMono = now + intervalMs
                        _progress.value = p.copy(
                            phase = AppIntervalPhase.CAPTURING,
                            shotsTaken = shots,
                            totalShots = totalShots,
                            intervalMs = intervalMs,
                            msUntilNextShot = 0L,
                            elapsedMs = elapsed,
                            remainingMs = remainingIntervalsMsLocked(shots),
                            error = null,
                        )
                        beginCapture = true
                    } else {
                        if (p.phase == AppIntervalPhase.WAITING) {
                            val next = p.copy(
                                shotsTaken = shots,
                                totalShots = totalShots,
                                intervalMs = intervalMs,
                                msUntilNextShot = msUntil,
                                elapsedMs = elapsed,
                                remainingMs = msUntil + remainingIntervalsMsLocked(shots),
                                error = null,
                            )
                            if (next != p) _progress.value = next
                        }
                        waitMs = minOf(msUntil, tickMs.coerceAtLeast(1L))
                    }
                }
            }
            if (beginCapture) return true
            val deferred = deferredToAwait
            if (deferred != null) {
                deferred.await()
                if (!isCurrentRun(gen)) return false
            } else if (waitMs > 0L) {
                delay(waitMs)
            }
        }
    }

    private suspend fun captureOnce(gen: Long): CaptureOutcome {
        var busyRetries = 0
        while (true) {
            if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
            val response: CommandResponse = try {
                session.sendCommand(NkOps.InitiateCaptureRecInMedia, listOf(-1, 0))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
                AppLog.d(TAG, "InitiateCaptureRecInMedia failed: ${e.message}")
                return CaptureOutcome.Failed(connectionLostMessage(e))
            }
            if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
            if (response.code == NkOps.OK) break
            if (response.code == NkOps.DEVICE_BUSY && busyRetries < MAX_BUSY_RETRIES) {
                busyRetries += 1
                AppLog.d(TAG, "InitiateCaptureRecInMedia busy, retry $busyRetries/$MAX_BUSY_RETRIES")
                if (!delayForRun(deviceReadyPollMs.coerceAtLeast(0L), gen)) {
                    return CaptureOutcome.Cancelled
                }
                continue
            }
            return CaptureOutcome.Failed(captureRejectedMessage(response.code))
        }

        val startedAt = clock()
        val deadline = startedAt + captureReadyTimeoutMs.coerceAtLeast(0L)
        while (true) {
            if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
            val ready: CommandResponse = try {
                session.sendCommand(NkOps.DeviceReady)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
                AppLog.d(TAG, "DeviceReady failed: ${e.message}")
                return CaptureOutcome.Failed(connectionLostMessage(e))
            }
            if (!isCurrentRun(gen)) return CaptureOutcome.Cancelled
            when {
                ready.code == NkOps.OK -> return CaptureOutcome.Success
                isBusyCode(ready.code) -> {
                    val now = clock()
                    if (now >= deadline) return CaptureOutcome.Failed(captureTimeoutMessage())
                    val remaining = deadline - now
                    val sleep = minOf(deviceReadyPollMs.coerceAtLeast(1L), remaining)
                    if (!delayForRun(sleep, gen)) return CaptureOutcome.Cancelled
                }
                else -> {
                    AppLog.d(TAG, "DeviceReady failed code=0x%04X".format(Locale.US, ready.code))
                    return CaptureOutcome.Failed(captureReadyFailedMessage(ready.code))
                }
            }
        }
    }

    private suspend fun preFocusOnce(gen: Long) {
        if (!isCurrentRun(gen)) return
        // 1. StartLiveView：失败忽略。
        sendPrefocusCommand(gen, NkOps.StartLiveView, "StartLiveView")
        if (!isCurrentRun(gen)) return

        // 2. 等待相机空闲：最多 10 次 DeviceReady 轮询（仅 busy 时继续）。
        var waitAttempts = 0
        while (waitAttempts < PREFOCUS_WAIT_ATTEMPTS && isCurrentRun(gen)) {
            waitAttempts += 1
            val ready = sendPrefocusCommand(gen, NkOps.DeviceReady, "preFocus wait") ?: break
            if (!isBusyCode(ready.code)) break
            if (waitAttempts < PREFOCUS_WAIT_ATTEMPTS) {
                if (!delayForRun(deviceReadyPollMs.coerceAtLeast(0L), gen)) return
            }
        }
        if (!isCurrentRun(gen)) return

        // 3. AfDrive；仅 OK / DEVICE_BUSY 时进入对焦等待轮询。
        val af = sendPrefocusCommand(gen, NkOps.AfDrive, "AfDrive") ?: return
        if (af.code != NkOps.OK && af.code != NkOps.DEVICE_BUSY) {
            AppLog.d(TAG, "preFocus AfDrive rejected code=0x%04X".format(Locale.US, af.code))
            return
        }
        if (!isCurrentRun(gen)) return

        // 4. 对焦完成等待：最多 30 次 DeviceReady 轮询。
        var focusAttempts = 0
        while (focusAttempts < PREFOCUS_FOCUS_ATTEMPTS && isCurrentRun(gen)) {
            focusAttempts += 1
            val ready = sendPrefocusCommand(gen, NkOps.DeviceReady, "preFocus focus") ?: return
            when {
                ready.code == NkOps.OK -> {
                    AppLog.d(TAG, "preFocus ready after $focusAttempts attempts")
                    return
                }
                isBusyCode(ready.code) -> {
                    if (focusAttempts < PREFOCUS_FOCUS_ATTEMPTS) {
                        if (!delayForRun(deviceReadyPollMs.coerceAtLeast(0L), gen)) return
                    }
                }
                else -> {
                    AppLog.d(
                        TAG,
                        "preFocus DeviceReady failed code=0x%04X".format(Locale.US, ready.code),
                    )
                    return
                }
            }
        }
        if (isCurrentRun(gen)) {
            AppLog.d(TAG, "preFocus focus poll exhausted ($PREFOCUS_FOCUS_ATTEMPTS attempts)")
        }
    }

    private suspend fun sendPrefocusCommand(
        gen: Long,
        opcode: Int,
        label: String,
    ): CommandResponse? {
        if (!isCurrentRun(gen)) return null
        return try {
            val response = session.sendCommand(opcode)
            if (response.code != NkOps.OK) {
                AppLog.d(TAG, "preFocus $label code=0x%04X".format(Locale.US, response.code))
            }
            response
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "preFocus $label failed: ${e.message}")
            null
        }
    }

    private suspend fun delayForRun(ms: Long, gen: Long): Boolean {
        var left = ms.coerceAtLeast(0L)
        while (left > 0L) {
            if (!isCurrentRun(gen)) return false
            val step = minOf(left, DELAY_CHUNK_MS)
            delay(step)
            left -= step
        }
        return isCurrentRun(gen)
    }

    private fun isBusyCode(code: Int): Boolean =
        code == NkOps.DEVICE_BUSY || code == 0xA200 || code == 0xA201 || code == 0xA207

    private fun captureRejectedMessage(code: Int): String = String.format(
        Locale.US,
        AppLanguage.tr("相机拒绝拍摄（0x%04X）", "Camera rejected capture (0x%04X)"),
        code,
    )

    private fun captureReadyFailedMessage(code: Int): String = String.format(
        Locale.US,
        AppLanguage.tr(
            "等待相机完成拍摄失败（0x%04X）",
            "Camera failed to finish capture (0x%04X)",
        ),
        code,
    )

    private fun captureTimeoutMessage(): String =
        AppLanguage.tr("等待相机完成拍摄超时", "Timed out waiting for the camera to finish capture")

    private fun connectionLostMessage(error: Throwable): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        return AppLanguage.tr("与相机的连接中断：", "Connection to camera lost: ") + detail
    }

    private companion object {
        const val TAG = "APP_INTERVAL"
        const val MAX_BUSY_RETRIES = 5
        const val PREFOCUS_WAIT_ATTEMPTS = 10
        const val PREFOCUS_FOCUS_ATTEMPTS = 30
        const val DELAY_CHUNK_MS = 20L
        const val SILENT_MODE_PROPERTY = 0x0001D011
    }
}
