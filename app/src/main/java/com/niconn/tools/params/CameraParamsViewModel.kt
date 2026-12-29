package com.niconn.tools.params

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpDataCodec
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import com.niconn.service.PropType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 参数设置 ViewModel：
 * - 每 [POLL_MS] 轮询一次曝光模式与 8 项参数（GetDevicePropDesc 优先，失败回退 GetDevicePropValue）；
 * - 写入走 DevicePropController.write，失败时尽力回读相机真实状态，并 3 秒后自动清除错误提示；
 * - 所有相机访问经 [mutex] 串行化，轮询与写入不并发。
 */
class CameraParamsViewModel(
    private val getSession: () -> PtpIpSession?,
) : ViewModel() {
    private val _state = MutableStateFlow(ParamsUiState())
    val state: StateFlow<ParamsUiState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var pollJob: Job? = null
    private var refreshJob: Job? = null
    private var errorClearJob: Job? = null

    /** 幂等启动轮询；立即刷新一次，之后每 [POLL_MS] 刷新。 */
    fun start() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                refreshNow()
                delay(POLL_MS)
            }
        }
    }

    /** 停止轮询（不主动清空当前状态，便于界面保留最后显示）。 */
    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }

    /** 触发一次刷新（刷新按钮）；已有刷新进行中则合并忽略。 */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { refreshNow() }
    }

    /** 立即刷新一次（挂起，供测试与轮询循环直接调用）。 */
    suspend fun refreshNow() {
        mutex.withLock {
            try {
                refreshLocked()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 网络/IO 异常：保留已有数据，不崩溃。
            }
        }
    }

    fun setMode(mode: ShootMode) {
        launchWrite(
            failureZh = "设置失败：相机拒绝了该模式",
            failureEn = "Set failed: the camera rejected the mode",
        ) { props ->
            props.write(PropSpecs.EXPOSURE_MODE, mode.raw)
        }
    }

    fun setValue(key: ParamKey, rawValue: Long) {
        launchWrite(
            failureZh = "设置失败：相机拒绝了该参数（可能当前模式不允许）",
            failureEn = "Set failed: the camera rejected the value (possibly not allowed in the current mode)",
        ) { props ->
            props.write(key.spec, rawValue)
        }
    }

    private fun launchWrite(
        failureZh: String,
        failureEn: String,
        write: suspend (DevicePropController) -> Boolean,
    ) {
        if (_state.value.busy) return
        viewModelScope.launch {
            if (_state.value.busy) return@launch
            _state.value = _state.value.copy(busy = true)
            try {
                mutex.withLock {
                    val session = currentSession()
                    if (session == null) {
                        _state.value = ParamsUiState(connected = false)
                        return@withLock
                    }
                    val props = DevicePropController(session)
                    val ok = try {
                        write(props)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    if (ok) {
                        errorClearJob?.cancel()
                        errorClearJob = null
                        _state.value = _state.value.copy(error = null)
                    }
                    try {
                        refreshLocked()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 回读失败不影响写入结果处理。
                    }
                    if (!ok) {
                        showError(AppLanguage.tr(failureZh, failureEn))
                    }
                }
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    private fun showError(message: String) {
        _state.value = _state.value.copy(error = message)
        errorClearJob?.cancel()
        errorClearJob = viewModelScope.launch {
            delay(ERROR_CLEAR_MS)
            val current = _state.value
            if (current.error == message) {
                _state.value = current.copy(error = null)
            }
        }
    }

    private suspend fun currentSession(): PtpIpSession? = try {
        getSession()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** 调用方需持有 [mutex]。 */
    private suspend fun refreshLocked() {
        val session = currentSession()
        if (session == null) {
            _state.value = ParamsUiState(connected = false)
            return
        }
        val props = DevicePropController(session)
        val prev = _state.value
        var anySuccess = false

        var modeRaw = prev.modeRaw
        var modeCode = prev.modeCode
        var effectiveMode = prev.effectiveMode

        val modeDesc = descSafe(props, PropSpecs.EXPOSURE_MODE)
        val rawMode = if (modeDesc != null) {
            modeDesc.currentValue ?: readSafe(props, PropSpecs.EXPOSURE_MODE)
        } else {
            readSafe(props, PropSpecs.EXPOSURE_MODE)
        }
        if (rawMode != null) {
            anySuccess = true
            modeRaw = rawMode
            val known = ShootMode.fromRawOrNull(rawMode)
            if (known != null) {
                modeCode = known.code
                effectiveMode = known
            } else if (rawMode in U_MODE_RAWS) {
                modeCode = when (rawMode) {
                    U1_RAW -> "U1"
                    U2_RAW -> "U2"
                    else -> "U3"
                }
                val userMode = readUserMode(props)
                effectiveMode = when (userMode) {
                    in 0L..18L -> ShootMode.SCENE
                    19L -> ShootMode.P
                    20L -> ShootMode.S
                    21L -> ShootMode.A
                    22L -> ShootMode.M
                    23L -> ShootMode.AUTO
                    else -> null
                }
            } else {
                modeCode = null
                effectiveMode = null
            }
        }

        var items = prev.items
        for (key in ParamKey.entries) {
            val spec = key.spec
            val old = prev.items[key] ?: ParamItemState()
            val desc = descSafe(props, spec)
            if (desc != null) {
                anySuccess = true
                val raw = desc.currentValue ?: readSafe(props, spec) ?: old.rawValue
                val options = if (desc.values.isNotEmpty()) desc.values else old.options
                items = items + (key to ParamItemState(
                    rawValue = raw,
                    options = options,
                    readOnlyByCamera = !desc.getSet,
                ))
            } else {
                val value = readSafe(props, spec)
                if (value != null) {
                    anySuccess = true
                    items = items + (key to old.copy(rawValue = value))
                }
            }
        }

        if (!anySuccess) return

        _state.value = ParamsUiState(
            connected = true,
            loaded = true,
            modeRaw = modeRaw,
            modeCode = modeCode,
            effectiveMode = effectiveMode,
            items = items,
            busy = prev.busy,
            lastSyncAtMs = System.currentTimeMillis(),
            error = prev.error,
        )
    }

    private suspend fun readUserMode(props: DevicePropController): Long? {
        val desc = descSafe(props, USER_MODE)
        if (desc != null) {
            desc.currentValue?.let { return it }
        }
        return readSafe(props, USER_MODE)
    }

    private suspend fun descSafe(
        props: DevicePropController,
        spec: PropSpecs.PropSpec,
    ): PtpDataCodec.PropDesc? = try {
        props.desc(spec)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun readSafe(
        props: DevicePropController,
        spec: PropSpecs.PropSpec,
    ): Long? = try {
        props.read(spec)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override fun onCleared() {
        pollJob?.cancel()
        pollJob = null
        refreshJob?.cancel()
        refreshJob = null
        errorClearJob?.cancel()
        errorClearJob = null
        super.onCleared()
    }

    companion object {
        const val POLL_MS = 800L
        private const val ERROR_CLEAR_MS = 3000L

        private const val U1_RAW = 0x8050L
        private const val U2_RAW = 0x8051L
        private const val U3_RAW = 0x8052L
        private val U_MODE_RAWS = setOf(U1_RAW, U2_RAW, U3_RAW)

        /** UserMode（0xD0FC，UINT8），仅 U1/U2/U3 时读取。 */
        private val USER_MODE = PropSpecs.PropSpec(0xD0FC, PropType.UINT8)
    }
}
