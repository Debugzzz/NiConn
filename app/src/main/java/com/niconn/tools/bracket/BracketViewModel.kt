package com.niconn.tools.bracket

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpIpSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.abs

enum class BracketBlockReason {
    DISCONNECTED,
    READING,
    MODE,
    HDR,
}

data class BracketUiState(
    // 相机当前状态
    val connected: Boolean = false,
    val cameraLoaded: Boolean = false,
    val exposureModeRaw: Long? = null,
    val userModeRaw: Long? = null,
    val hdrOn: Boolean = false,
    val exposureEvStepRaw: Long? = null,
    val originalEnabled: Boolean = false,
    val originalTypeWire: Long? = null,
    val cameraChangeFactorRaw: Long? = null,
    // 草稿（设置页）
    val draft: BracketDraft = BracketDraft(),
    // 运行状态
    val phase: BracketPhase = BracketPhase.IDLE,
    val runDraft: BracketDraft = BracketDraft(),
    val totalShots: Int = 0,
    val shotsDone: Int = 0,
    val sequence: List<BracketSequenceItem> = emptyList(),
    val startedAtWallMs: Long = 0L,
    val finishedAtWallMs: Long = 0L,
    val snapshotTaken: Boolean = false,
    val restored: Boolean = false,
    val restoreFailed: Boolean = false,
    val error: String? = null,
    val restoreError: String? = null,
) {
    val blockReason: BracketBlockReason?
        get() = when {
            !connected -> BracketBlockReason.DISCONNECTED
            !cameraLoaded -> BracketBlockReason.READING
            !BracketPlan.isPsamMode(exposureModeRaw, userModeRaw) -> BracketBlockReason.MODE
            hdrOn -> BracketBlockReason.HDR
            else -> null
        }

    val canStart: Boolean
        get() = blockReason == null && !phase.isActive

    val isActive: Boolean
        get() = phase.isActive

    val currentShot: Int
        get() = when {
            totalShots <= 0 -> 0
            phase.isActive -> (shotsDone + 1).coerceAtMost(totalShots)
            phase == BracketPhase.COMPLETED -> totalShots
            else -> shotsDone.coerceIn(0, totalShots)
        }
}

/**
 * 工具「自动包围」ViewModel：
 * - 负责草稿编辑（相机曝光步长变化时收敛步长 / 张数）；
 * - 轮询相机状态（曝光模式 / HDR / 曝光步长 / 原包围设置），运行期间暂停读取避免抢会话；
 * - 驱动 [BracketController] 完成「快照 → 写入 → 逐张拍摄 → 恢复」，取消 / 停止 / 异常 /
 *   onCleared 都走 NonCancellable 恢复并落到确定终态。
 */
class BracketViewModel(
    private val getSession: () -> PtpIpSession?,
) : ViewModel() {

    private val _state = MutableStateFlow(BracketUiState())
    val state: StateFlow<BracketUiState> = _state.asStateFlow()

    private val statusMutex = Mutex()
    private var pollJob: Job? = null
    private var statusJob: Job? = null
    private var runJob: Job? = null
    @Volatile private var stopRequested: Boolean = false
    @Volatile private var lastSnapshot: BracketSnapshot? = null

    // ---------------- 生命周期 ----------------

    /** 幂等启动相机状态轮询；session 为空时显示未连接，连接后自动恢复。 */
    fun start() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                if (!_state.value.phase.isActive) {
                    readStatusOnce()
                }
                delay(STATUS_POLL_MS)
            }
        }
    }

    /** 只停止状态轮询（含一次性刷新），不触碰进行中的拍摄 / 恢复。 */
    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
        statusJob?.cancel()
        statusJob = null
    }

    /**
     * 完整清理：停止轮询；若正在拍摄 / 恢复中则取消 runJob，由 runJob 的 finally 在 NonCancellable
     * 中尽力恢复相机原设置并落到 STOPPED（不阻塞调用线程，不抛异常）。
     */
    fun stop() {
        stopPolling()
        val current = _state.value
        if (!current.phase.isActive) return
        stopRequested = true
        _state.update {
            if (it.phase.isActive) it.copy(phase = BracketPhase.STOPPING) else it
        }
        val job = runJob
        if (job != null && !job.isCompleted) {
            job.cancel()
        } else {
            // 极端情况下没有可取消的任务（不应发生）：直接收敛到 STOPPED。
            runJob = null
            stopRequested = false
            val now = System.currentTimeMillis()
            _state.update {
                if (!it.phase.isActive) {
                    it
                } else {
                    it.copy(
                        phase = BracketPhase.STOPPED,
                        finishedAtWallMs = if (it.finishedAtWallMs == 0L) now else it.finishedAtWallMs,
                    )
                }
            }
        }
    }

    override fun onCleared() {
        stopPolling()
        val job = runJob
        if (job != null && !job.isCompleted) {
            stopRequested = true
            job.cancel()
        }
        runJob = null
        super.onCleared()
    }

    // ---------------- 草稿编辑 ----------------

    fun selectType(type: BracketType) {
        updateDraft { it.copy(type = type) }
    }

    fun selectAeCount(count: Int) {
        updateDraft { draft ->
            draft.copy(aeCount = BracketPlan.normalizeAeCount(count, draft.aeStepEv))
        }
    }

    /** 仅允许相机当前曝光步长支持的值，否则忽略；设置后收敛张数。 */
    fun selectAeStep(stepEv: Double) {
        val current = _state.value
        if (current.phase.isActive) return
        if (!isAllowedAeStep(stepEv, current.exposureEvStepRaw)) return
        updateDraft { draft ->
            draft.copy(
                aeStepEv = stepEv,
                aeCount = BracketPlan.normalizeAeCount(draft.aeCount, stepEv),
            )
        }
    }

    fun selectAeOrder(order: Int) {
        updateDraft { it.copy(aeOrder = order) }
    }

    fun selectAeFactor(factor: Int) {
        updateDraft { it.copy(aeFactor = factor) }
    }

    fun selectWbCount(count: Int) {
        updateDraft { it.copy(wbCount = count) }
    }

    fun selectWbStep(step: Int) {
        updateDraft { it.copy(wbStep = step) }
    }

    /** adlStep 保留（UI 在非 2 张时锁定），切换回 2 张时沿用原值。 */
    fun selectAdlShots(shots: Int) {
        updateDraft { it.copy(adlShots = shots) }
    }

    fun selectAdlStep(step: Int) {
        updateDraft { it.copy(adlStep = step) }
    }

    fun setElectronicShutter(enabled: Boolean) {
        updateDraft { it.copy(electronicShutter = enabled) }
    }

    fun clearError() {
        _state.update { it.copy(error = null, restoreError = null) }
    }

    // ---------------- 状态读取 ----------------

    /** 立即触发一次状态读取；运行中不并发读取。 */
    fun refresh() {
        if (_state.value.phase.isActive) return
        statusJob?.cancel()
        statusJob = viewModelScope.launch {
            readStatusOnce()
        }
    }

    private suspend fun readStatusOnce() {
        if (_state.value.phase.isActive) return
        val session = getSession()
        if (session == null) {
            _state.update { state ->
                if (state.phase.isActive) state else disconnectedState(state, connected = false)
            }
            return
        }
        statusMutex.withLock {
            if (_state.value.phase.isActive) return
            if (getSession() !== session) {
                _state.update { state ->
                    if (state.phase.isActive) {
                        state
                    } else {
                        disconnectedState(state, connected = getSession() != null)
                    }
                }
                return
            }
            val status = try {
                BracketController(session).readStatus()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            // 读取期间可能已开始拍摄：丢弃结果，避免用运行中的值覆盖 UI。
            if (_state.value.phase.isActive) return
            if (getSession() !== session) {
                _state.update { state ->
                    if (state.phase.isActive) {
                        state
                    } else {
                        disconnectedState(state, connected = getSession() != null)
                    }
                }
                return
            }
            if (status == null) {
                _state.update { state ->
                    if (state.phase.isActive) {
                        state
                    } else {
                        state.copy(
                            connected = true,
                            cameraLoaded = false,
                            error = if (state.phase == BracketPhase.ERROR) state.error else statusReadError(),
                        )
                    }
                }
            } else {
                applyStatus(status)
            }
        }
    }

    private fun applyStatus(status: BracketCameraStatus) {
        val coreLoaded = status.exposureMode != null &&
            status.hdrMode != null &&
            status.exposureEvStep != null &&
            status.enableBracketing != null
        _state.update { state ->
            when {
                state.phase.isActive -> state
                !coreLoaded -> state.copy(
                    connected = true,
                    cameraLoaded = false,
                    userModeRaw = status.userMode,
                    error = if (state.phase == BracketPhase.ERROR) state.error else statusReadError(),
                )
                else -> {
                    val newEvRaw = status.exposureEvStep
                    state.copy(
                        connected = true,
                        cameraLoaded = true,
                        exposureModeRaw = status.exposureMode,
                        userModeRaw = status.userMode,
                        hdrOn = (status.hdrMode ?: 0L) != 0L,
                        exposureEvStepRaw = newEvRaw,
                        originalEnabled = status.enableBracketing == 1L,
                        originalTypeWire = status.bracketingType,
                        cameraChangeFactorRaw = status.selectChangeFactor,
                        draft = reconcileDraftForEvStep(state.draft, newEvRaw),
                        error = if (state.phase == BracketPhase.ERROR) state.error else null,
                    )
                }
            }
        }
    }

    // ---------------- 拍摄流程 ----------------

    /**
     * 开始包围拍摄。blockReason 非空或已在运行时返回 false。
     * 完整流程在 viewModelScope 独立协程执行（UNDISPATCHED 确保进入 try/finally，
     * 即使刚启动就被 stop 取消也能走恢复清理）。
     */
    fun startBracket(): Boolean {
        val current = _state.value
        if (current.restoreFailed || !current.restoreError.isNullOrBlank()) {
            _state.update { it.copy(error = retryRestoreFirstError()) }
            return false
        }
        if (current.blockReason != null || current.phase.isActive) return false
        val draft = current.draft
        val now = System.currentTimeMillis()
        stopRequested = false
        lastSnapshot = null
        _state.update { state ->
            state.copy(
                phase = BracketPhase.STARTING,
                runDraft = draft,
                totalShots = BracketPlan.activeCount(draft),
                shotsDone = 0,
                sequence = BracketPlan.shootSequence(draft),
                startedAtWallMs = now,
                finishedAtWallMs = 0L,
                snapshotTaken = false,
                restored = false,
                restoreFailed = false,
                error = null,
                restoreError = null,
            )
        }
        runJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runBracket(draft)
        }
        return true
    }

    /** 请求停止当前拍摄：取消协程，由 runBracket finally 恢复原值并落到 STOPPED。 */
    fun stopBracket() {
        val current = _state.value
        if (!current.phase.isActive) return
        // STOPPING 阶段已在收尾恢复，不再取消 runJob；最终按正常完成（COMPLETED）收尾。
        if (current.phase == BracketPhase.STOPPING) return
        stopRequested = true
        _state.update { state ->
            if (state.phase.isActive) state.copy(phase = BracketPhase.STOPPING) else state
        }
        val job = runJob
        if (job != null && !job.isCompleted) {
            job.cancel()
        } else {
            runJob = null
            stopRequested = false
            val now = System.currentTimeMillis()
            _state.update { state ->
                if (!state.phase.isActive) {
                    state
                } else {
                    state.copy(
                        phase = BracketPhase.STOPPED,
                        finishedAtWallMs = if (state.finishedAtWallMs == 0L) now else state.finishedAtWallMs,
                    )
                }
            }
            scheduleRefreshIfPolling()
        }
    }

    /** 终态回到 IDLE：清理运行状态、错误，并刷新相机状态。 */
    fun finish() {
        if (_state.value.phase.isActive) return
        lastSnapshot = null
        _state.update { state ->
            state.copy(
                phase = BracketPhase.IDLE,
                runDraft = BracketDraft(),
                totalShots = 0,
                shotsDone = 0,
                sequence = emptyList(),
                startedAtWallMs = 0L,
                finishedAtWallMs = 0L,
                snapshotTaken = false,
                restored = false,
                restoreFailed = false,
                error = null,
                restoreError = null,
            )
        }
        refresh()
    }

    /**
     * 使用最近一次成功读取的原始快照重试恢复；运行中忽略，失败保留 phase 并更新恢复错误标记。
     */
    fun retryRestore() {
        val snap = lastSnapshot ?: return
        if (_state.value.phase.isActive) return
        viewModelScope.launch {
            var attempted = false
            statusMutex.withLock {
                if (_state.value.phase.isActive || lastSnapshot !== snap) return@withLock
                attempted = true
                val session = getSession()
                val ok = if (session == null) {
                    false
                } else {
                    try {
                        BracketController(session).restore(snap)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        false
                    }
                }
                _state.update { state ->
                    when {
                        state.phase.isActive || lastSnapshot !== snap -> state
                        ok -> {
                            val restoreRelatedError = state.error == restoreErrorText() ||
                                state.error == retryRestoreFirstError()
                            state.copy(
                                restored = true,
                                restoreFailed = false,
                                restoreError = null,
                                error = if (restoreRelatedError) null else state.error,
                            )
                        }
                        else -> state.copy(
                            restored = false,
                            restoreFailed = true,
                            restoreError = restoreErrorText(),
                        )
                    }
                }
            }
            if (attempted) refresh()
        }
    }

    private suspend fun runBracket(draft: BracketDraft) {
        var controller: BracketController? = null
        var snapshot: BracketSnapshot? = null
        var completedNormally = false
        var cancelled = false
        var failureMessage: String? = null
        var missingSession = false
        var applyStarted = false
        var captureInFlight = false
        var silentModeOriginal: Int? = null
        try {
            // 与状态轮询互斥：若开始前有一次状态读取在途，等它完成后再操作相机。
            statusMutex.withLock {
                val session = getSession()
                if (session == null) {
                    missingSession = true
                    failureMessage = noCameraError()
                    return@withLock
                }
                val ctrl = BracketController(session)
                controller = ctrl
                val snap = ctrl.readSnapshot()
                snapshot = snap
                if (!isSnapshotComplete(snap, draft)) {
                    failureMessage = snapshotReadError()
                    return@withLock
                }
                lastSnapshot = snap
                if (snap?.hasAny == true) {
                    _state.update { it.copy(snapshotTaken = true) }
                }
                // 写入快照前再次确认未被取消
                currentCoroutineContext().ensureActive()
                applyStarted = true
                ctrl.apply(draft)
                currentCoroutineContext().ensureActive()
                if (draft.electronicShutter) {
                    val original = ctrl.readSilentMode()
                    when {
                        original == null -> {
                            AppLog.d("BRACKET", "electronic shutter skipped: SilentMode unavailable")
                        }
                        original == 1 -> {
                            AppLog.d("BRACKET", "electronic shutter already on")
                        }
                        else -> {
                            // 先记录原值再写入：即使写入期间被取消，finally 也能恢复。
                            silentModeOriginal = original
                            val applied = ctrl.writeSilentMode(1)
                            AppLog.d(
                                "BRACKET",
                                if (applied) {
                                    "electronic shutter enabled (original=$original)"
                                } else {
                                    "electronic shutter enable failed (original=$original)"
                                },
                            )
                        }
                    }
                    currentCoroutineContext().ensureActive()
                }
                _state.update { state ->
                    if (state.phase == BracketPhase.STOPPING) state else state.copy(phase = BracketPhase.RUNNING)
                }
                val total = _state.value.totalShots
                for (i in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    captureInFlight = true
                    ctrl.captureOnce()
                    captureInFlight = false
                    // 拍摄返回成功即计入 App 侧进度；后续 readNextIndex 被取消不影响计数。
                    _state.update { it.copy(shotsDone = i + 1) }
                    currentCoroutineContext().ensureActive()
                    val nextIndex = try {
                        ctrl.readNextIndex()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 进度查询失败不影响已完成的拍摄
                        null
                    }
                    if (nextIndex != null) {
                        // 进度以 App 触发张数为准；AEBracketingCount 仅作辅助校验日志，不覆盖 shotsDone。
                        AppLog.d(
                            "BRACKET",
                            "capture done app=${i + 1}/$total nextIndex=$nextIndex (auxiliary check only)",
                        )
                    }
                }
                val finishedNow = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        finishedAtWallMs = finishedNow,
                        phase = BracketPhase.STOPPING,
                    )
                }
                completedNormally = true
            }
        } catch (e: CancellationException) {
            cancelled = true
        } catch (e: Throwable) {
            failureMessage = bracketErrorMessage(e)
        } finally {
            withContext(NonCancellable) {
                val ctrl = controller
                val interrupted = cancelled || failureMessage != null || stopRequested
                if (ctrl != null && applyStarted && (captureInFlight || interrupted)) {
                    runCatching { ctrl.settleBeforeRestore() }
                }
                val restoreOk: Boolean? = when {
                    ctrl == null -> null
                    // 尚未写入相机就被停止 / 取消：相机原设置未动，无需 restore（避免 restore(null)
                    // 在快照读取完成前把原本开启的包围关掉）。
                    !applyStarted -> true
                    else -> try {
                        ctrl.restore(snapshot)
                    } catch (_: CancellationException) {
                        false
                    } catch (_: Throwable) {
                        false
                    }
                }
                val originalSilentMode = silentModeOriginal
                if (ctrl != null && originalSilentMode != null) {
                    // 电子快门恢复仅记录日志，不影响包围恢复结果与终态。
                    try {
                        ctrl.restoreSilentMode(originalSilentMode)
                    } catch (e: CancellationException) {
                        AppLog.d("BRACKET", "electronic shutter restore cancelled: ${e.message}")
                    } catch (e: Throwable) {
                        AppLog.d("BRACKET", "electronic shutter restore failed: ${e.message}")
                    }
                }
                val now = System.currentTimeMillis()
                runJob = null
                _state.update { state ->
                    var next = state
                    if (ctrl != null) {
                        next = next.copy(
                            restored = restoreOk == true,
                            restoreFailed = restoreOk == false,
                            restoreError = if (restoreOk == true) null else restoreErrorText(),
                        )
                    } else {
                        // 未创建 controller / 未触碰相机：视为无需恢复，避免运行页误报恢复失败。
                        next = next.copy(
                            restored = true,
                            restoreFailed = false,
                            restoreError = null,
                        )
                    }
                    val stopped = cancelled || stopRequested
                    when {
                        missingSession -> next.copy(
                            phase = BracketPhase.ERROR,
                            error = failureMessage,
                            connected = false,
                            cameraLoaded = false,
                            finishedAtWallMs = if (next.finishedAtWallMs == 0L) now else next.finishedAtWallMs,
                        )
                        stopped -> next.copy(
                            phase = BracketPhase.STOPPED,
                            finishedAtWallMs = if (next.finishedAtWallMs == 0L) now else next.finishedAtWallMs,
                        )
                        failureMessage != null -> next.copy(
                            phase = BracketPhase.ERROR,
                            error = failureMessage,
                            finishedAtWallMs = if (next.finishedAtWallMs == 0L) now else next.finishedAtWallMs,
                        )
                        completedNormally -> next.copy(phase = BracketPhase.COMPLETED)
                        else -> next
                    }
                }
                stopRequested = false
                scheduleRefreshIfPolling()
            }
        }
    }

    // ---------------- 草稿 / 状态辅助 ----------------

    private fun updateDraft(transform: (BracketDraft) -> BracketDraft) {
        if (_state.value.phase.isActive) return
        _state.update { state ->
            if (state.phase.isActive) state else state.copy(draft = transform(state.draft))
        }
    }

    private fun isAllowedAeStep(stepEv: Double, raw: Long?): Boolean {
        val steps = try {
            BracketPlan.aeSteps(raw)
        } catch (_: Exception) {
            emptyList()
        }
        return steps.any { abs(it.ev - stepEv) <= STEP_EPS }
    }

    private fun reconcileDraftForEvStep(draft: BracketDraft, raw: Long?): BracketDraft {
        // 曝光步长未知时不重置用户草稿。
        if (raw == null) return draft
        val stepAllowed = isAllowedAeStep(draft.aeStepEv, raw)
        return if (stepAllowed) {
            draft.copy(aeCount = BracketPlan.normalizeAeCount(draft.aeCount, draft.aeStepEv))
        } else {
            draft.copy(
                aeStepEv = DEFAULT_AE_STEP_EV,
                aeCount = BracketPlan.normalizeAeCount(draft.aeCount, DEFAULT_AE_STEP_EV),
            )
        }
    }

    private fun disconnectedState(state: BracketUiState, connected: Boolean): BracketUiState =
        state.copy(
            connected = connected,
            cameraLoaded = false,
            exposureModeRaw = null,
            userModeRaw = null,
            hdrOn = false,
            exposureEvStepRaw = null,
            originalEnabled = false,
            originalTypeWire = null,
            cameraChangeFactorRaw = null,
            error = if (state.phase == BracketPhase.ERROR) state.error else null,
        )

    private fun isSnapshotComplete(snapshot: BracketSnapshot?, draft: BracketDraft): Boolean {
        if (snapshot == null) return false
        if (snapshot.enableBracketing == null || snapshot.bracketingType == null) return false
        return when (draft.type) {
            BracketType.AE -> snapshot.aePattern != null &&
                snapshot.aeStep != null &&
                snapshot.bracketingOrder != null &&
                snapshot.selectChangeFactor != null
            BracketType.WB -> snapshot.wbPattern != null && snapshot.wbStep != null
            BracketType.ADL -> snapshot.adlPattern != null && snapshot.adlStep != null
        }
    }

    private fun scheduleRefreshIfPolling() {
        if (pollJob?.isActive == true) {
            refresh()
        }
    }

    // ---------------- 错误文案 ----------------

    private fun noCameraError(): String = AppLanguage.tr(
        "请先连接相机",
        "Connect to a camera first",
    )

    private fun statusReadError(): String = AppLanguage.tr(
        "未能读取相机自动包围设置，将自动重试",
        "Could not read camera auto bracketing settings; retrying",
    )

    private fun restoreErrorText(): String = AppLanguage.tr(
        "未能确认恢复相机设置，请检查相机菜单中的自动包围",
        "Could not confirm camera settings were restored. Check Auto bracketing in the camera menu.",
    )

    private fun snapshotReadError(): String = AppLanguage.tr(
        "无法读取相机原包围设置，未开始拍摄",
        "Could not read the camera's original bracketing settings; not started",
    )

    private fun retryRestoreFirstError(): String = AppLanguage.tr(
        "请先重试恢复相机原设置",
        "Retry restoring the original camera settings first",
    )

    private fun bracketErrorMessage(error: Throwable): String {
        if (isDisconnectedError(error)) {
            return AppLanguage.tr(
                "连接已断开，请重新连接相机",
                "Connection lost. Reconnect the camera",
            )
        }
        val detail = generateSequence<Throwable>(error) { it.cause }
            .take(6)
            .mapNotNull { it.message?.lowercase() }
            .joinToString(" ")
        val timedOut = detail.contains("timeout") ||
            detail.contains("timed out") ||
            detail.contains("超时")
        return when (error) {
            is BracketControllerException -> when (error.stage) {
                BracketStage.PREPARE -> AppLanguage.tr(
                    "未能读取或准备相机自动包围设置，请检查相机状态",
                    "Could not read or prepare camera auto bracketing settings. Check the camera state",
                )
                BracketStage.WRITE -> AppLanguage.tr(
                    "相机拒绝了自动包围设置，请检查拍摄模式、HDR 与相机状态",
                    "The camera rejected the auto bracketing settings. Check the shooting mode, HDR and camera state",
                )
                BracketStage.CAPTURE -> if (timedOut) {
                    AppLanguage.tr(
                        "等待拍摄完成超时，请在相机上检查拍摄状态",
                        "Timed out waiting for the capture. Check the camera",
                    )
                } else {
                    AppLanguage.tr(
                        "拍摄失败，请在相机上检查拍摄状态",
                        "Capture failed. Check the camera",
                    )
                }
                BracketStage.RESTORE -> restoreErrorText()
            }
            else -> if (timedOut) {
                AppLanguage.tr(
                    "操作超时，请在相机上检查拍摄状态",
                    "Operation timed out. Check the camera",
                )
            } else {
                AppLanguage.tr(
                    "自动包围失败，请稍后重试",
                    "Auto bracketing failed. Please try again",
                )
            }
        }
    }

    private fun isDisconnectedError(error: Throwable): Boolean {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is IOException) return true
            val message = cause.message?.lowercase()
            if (message != null && (
                    message.contains("closed") ||
                        message.contains("not connected") ||
                        message.contains("socket") ||
                        message.contains("broken pipe") ||
                        message.contains("reset")
                    )
            ) {
                return true
            }
            cause = cause.cause
            depth++
        }
        return false
    }

    private companion object {
        const val STATUS_POLL_MS = 800L
        const val DEFAULT_AE_STEP_EV = 1.0
        const val STEP_EPS = 1e-6
    }
}
