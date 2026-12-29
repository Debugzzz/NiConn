package com.niconn.tools.bulb

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

enum class BulbTimerPhase {
    IDLE,
    STARTING,
    RUNNING,
    STOPPING,
    COMPLETED,
    STOPPED,
    ERROR;

    val isActive: Boolean
        get() = this == STARTING || this == RUNNING || this == STOPPING
}

data class BulbTimerUiState(
    // 相机状态
    val connected: Boolean = false,
    val modeRaw: Long? = null,
    val modeLabel: String = "--",
    val shutterRaw: Long? = null,
    val shutterLabel: String = "--",
    val remainingExposureSec: Long? = null,
    val cameraReadError: String? = null,
    // 计时状态
    val phase: BulbTimerPhase = BulbTimerPhase.IDLE,
    val targetMs: Long = BulbFormat.DEFAULT_TARGET_SECONDS * 1000L,
    val elapsedMs: Long = 0L,
    val remainingMs: Long = BulbFormat.DEFAULT_TARGET_SECONDS * 1000L,
    // 远程 B 门控制（默认关，仅连接时可用；运行中锁定）
    val remoteControl: Boolean = false,
    // 曝光记录（新→旧，最多 30 条）
    val records: List<BulbRecord> = emptyList(),
    val error: String? = null,
) {
    val isRunning: Boolean
        get() = phase.isActive

    val targetSeconds: Long
        get() = targetMs / 1000L

    val canEdit: Boolean
        get() = !phase.isActive
}

/**
 * B 门 / 长曝光计时 ViewModel：
 * - 纯计时：不依赖相机，倒计时结束播放提示音并记录目标时长；
 * - 相机 B 门控制：通过 [BulbCameraController] 切 M 档 + Bulb、触发曝光、计时结束后 Terminate 并恢复设置；
 * - 相机属性轮询：connection 存活时每 600ms 读取一次模式 / 快门 / 剩余曝光秒数；
 * - 记录持久化到 SharedPreferences，任何读写异常静默忽略。
 */
class BulbTimerViewModel(
    appContext: Context,
    private val getSession: () -> PtpIpSession?,
) : ViewModel() {
    private val appContext: Context = appContext.applicationContext
    private val prefs: SharedPreferences? = runCatching {
        this.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    private val _state = MutableStateFlow(BulbTimerUiState(records = loadRecords()))
    val state: StateFlow<BulbTimerUiState> = _state.asStateFlow()

    private val cameraMutex = Mutex()
    private var pollJob: Job? = null
    private var timerJob: Job? = null
    private var startJob: Job? = null
    private var stopJob: Job? = null

    private var controller: BulbCameraController? = null
    private var activeSession: PtpIpSession? = null
    @Volatile private var remoteRun: Boolean = false
    private var runStartMonoMs: Long = 0L
    private var runTargetMs: Long = 0L
    private var runModeSnapshot: Long? = null
    private var runShutterSnapshot: Long? = null
    private var pendingStopAfterArm: Boolean = false
    private var errorDismissJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    // ---------------- 生命周期 ----------------

    /** 启动相机属性轮询（重复调用安全；session 为 null 时显示未连接并稍后重试）。 */
    fun start() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                pollCameraOnce()
                delay(CAMERA_POLL_MS)
            }
        }
    }

    /**
     * 停止轮询；若正在计时 / 远程曝光中则安全收尾。
     * 远程 B 门曝光会在独立后台协程中尽力执行 TerminateCapture + 恢复设置，不会把相机留在 B 门。
     */
    fun stop() {
        pollJob?.cancel()
        pollJob = null
        val current = _state.value
        if (current.phase.isActive) {
            val elapsed = if (current.phase == BulbTimerPhase.RUNNING) {
                (monoNow() - runStartMonoMs).coerceAtLeast(0L)
            } else {
                current.elapsedMs
            }
            val target = if (runTargetMs > 0L) runTargetMs else current.targetMs
            timerJob?.cancel()
            timerJob = null
            pendingStopAfterArm = false
            val ctrl = controller
            val wasRemote = remoteRun && ctrl != null
            startJob?.cancel()
            startJob = null
            stopJob?.cancel()
            stopJob = null
            remoteRun = false
            controller = null
            activeSession = null
            if (wasRemote && ctrl != null) {
                launchDetachedCleanup(ctrl)
            }
            if (current.phase == BulbTimerPhase.STARTING) {
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.IDLE,
                        elapsedMs = 0L,
                        remainingMs = target,
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.STOPPED,
                        elapsedMs = elapsed,
                        remainingMs = (target - elapsed).coerceAtLeast(0L),
                    )
                }
            }
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        pollJob = null
        timerJob?.cancel()
        timerJob = null
        startJob?.cancel()
        startJob = null
        stopJob?.cancel()
        stopJob = null
        pendingStopAfterArm = false
        val ctrl = controller
        val hadRemote = remoteRun && ctrl != null
        remoteRun = false
        controller = null
        activeSession = null
        if (hadRemote && ctrl != null) {
            launchDetachedCleanup(ctrl)
        }
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        super.onCleared()
    }

    // ---------------- 公开控制 ----------------

    /** 设置目标时长（1..3600 秒）；运行中忽略。 */
    fun setTargetSeconds(seconds: Long) {
        if (_state.value.phase.isActive) return
        val clamped = BulbPlan.clampTargetSeconds(seconds)
        val targetMs = clamped * 1000L
        _state.update {
            it.copy(
                phase = BulbTimerPhase.IDLE,
                targetMs = targetMs,
                elapsedMs = 0L,
                remainingMs = targetMs,
                error = null,
            )
        }
    }

    /** 在当前目标时长上增减（运行中忽略，自动限制在 1..3600 秒）。 */
    fun addTargetSeconds(delta: Long) {
        if (_state.value.phase.isActive) return
        val currentSeconds = (_state.value.targetMs / 1000L)
            .coerceAtLeast(BulbFormat.MIN_TARGET_SECONDS)
        setTargetSeconds(currentSeconds + delta)
    }

    /** 远程 B 门控制开关；仅连接相机时允许开启，运行中锁定。 */
    fun setRemoteControl(enabled: Boolean) {
        if (_state.value.phase.isActive) return
        if (enabled && (!_state.value.connected || getSession() == null)) {
            _state.update { it.copy(remoteControl = false) }
            return
        }
        _state.update { it.copy(remoteControl = enabled) }
    }

    /** 开始计时：纯计时立即进入 RUNNING；远程模式先 STARTING 切换相机，成功后进入 RUNNING。 */
    fun startTimer() {
        if (_state.value.phase.isActive) return
        val current = _state.value
        val targetMs = current.targetMs.coerceIn(
            BulbFormat.MIN_TARGET_SECONDS * 1000L,
            BulbFormat.MAX_TARGET_SECONDS * 1000L,
        )
        if (current.remoteControl) {
            val session = getSession()
            if (session == null) {
                val message = AppLanguage.tr("请先连接相机", "Connect to a camera first")
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.ERROR,
                        error = message,
                        elapsedMs = 0L,
                        remainingMs = targetMs,
                        connected = false,
                        remoteControl = false,
                    )
                }
                scheduleErrorAutoDismiss(message, resetErrorPhase = true)
                return
            }
            startRemote(session, targetMs)
        } else {
            runModeSnapshot = current.modeRaw
            runShutterSnapshot = current.shutterRaw
            startLocal(targetMs)
        }
    }

    /** 结束计时 / B 门曝光。纯计时记录实际 elapsed（>0 才记录）；远程模式发 Terminate 并恢复设置。 */
    fun stopTimer() {
        when (_state.value.phase) {
            BulbTimerPhase.STARTING -> pendingStopAfterArm = true
            BulbTimerPhase.RUNNING -> {
                val elapsed = (monoNow() - runStartMonoMs).coerceAtLeast(0L)
                if (remoteRun) {
                    beginRemoteStop(completed = elapsed >= runTargetMs, elapsedAtStop = elapsed)
                } else {
                    stopLocalTimer(elapsed)
                }
            }
            else -> Unit
        }
    }

    /** 重置到空闲状态（运行中忽略）。 */
    fun resetTimer() {
        if (_state.value.phase.isActive) return
        pendingStopAfterArm = false
        _state.update {
            it.copy(
                phase = BulbTimerPhase.IDLE,
                elapsedMs = 0L,
                remainingMs = it.targetMs,
                error = null,
            )
        }
    }

    /** 关闭错误提示；若处于 ERROR 阶段则回到空闲状态。 */
    fun dismissError() {
        errorDismissJob?.cancel()
        errorDismissJob = null
        _state.update {
            val nextPhase = if (it.phase == BulbTimerPhase.ERROR) BulbTimerPhase.IDLE else it.phase
            val resetToIdle = nextPhase == BulbTimerPhase.IDLE
            it.copy(
                error = null,
                phase = nextPhase,
                elapsedMs = if (resetToIdle) 0L else it.elapsedMs,
                remainingMs = if (resetToIdle) it.targetMs else it.remainingMs,
            )
        }
    }

    /** 清空曝光记录（含持久化）。 */
    fun clearRecords() {
        _state.update { it.copy(records = emptyList()) }
        persistRecords(emptyList())
    }

    /**
     * 从相机同步目标时长：
     * - 剩余曝光秒数 > 0 时采用；
     * - 否则当前 ExposureTime 为 ≥1 秒的数值快门时采用该秒数；
     * - 否则提示「相机当前快门不是长曝光」。
     */
    fun syncFromCamera() {
        if (_state.value.phase.isActive) return
        viewModelScope.launch {
            val session = getSession()
            if (session == null) {
                val message = AppLanguage.tr("请先连接相机", "Connect to a camera first")
                _state.update {
                    it.copy(
                        connected = false,
                        remoteControl = false,
                        error = message,
                    )
                }
                scheduleErrorAutoDismiss(message, resetErrorPhase = false)
                return@launch
            }
            val reading = try {
                cameraMutex.withLock { readCameraProps(session) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        connected = getSession() === session,
                        error = AppLanguage.tr("未能读取相机快门设置", "Could not read camera shutter settings"),
                    )
                }
                return@launch
            }
            applyCameraReading(reading, sessionAlive = getSession() === session)
            if (reading.readFailed) {
                _state.update {
                    it.copy(
                        error = AppLanguage.tr("未能读取相机快门设置", "Could not read camera shutter settings"),
                    )
                }
                return@launch
            }
            val target = BulbPlan.syncTargetSeconds(reading.remainingSec, reading.shutterRaw)
            if (target != null) {
                setTargetSeconds(target)
            } else {
                _state.update {
                    it.copy(
                        error = AppLanguage.tr(
                            "相机当前快门不是长曝光",
                            "Current camera shutter is not a long exposure",
                        ),
                    )
                }
            }
        }
    }

    // ---------------- 计时核心 ----------------

    private fun startLocal(targetMs: Long) {
        remoteRun = false
        controller = null
        activeSession = null
        runTargetMs = targetMs
        runStartMonoMs = monoNow()
        _state.update {
            it.copy(
                phase = BulbTimerPhase.RUNNING,
                targetMs = targetMs,
                elapsedMs = 0L,
                remainingMs = targetMs,
                error = null,
            )
        }
        launchTimerTick()
    }

    private fun startRemote(session: PtpIpSession, targetMs: Long) {
        remoteRun = true
        activeSession = session
        pendingStopAfterArm = false
        val newController = BulbCameraController(session)
        controller = newController
        runTargetMs = targetMs
        _state.update {
            it.copy(
                phase = BulbTimerPhase.STARTING,
                elapsedMs = 0L,
                remainingMs = targetMs,
                error = null,
                connected = true,
            )
        }
        startJob = viewModelScope.launch {
            var startError: BulbCameraException? = null
            try {
                cameraMutex.withLock { newController.startCapture() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BulbCameraException) {
                startError = e
            } catch (e: Exception) {
                startError = BulbCameraException(BulbCameraError.INITIATE_FAILED, cause = e)
            }
            startJob = null
            val error = startError
            if (error != null) {
                val disconnected = isDisconnected(session, error)
                remoteRun = false
                controller = null
                activeSession = null
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.ERROR,
                        error = if (disconnected) disconnectedError() else cameraErrorMessage(error.error),
                        elapsedMs = 0L,
                        remainingMs = targetMs,
                        connected = if (disconnected) false else it.connected,
                        remoteControl = if (disconnected) false else it.remoteControl,
                        modeRaw = if (disconnected) null else it.modeRaw,
                        modeLabel = if (disconnected) "--" else it.modeLabel,
                        shutterRaw = if (disconnected) null else it.shutterRaw,
                        shutterLabel = if (disconnected) "--" else it.shutterLabel,
                        remainingExposureSec = if (disconnected) null else it.remainingExposureSec,
                        cameraReadError = if (disconnected) null else it.cameraReadError,
                    )
                }
                if (!disconnected && getSession() === session) {
                    refreshCameraNow(session)
                }
                return@launch
            }
            // 相机已进入 B 门曝光
            runStartMonoMs = monoNow()
            _state.update {
                it.copy(
                    phase = BulbTimerPhase.RUNNING,
                    modeRaw = BulbFormat.MODE_M,
                    modeLabel = BulbFormat.modeLabel(BulbFormat.MODE_M),
                    shutterRaw = BulbFormat.BULB_RAW,
                    shutterLabel = BulbFormat.shutterLabel(BulbFormat.BULB_RAW),
                    remainingExposureSec = null,
                    cameraReadError = null,
                    elapsedMs = 0L,
                    remainingMs = targetMs,
                    error = null,
                )
            }
            if (pendingStopAfterArm) {
                pendingStopAfterArm = false
                beginRemoteStop(completed = false, elapsedAtStop = 0L)
            } else {
                launchTimerTick()
            }
        }
    }

    private fun launchTimerTick() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                val elapsed = (monoNow() - runStartMonoMs).coerceAtLeast(0L)
                if (elapsed >= runTargetMs) {
                    if (remoteRun) {
                        timerJob = null
                        beginRemoteStop(completed = true, elapsedAtStop = elapsed)
                    } else {
                        completeLocalTimer()
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        elapsedMs = elapsed,
                        remainingMs = (runTargetMs - elapsed).coerceAtLeast(0L),
                    )
                }
                if (remoteRun) {
                    val session = activeSession
                    if (session == null || getSession() !== session) {
                        timerJob = null
                        handleRemoteDisconnect()
                        return@launch
                    }
                }
                delay(TICK_MS)
            }
        }
    }

    private fun completeLocalTimer() {
        timerJob = null
        val target = runTargetMs
        _state.update {
            it.copy(
                phase = BulbTimerPhase.COMPLETED,
                elapsedMs = target,
                remainingMs = 0L,
                error = null,
            )
        }
        if (target > 0L) {
            addRecord(
                BulbRecord(
                    timestampMs = System.currentTimeMillis(),
                    exposureMs = target,
                    modeRaw = runModeSnapshot,
                    shutterRaw = runShutterSnapshot,
                    remoteBulb = false,
                ),
            )
        }
        playBeep()
    }

    private fun stopLocalTimer(elapsed: Long) {
        timerJob?.cancel()
        timerJob = null
        val safeElapsed = elapsed.coerceAtLeast(0L)
        val target = runTargetMs
        _state.update {
            it.copy(
                phase = BulbTimerPhase.STOPPED,
                elapsedMs = safeElapsed,
                remainingMs = (target - safeElapsed).coerceAtLeast(0L),
                error = null,
            )
        }
        if (safeElapsed > 0L) {
            addRecord(
                BulbRecord(
                    timestampMs = System.currentTimeMillis(),
                    exposureMs = safeElapsed,
                    modeRaw = runModeSnapshot,
                    shutterRaw = runShutterSnapshot,
                    remoteBulb = false,
                ),
            )
        }
    }

    private fun beginRemoteStop(completed: Boolean, elapsedAtStop: Long) {
        if (!remoteRun || _state.value.phase == BulbTimerPhase.STOPPING) return
        timerJob?.cancel()
        timerJob = null
        val ctrl = controller
        val session = activeSession
        val target = runTargetMs
        val elapsed = elapsedAtStop.coerceAtLeast(0L)
        _state.update {
            it.copy(
                phase = BulbTimerPhase.STOPPING,
                elapsedMs = elapsed,
                remainingMs = (target - elapsed).coerceAtLeast(0L),
                error = null,
            )
        }
        if (stopJob?.isActive == true) return
        stopJob = viewModelScope.launch {
            val stopError = if (ctrl != null) runStopCapture(ctrl) else null
            if (!isActive) return@launch
            val disconnected = isDisconnected(session, stopError)
            remoteRun = false
            if (controller === ctrl) controller = null
            activeSession = null
            stopJob = null
            if (stopError != null) {
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.ERROR,
                        error = if (disconnected) disconnectedError() else cameraErrorMessage(stopError.error),
                        elapsedMs = elapsed,
                        remainingMs = (target - elapsed).coerceAtLeast(0L),
                        connected = if (disconnected) false else it.connected,
                        remoteControl = if (disconnected) false else it.remoteControl,
                        modeRaw = if (disconnected) null else it.modeRaw,
                        modeLabel = if (disconnected) "--" else it.modeLabel,
                        shutterRaw = if (disconnected) null else it.shutterRaw,
                        shutterLabel = if (disconnected) "--" else it.shutterLabel,
                        remainingExposureSec = if (disconnected) null else it.remainingExposureSec,
                        cameraReadError = if (disconnected) null else it.cameraReadError,
                    )
                }
                if (!disconnected && session != null) {
                    refreshCameraNow(session)
                }
                return@launch
            }
            if (completed) {
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.COMPLETED,
                        elapsedMs = elapsed,
                        remainingMs = 0L,
                        error = null,
                    )
                }
                if (elapsed > 0L) {
                    addRecord(
                        BulbRecord(
                            timestampMs = System.currentTimeMillis(),
                            exposureMs = elapsed,
                            modeRaw = BulbFormat.MODE_M,
                            shutterRaw = BulbFormat.BULB_RAW,
                            remoteBulb = true,
                        ),
                    )
                }
                playBeep()
            } else {
                _state.update {
                    it.copy(
                        phase = BulbTimerPhase.STOPPED,
                        elapsedMs = elapsed,
                        remainingMs = (target - elapsed).coerceAtLeast(0L),
                        error = null,
                    )
                }
                if (elapsed > 0L) {
                    addRecord(
                        BulbRecord(
                            timestampMs = System.currentTimeMillis(),
                            exposureMs = elapsed,
                            modeRaw = BulbFormat.MODE_M,
                            shutterRaw = BulbFormat.BULB_RAW,
                            remoteBulb = true,
                        ),
                    )
                }
            }
            if (!disconnected && session != null) {
                refreshCameraNow(session)
            }
        }
    }

    private suspend fun runStopCapture(ctrl: BulbCameraController): BulbCameraException? =
        try {
            cameraMutex.withLock { ctrl.stopCapture() }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: BulbCameraException) {
            e
        } catch (e: Exception) {
            BulbCameraException(BulbCameraError.TERMINATE_FAILED, cause = e)
        }

    private fun handleRemoteDisconnect() {
        stopJob?.cancel()
        stopJob = null
        remoteRun = false
        controller = null
        activeSession = null
        _state.update {
            it.copy(
                phase = BulbTimerPhase.ERROR,
                error = disconnectedError(),
                remainingMs = it.remainingMs.coerceAtLeast(0L),
                connected = false,
                remoteControl = false,
                modeRaw = null,
                modeLabel = "--",
                shutterRaw = null,
                shutterLabel = "--",
                remainingExposureSec = null,
                cameraReadError = null,
            )
        }
    }

    // ---------------- 相机读取 / 轮询 ----------------

    private data class CameraReading(
        val modeRaw: Long?,
        val shutterRaw: Long?,
        val remainingSec: Long?,
        val readFailed: Boolean,
    )

    private suspend fun pollCameraOnce() {
        if (remoteRun) return
        val session = getSession()
        if (session == null) {
            _state.update {
                if (it.phase.isActive) {
                    it.copy(connected = false)
                } else {
                    it.copy(
                        connected = false,
                        modeRaw = null,
                        modeLabel = "--",
                        shutterRaw = null,
                        shutterLabel = "--",
                        remainingExposureSec = null,
                        cameraReadError = null,
                        remoteControl = false,
                    )
                }
            }
            return
        }
        if (!cameraMutex.tryLock()) return
        try {
            val reading = readCameraProps(session)
            applyCameraReading(reading, sessionAlive = getSession() === session)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update {
                it.copy(
                    connected = getSession() === session,
                    cameraReadError = AppLanguage.tr(
                        "读取相机参数失败，将自动重试",
                        "Could not read camera settings; retrying",
                    ),
                )
            }
        } finally {
            cameraMutex.unlock()
        }
    }

    private suspend fun readCameraProps(session: PtpIpSession): CameraReading {
        val props = DevicePropController(session)
        val mode = safeRead(props, PropSpecs.EXPOSURE_MODE)
        val shutter = safeRead(props, PropSpecs.SHUTTER)
        val remaining = safeRead(props, PropSpecs.REMAINING_EXPOSURE_TIME)
        return CameraReading(
            modeRaw = mode,
            shutterRaw = shutter,
            remainingSec = remaining?.coerceAtLeast(0L),
            readFailed = mode == null && shutter == null,
        )
    }

    private suspend fun safeRead(props: DevicePropController, spec: PropSpecs.PropSpec): Long? =
        try {
            props.read(spec)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private fun applyCameraReading(reading: CameraReading, sessionAlive: Boolean) {
        val mode = reading.modeRaw
        val shutter = reading.shutterRaw
        val readError = if (reading.readFailed) {
            AppLanguage.tr(
                "未能读取相机曝光参数，相机可能不支持或暂不可用",
                "Could not read camera exposure settings. The camera may not support them or may be busy",
            )
        } else {
            null
        }
        _state.update {
            it.copy(
                connected = sessionAlive,
                modeRaw = mode,
                modeLabel = BulbFormat.modeLabel(mode),
                shutterRaw = shutter,
                shutterLabel = BulbFormat.shutterLabel(shutter),
                remainingExposureSec = reading.remainingSec,
                cameraReadError = readError,
            )
        }
    }

    private suspend fun refreshCameraNow(session: PtpIpSession) {
        if (getSession() !== session || remoteRun) return
        try {
            cameraMutex.withLock {
                if (getSession() !== session || remoteRun) return@withLock
                val reading = readCameraProps(session)
                applyCameraReading(reading, sessionAlive = getSession() === session)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    // ---------------- 记录 / 提示音 / 清理 ----------------

    private fun loadRecords(): List<BulbRecord> =
        try {
            BulbRecordCodec.decode(prefs?.getString(KEY_RECORDS, null))
        } catch (_: Exception) {
            emptyList()
        }

    private fun persistRecords(records: List<BulbRecord>) {
        try {
            prefs?.edit()?.putString(KEY_RECORDS, BulbRecordCodec.encode(records))?.apply()
        } catch (_: Exception) {
            // 持久化失败不影响计时与拍照
        }
    }

    private fun addRecord(record: BulbRecord) {
        val updated = BulbRecordCodec.add(_state.value.records, record)
        _state.update { it.copy(records = updated) }
        persistRecords(updated)
    }

    private fun playBeep() {
        runCatching {
            val tone = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35).also {
                toneGenerator = it
            }
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 150)
        }.onFailure {
            AppLog.d("BULB", "beep failed: ${it.message}")
        }
    }

    private fun launchDetachedCleanup(ctrl: BulbCameraController) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                cameraMutex.withLock {
                    try {
                        ctrl.stopCapture()
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            } finally {
                scope.cancel()
            }
        }
    }

    // ---------------- 错误文案 / 工具 ----------------

    /** 连接提示等临时错误 3 秒后自动清除；若处于 ERROR 阶段且 resetErrorPhase 则回到空闲。 */
    private fun scheduleErrorAutoDismiss(message: String, resetErrorPhase: Boolean) {
        errorDismissJob?.cancel()
        errorDismissJob = viewModelScope.launch {
            delay(3_000L)
            _state.update { state ->
                if (state.error != message) {
                    state
                } else {
                    val nextPhase = if (resetErrorPhase && state.phase == BulbTimerPhase.ERROR) {
                        BulbTimerPhase.IDLE
                    } else {
                        state.phase
                    }
                    val backToIdle = nextPhase == BulbTimerPhase.IDLE
                    state.copy(
                        error = null,
                        phase = nextPhase,
                        elapsedMs = if (backToIdle) 0L else state.elapsedMs,
                        remainingMs = if (backToIdle) state.targetMs else state.remainingMs,
                    )
                }
            }
        }
    }

    private fun monoNow(): Long = System.nanoTime() / 1_000_000L

    private fun disconnectedError(): String = AppLanguage.tr(
        "连接已断开，请在相机上结束曝光",
        "Connection lost. End the exposure on the camera",
    )

    private fun isDisconnected(session: PtpIpSession?, error: Throwable? = null): Boolean {
        if (session == null) return true
        if (getSession() !== session) return true
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is IOException) return true
            val message = cause.message?.lowercase()
            val looksDisconnected = message != null && (
                message.contains("closed") ||
                    message.contains("not connected") ||
                    message.contains("socket") ||
                    message.contains("broken pipe") ||
                    message.contains("reset")
                )
            if (looksDisconnected) return true
            cause = cause.cause
            depth++
        }
        return false
    }

    private fun cameraErrorMessage(error: BulbCameraError): String = when (error) {
        BulbCameraError.WRITE_EXPOSURE_MODE_FAILED -> AppLanguage.tr(
            "无法将相机切换到 M 档，请确认相机处于可拍摄状态",
            "Could not switch the camera to M mode. Make sure the camera is ready to shoot",
        )
        BulbCameraError.WRITE_SHUTTER_FAILED,
        BulbCameraError.WRITE_SHUTTER_SPEED_FAILED -> AppLanguage.tr(
            "无法设置 B 门快门，请确认相机支持 B 门",
            "Could not set the Bulb shutter. Make sure the camera supports Bulb",
        )
        BulbCameraError.INITIATE_REJECTED -> AppLanguage.tr(
            "相机拒绝开始 B 门曝光，请检查相机状态",
            "The camera rejected the Bulb exposure. Check the camera state",
        )
        BulbCameraError.INITIATE_FAILED,
        BulbCameraError.DEVICE_READY_FAILED -> AppLanguage.tr(
            "启动 B 门曝光失败，已尝试恢复相机设置",
            "Failed to start the Bulb exposure; camera settings were restored",
        )
        BulbCameraError.START_TIMEOUT -> AppLanguage.tr(
            "等待相机开始曝光超时，已尝试取消并恢复设置",
            "Timed out waiting for the camera to start exposing; cancel and restore were attempted",
        )
        BulbCameraError.TERMINATE_FAILED,
        BulbCameraError.STOP_FAILED -> AppLanguage.tr(
            "结束 B 门曝光失败，请在相机上确认并结束曝光",
            "Could not end the Bulb exposure. Check the camera and end the exposure there",
        )
        BulbCameraError.ALREADY_ACTIVE -> AppLanguage.tr(
            "B 门曝光已在进行中",
            "A Bulb exposure is already in progress",
        )
    }

    private companion object {
        const val TICK_MS = 50L
        const val CAMERA_POLL_MS = 600L
        const val PREFS_NAME = "niconn_bulb_timer"
        const val KEY_RECORDS = "records_v1"
    }
}
