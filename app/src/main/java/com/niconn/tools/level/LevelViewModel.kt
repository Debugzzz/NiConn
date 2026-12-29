package com.niconn.tools.level

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 水平仪界面状态。
 *
 * [rollDegrees] / [pitchDegrees] / [yawDegrees] 均为归一化后的显示角度：
 * - Roll 为最短有符号角 (-180, 180]；
 * - Pitch / Yaw 为相对水平基准的 [-90, 90]。
 * 对应属性无效（相机返回 null / -1）时该通道为 null，不伪造 0°。
 */
data class LevelUiState(
    val connected: Boolean = false,
    val rollDegrees: Double? = null,
    val pitchDegrees: Double? = null,
    val yawDegrees: Double? = null,
    val rollGreen: Boolean = false,
    val pitchGreen: Boolean = false,
    val yawGreen: Boolean = false,
    val rollOrientation: CameraOrientation = CameraOrientation.LANDSCAPE,
    val error: String? = null,
) {
    /** 三个角度通道中是否至少有一个有效值。 */
    val hasAnyAngle: Boolean
        get() = rollDegrees != null || pitchDegrees != null || yawDegrees != null
}

/**
 * 水平仪 ViewModel：轮询相机水平属性 0xD067（Roll）/ 0xD07D（Pitch）/ 0xD07E（Yaw）。
 *
 * - 这三个属性不会推送 DevicePropChanged 事件，连接存在时约每 120ms 读取一次；
 * - 无会话 / 断开时每 500ms 检查连接恢复，并清空旧数据避免显示过期角度；
 * - 所有读取异常在轮询循环内消化（协程取消除外），不会中断循环。
 */
class LevelViewModel(
    private val getSession: () -> PtpIpSession?,
) : ViewModel() {
    private val _state = MutableStateFlow(LevelUiState())
    val state: StateFlow<LevelUiState> = _state.asStateFlow()

    private var pollJob: Job? = null
    @Volatile private var groupSession: PtpIpSession? = null
    @Volatile private var groupState: PropGroupState = PropGroupState.UNKNOWN

    /** 幂等启动轮询；重复调用不会创建第二个轮询任务。 */
    fun start() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val session = try {
                    getSession()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (session == null) {
                    publishDisconnected()
                    delay(IDLE_POLL_INTERVAL_MS)
                    continue
                }
                val cycleStartNs = System.nanoTime()
                var nextDelayMs = ACTIVE_POLL_INTERVAL_MS
                try {
                    val props = DevicePropController(session)
                    val (rawRoll, rawPitch, rawYaw) = readAngles(session, props)
                    publishReading(rawRoll, rawPitch, rawYaw)
                    // 按固定 60Hz 周期调度：把通信耗时计入间隔，快时补足、慢时立刻进入下一轮。
                    val elapsedMs = (System.nanoTime() - cycleStartNs) / 1_000_000L
                    nextDelayMs = (ACTIVE_POLL_INTERVAL_MS - elapsedMs).coerceAtLeast(0L)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 连接断开或底层 I/O 异常：退回未连接状态并按慢速节奏重试恢复。
                    publishDisconnected(
                        error = AppLanguage.tr(
                            "读取水平仪数据失败",
                            "Failed to read level data",
                        ),
                    )
                    nextDelayMs = IDLE_POLL_INTERVAL_MS
                }
                if (nextDelayMs > 0L) delay(nextDelayMs)
            }
        }
    }

    /**
     * 读取三项角度：优先用 RegisterDevicePropGroup + GetDevicePropValueList
     * 一次往返取回整组（0x943D/0x943F）；相机不支持或失败时回退为逐项读取。
     * 属性组注册在当前会话内持续有效，仅在会话对象变化时重新注册。
     */
    private suspend fun readAngles(
        session: PtpIpSession,
        props: DevicePropController,
    ): Triple<Long?, Long?, Long?> {
        if (groupSession !== session) {
            groupSession = session
            groupState = PropGroupState.UNKNOWN
        }
        if (groupState == PropGroupState.UNKNOWN) {
            val registered = try {
                props.registerPropGroup(LEVEL_PROP_GROUP, ANGLE_SPECS)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            groupState = if (registered) PropGroupState.READY else PropGroupState.UNSUPPORTED
            com.niconn.AppLog.d(
                "LEVEL",
                if (registered) "property group registered (single-command polling)"
                else "property group unavailable, fallback to individual reads",
            )
        }
        if (groupState == PropGroupState.READY) {
            val values = try {
                props.readPropGroupValues(LEVEL_PROP_GROUP)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (values != null) {
                val roll = values[PropSpecs.ANGLE_LEVEL.code]
                val pitch = values[PropSpecs.ANGLE_PITCH.code]
                val yaw = values[PropSpecs.ANGLE_YAW.code]
                if (roll != null || pitch != null || yaw != null) {
                    return Triple(roll, pitch, yaw)
                }
            }
        }
        return Triple(
            props.read(PropSpecs.ANGLE_LEVEL),
            props.read(PropSpecs.ANGLE_PITCH),
            props.read(PropSpecs.ANGLE_YAW),
        )
    }

    /** 取消轮询任务并释放；之后可再次调用 [start] 恢复。 */
    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }

    override fun onCleared() {
        stop()
    }

    private fun publishReading(rawRoll: Long?, rawPitch: Long?, rawYaw: Long?) {
        val rollAngle = LevelAngles.rawToDegrees(rawRoll)
        val pitchAngle = LevelAngles.rawToDegrees(rawPitch)
        val yawAngle = LevelAngles.rawToDegrees(rawYaw)
        _state.value = LevelUiState(
            connected = true,
            rollDegrees = rollAngle?.let { LevelAngles.normalizeRoll(it) },
            pitchDegrees = pitchAngle?.let { LevelAngles.normalizeTilt(it) },
            yawDegrees = yawAngle?.let { LevelAngles.normalizeTilt(it) },
            rollGreen = rollAngle?.let { LevelAngles.isRollAligned(it) } == true,
            pitchGreen = pitchAngle?.let { LevelAngles.isTiltAligned(it) } == true,
            yawGreen = yawAngle?.let { LevelAngles.isTiltAligned(it) } == true,
            rollOrientation = rollAngle?.let { LevelAngles.rollOrientation(it) }
                ?: CameraOrientation.LANDSCAPE,
            error = null,
        )
    }

    private fun publishDisconnected(error: String? = null) {
        _state.value = LevelUiState(connected = false, error = error)
    }

    private enum class PropGroupState { UNKNOWN, READY, UNSUPPORTED }

    private companion object {
        /** 目标刷新周期：约 60Hz（受相机响应/无线往返耗时限制）。 */
        const val ACTIVE_POLL_INTERVAL_MS = 16L
        const val IDLE_POLL_INTERVAL_MS = 500L
        const val LEVEL_PROP_GROUP = 1
        val ANGLE_SPECS = listOf(
            PropSpecs.ANGLE_LEVEL,
            PropSpecs.ANGLE_PITCH,
            PropSpecs.ANGLE_YAW,
        )
    }
}
