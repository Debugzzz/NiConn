package com.niconn.interval

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpIpSession
import com.niconn.service.AppIntervalConfig
import com.niconn.service.AppIntervalController
import com.niconn.service.AppIntervalPhase
import com.niconn.service.AppIntervalPlan
import com.niconn.service.AppIntervalProgress
import com.niconn.service.CameraDetails
import com.niconn.service.IntervalPlanInfo
import com.niconn.service.IntervalShootingController
import com.niconn.service.IntervalShootingPhase
import com.niconn.service.IntervalShootingProgress
import com.niconn.service.readIntervalPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 间隔拍摄 ViewModel（双模式）：
 * - App 控制：App 设置间隔/张数/选项，[AppIntervalController] 按计划逐张触发相机拍摄；
 * - 相机内置：读取相机菜单当前间隔拍摄配置（[IntervalPlanInfo]），通过
 *   [IntervalShootingController] 直接启停相机内置间隔拍摄并同步剩余张数/时间；
 * - 运行期间通过 [IntervalShootingService] 保持监控与常驻通知；
 * - App 不能修改相机菜单参数，也不自动下载照片。
 */
class IntervalShootingViewModel(
    appContext: Context,
    private val getSession: () -> PtpIpSession?,
    @Suppress("unused") private val getDetails: () -> CameraDetails? = { null },
) : ViewModel() {
    private val appContext: Context = appContext.applicationContext

    private val _mode = MutableStateFlow(IntervalMode.APP_CONTROLLED)
    val mode: StateFlow<IntervalMode> = _mode

    private val _config = MutableStateFlow(AppIntervalConfig())
    val config: StateFlow<AppIntervalConfig> = _config

    private val _appProgress = MutableStateFlow(
        AppIntervalProgress(
            intervalMs = _config.value.intervalMs,
            totalShots = _config.value.totalShots,
        ),
    )
    val appProgress: StateFlow<AppIntervalProgress> = _appProgress

    private val _progress = MutableStateFlow(IntervalShootingProgress())
    val progress: StateFlow<IntervalShootingProgress> = _progress

    private val _cameraPlan = MutableStateFlow<IntervalPlanInfo?>(null)
    val cameraPlan: StateFlow<IntervalPlanInfo?> = _cameraPlan

    private val _cameraElectronicShutter = MutableStateFlow(false)
    val cameraElectronicShutter: StateFlow<Boolean> = _cameraElectronicShutter

    private val _planLoading = MutableStateFlow(false)
    val planLoading: StateFlow<Boolean> = _planLoading

    private val _planError = MutableStateFlow<String?>(null)
    val planError: StateFlow<String?> = _planError

    private val _startError = MutableStateFlow<String?>(null)
    val startError: StateFlow<String?> = _startError
    private var startErrorDismissJob: Job? = null

    /** 短暂展示「请先连接相机」后自动清除（默认 3 秒）。 */
    private fun showTransientStartError(message: String, durationMs: Long = 3_000L) {
        startErrorDismissJob?.cancel()
        _startError.value = message
        startErrorDismissJob = viewModelScope.launch {
            delay(durationMs)
            if (_startError.value == message) _startError.value = null
        }
    }

    private var appController: AppIntervalController? = null
    private var appProgressJob: Job? = null

    private var controller: IntervalShootingController? = null
    private var progressJob: Job? = null
    private var planJob: Job? = null

    private var toneGenerator: ToneGenerator? = null
    private var runBeepEnabled = true
    private var lastShotsAnnounced = 0
    private var lastAppNotifKey: Pair<AppIntervalPhase, Int>? = null
    private var lastAppNotifAt = 0L

    private var lastNotifKey: Pair<IntervalShootingPhase, Int>? = null
    private var lastNotifAt = 0L
    private var serviceActive = false

    // ---------------- 模式切换 ----------------

    fun setMode(value: IntervalMode) {
        if (_mode.value == value) return
        if (_progress.value.phase.isOngoing || _appProgress.value.phase.isOngoing) return
        _mode.value = value
        _startError.value = null
    }

    fun clearStartError() {
        startErrorDismissJob?.cancel()
        _startError.value = null
    }

    fun hasRun(): Boolean = controller != null || appController != null

    // ---------------- App 控制模式：配置 ----------------

    fun setIntervalSec(seconds: Int) {
        val value = seconds.coerceIn(AppIntervalPlan.MIN_INTERVAL_SEC, AppIntervalPlan.MAX_INTERVAL_SEC)
        _startError.value = null
        _config.update { it.copy(intervalSec = value) }
    }

    fun setShots(shots: Int) {
        val value = shots.coerceIn(AppIntervalPlan.MIN_SHOTS, AppIntervalPlan.MAX_SHOTS)
        _startError.value = null
        _config.update { it.copy(totalShots = value) }
    }

    fun setFps(fps: Int) {
        if (fps !in AppIntervalPlan.fpsOptions) return
        _startError.value = null
        _config.update { it.copy(fps = fps) }
    }

    fun setDurationSeconds(durationSec: Long) {
        val interval = _config.value.intervalSec.coerceAtLeast(1)
        setShots(AppIntervalPlan.shotsForDurationSec(durationSec, interval))
    }

    fun setPreFocus(enabled: Boolean) {
        _startError.value = null
        _config.update { it.copy(preFocus = enabled) }
    }

    fun setGuardEnabled(enabled: Boolean) {
        _startError.value = null
        _config.update { it.copy(guardEnabled = enabled) }
    }

    fun setBeepEnabled(enabled: Boolean) {
        _config.update { it.copy(beepEnabled = enabled) }
    }

    fun setElectronicShutter(enabled: Boolean) {
        _startError.value = null
        _config.update { it.copy(electronicShutter = enabled) }
    }

    // ---------------- App 控制模式：拍摄控制 ----------------

    /**
     * 按 App 计划开始逐张间隔拍摄。
     * @return true 表示已发起启动（调用方导航到运行页）；false 时错误写入 [startError]。
     */
    fun startAppInterval(): Boolean {
        if (_appProgress.value.phase.isOngoing) return false
        val session = getSession()
        if (session == null) {
            showTransientStartError(AppLanguage.tr("请先连接相机", "Connect to a camera first"))
            return false
        }
        _startError.value = null

        appController?.stop()
        appProgressJob?.cancel()
        controller?.cancel()
        stopService()
        lastAppNotifKey = null
        lastAppNotifAt = 0L
        lastShotsAnnounced = 0

        val cfg = _config.value
        runBeepEnabled = cfg.beepEnabled
        val newController = AppIntervalController(
            session = session,
            intervalMs = cfg.intervalMs,
            totalShots = cfg.totalShots,
            preFocus = cfg.preFocus,
            electronicShutter = cfg.electronicShutter,
        )
        appController = newController
        appProgressJob = viewModelScope.launch {
            newController.progress.collect { p ->
                if (appController === newController) onAppProgress(p)
            }
        }
        if (cfg.guardEnabled) {
            serviceActive = true
            IntervalShootingService.start(
                context = appContext,
                shots = 0,
                total = cfg.totalShots,
                phaseName = if (cfg.preFocus) AppIntervalPhase.PREPARING.name else AppIntervalPhase.WAITING.name,
                nextMs = 0L,
            )
        }
        newController.start()
        _appProgress.value = newController.progress.value
        return true
    }

    fun pauseAppInterval() {
        appController?.pause()
    }

    fun resumeAppInterval() {
        appController?.resume()
    }

    fun retryAppInterval() {
        val c = appController ?: return
        if (_appProgress.value.phase != AppIntervalPhase.ERROR) return
        if (getSession() == null) {
            _appProgress.update {
                it.copy(error = AppLanguage.tr("请先连接相机", "Connect to a camera first"))
            }
            return
        }
        lastAppNotifKey = null
        val cfg = _config.value
        if (cfg.guardEnabled && !serviceActive) {
            serviceActive = true
            val p = c.progress.value
            IntervalShootingService.start(
                context = appContext,
                shots = p.shotsTaken,
                total = p.totalShots,
                phaseName = AppIntervalPhase.WAITING.name,
                nextMs = 0L,
            )
        }
        c.retry()
    }

    fun stopAppInterval() {
        stopService()
        val c = appController
        if (c != null) {
            c.stop()
        } else {
            _appProgress.update {
                if (it.phase == AppIntervalPhase.COMPLETED) {
                    it
                } else {
                    it.copy(
                        phase = AppIntervalPhase.STOPPED,
                        remainingMs = 0L,
                        msUntilNextShot = 0L,
                        error = null,
                    )
                }
            }
        }
    }

    /** App 控制模式运行中连接断开：停止计划并回到设置页（App 不再继续触发拍摄）。 */
    fun abortAppForDisconnect() {
        stopService()
        appController?.stop()
        _appProgress.update { p ->
            if (p.phase == AppIntervalPhase.COMPLETED) {
                p
            } else {
                p.copy(
                    phase = AppIntervalPhase.STOPPED,
                    msUntilNextShot = 0L,
                    remainingMs = 0L,
                    error = null,
                )
            }
        }
    }

    private fun onAppProgress(p: AppIntervalProgress) {
        _appProgress.value = p
        if (runBeepEnabled && p.shotsTaken > lastShotsAnnounced && p.phase != AppIntervalPhase.IDLE) {
            lastShotsAnnounced = p.shotsTaken
            playBeep()
        }
        if (!serviceActive) return
        when (p.phase) {
            AppIntervalPhase.IDLE -> Unit
            AppIntervalPhase.COMPLETED, AppIntervalPhase.STOPPED, AppIntervalPhase.ERROR -> stopService()
            else -> {
                val now = SystemClock.elapsedRealtime()
                val key = p.phase to p.shotsTaken
                val shouldNotify = key != lastAppNotifKey ||
                    (p.phase == AppIntervalPhase.WAITING && now - lastAppNotifAt >= 1000L)
                if (shouldNotify) {
                    lastAppNotifKey = key
                    lastAppNotifAt = now
                    IntervalShootingService.update(
                        context = appContext,
                        shots = p.shotsTaken,
                        total = p.totalShots,
                        phaseName = p.phase.name,
                        nextMs = p.msUntilNextShot,
                    )
                }
            }
        }
    }

    // ---------------- 相机内置模式 ----------------

    fun setCameraElectronicShutter(enabled: Boolean) {
        _startError.value = null
        _cameraElectronicShutter.value = enabled
    }

    /**
     * 读取相机菜单当前间隔拍摄配置/状态（GetOpenCaptureInfo [1]）。
     * 空闲时返回配置的总张数/总时长；拍摄中返回剩余张数/剩余时间。
     */
    fun refreshCameraPlan() {
        val session = getSession()
        planJob?.cancel()
        if (session == null) {
            _cameraPlan.value = null
            _planLoading.value = false
            _planError.value = null
            return
        }
        _planLoading.value = true
        _planError.value = null
        planJob = viewModelScope.launch {
            val plan = try {
                withContext(Dispatchers.IO) { readIntervalPlan(session) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (getSession() !== session) {
                _planLoading.value = false
                return@launch
            }
            if (plan != null) {
                _cameraPlan.value = plan
                _planError.value = null
            } else {
                _cameraPlan.value = null
                _planError.value = AppLanguage.tr(
                    "未读取到间隔拍摄设置，请确认已在相机菜单配置间隔拍摄",
                    "Couldn't read interval shooting settings. Make sure interval shooting is configured in the camera menu",
                )
            }
            _planLoading.value = false
        }
    }

    /**
     * 直接启动相机内置间隔拍摄（InitiateOpenCaptureV [1]）。
     * @return true 表示已发起启动（调用方导航到运行页）；false 时错误写入 [startError]。
     */
    fun startIntervalShooting(): Boolean {
        if (_progress.value.phase.isOngoing || _appProgress.value.phase.isOngoing) return false
        val session = getSession()
        if (session == null) {
            showTransientStartError(AppLanguage.tr("请先连接相机", "Connect to a camera first"))
            return false
        }
        _startError.value = null

        appController?.stop()
        appProgressJob?.cancel()
        controller?.cancel()
        stopService()
        lastNotifKey = null
        lastNotifAt = 0L

        val newController = IntervalShootingController(
            session = session,
            electronicShutter = _cameraElectronicShutter.value,
        )
        controller = newController
        progressJob = viewModelScope.launch {
            newController.progress.collect { p ->
                if (controller === newController) onProgress(p)
            }
        }
        serviceActive = true
        IntervalShootingService.start(
            context = appContext,
            shots = 0,
            total = 0,
            phaseName = IntervalShootingPhase.STARTING.name,
        )
        newController.start()
        _progress.value = newController.progress.value
        return true
    }

    /** 请求停止相机内置间隔拍摄（TerminateOpenCaptureV），由控制器等待 OpenCaptureComplete。 */
    fun stopIntervalShooting() {
        val c = controller
        if (c != null) {
            c.stop()
        } else {
            _progress.update {
                if (it.phase.isTerminal) it else it.copy(phase = IntervalShootingPhase.STOPPED, remainingMs = 0L)
            }
        }
    }

    /** 相机连接断开：保留页面提示相机可能仍在间隔拍摄，不假装拍摄已停止。 */
    fun onCameraDisconnected() {
        stopService()
        controller?.abortForDisconnect()
        _progress.update { p ->
            if (p.phase.isTerminal) {
                p
            } else {
                p.copy(
                    phase = IntervalShootingPhase.ERROR,
                    remainingMs = 0L,
                    error = AppLanguage.tr(
                        "与相机的连接已断开；相机可能仍在间隔拍摄。重新连接后可再次进入并停止。",
                        "Camera disconnected; it may still be interval shooting. Reconnect, then enter again to stop it.",
                    ),
                )
            }
        }
    }

    private fun onProgress(p: IntervalShootingProgress) {
        _progress.value = p
        if (!serviceActive) return
        if (p.phase.isTerminal) {
            stopService()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val key = p.phase to p.shotsTaken
        val shouldNotify = key != lastNotifKey || now - lastNotifAt >= 1000L
        if (shouldNotify) {
            lastNotifKey = key
            lastNotifAt = now
            IntervalShootingService.update(
                context = appContext,
                shots = p.shotsTaken,
                total = p.totalShots,
                phaseName = p.phase.name,
            )
        }
    }

    private fun stopService() {
        if (!serviceActive) return
        serviceActive = false
        IntervalShootingService.stop(appContext)
    }

    private fun playBeep() {
        runCatching {
            val tone = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35).also {
                toneGenerator = it
            }
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
        }.onFailure {
            com.niconn.AppLog.d("INTERVAL", "beep failed: ${it.message}")
        }
    }

    override fun onCleared() {
        planJob?.cancel()
        planJob = null
        appProgressJob?.cancel()
        appProgressJob = null
        val app = appController
        if (app != null) {
            if (app.progress.value.phase.isOngoing) {
                app.stop()
            }
        }
        appController = null
        progressJob?.cancel()
        progressJob = null
        val c = controller
        if (c != null) {
            if (c.progress.value.phase.isOngoing) c.stop() else c.cancel()
        }
        controller = null
        stopService()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        super.onCleared()
    }
}
