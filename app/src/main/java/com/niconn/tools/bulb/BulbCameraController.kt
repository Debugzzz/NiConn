package com.niconn.tools.bulb

import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 相机原始曝光设置快照；读取失败 / 不支持的项为 null。 */
data class BulbCameraSnapshot(
    val exposureMode: Long? = null,
    val shutter: Long? = null,
    val shutterSpeed: Long? = null,
) {
    val hasAny: Boolean
        get() = exposureMode != null || shutter != null || shutterSpeed != null
}

/** 相机 B 门控制失败原因，供上层映射为本地化提示。 */
enum class BulbCameraError {
    ALREADY_ACTIVE,
    WRITE_EXPOSURE_MODE_FAILED,
    WRITE_SHUTTER_FAILED,
    WRITE_SHUTTER_SPEED_FAILED,
    INITIATE_REJECTED,
    INITIATE_FAILED,
    DEVICE_READY_FAILED,
    START_TIMEOUT,
    TERMINATE_FAILED,
    STOP_FAILED,
}

class BulbCameraException(
    val error: BulbCameraError,
    val responseCode: Int? = null,
    cause: Throwable? = null,
) : Exception(
    if (responseCode != null) {
        "${error.name} (0x${responseCode.toString(16)})"
    } else {
        error.name
    },
    cause,
)

/**
 * 相机 B 门远程控制（Z50II MTP 规范流程）：
 *
 * 1. 读取并保存原始 EXPOSURE_MODE / SHUTTER / SHUTTER_SPEED（失败项记 null，不阻断）；
 * 2. 写入 EXPOSURE_MODE=M(1)、SHUTTER=0xFFFFFFFF、SHUTTER_SPEED=0xFFFFFFFF；
 * 3. 发送 InitiateCaptureRecInMedia([-1, 0])，反复 DeviceReady 直到 BULB_RELEASE_BUSY 表示开始曝光；
 * 4. 停止时发送 TerminateCapture([0, 0])，尽力轮询 DeviceReady 直到 OK（超时/异常不卡死），
 *    最后恢复原始设置中成功读取到的项。
 *
 * 清理逻辑幂等：同一轮曝光的 Terminate / 恢复只执行一次，可在异常、取消或重复停止时安全调用；
 * 异常与取消路径使用 NonCancellable 保证清理动作尽量执行。
 */
class BulbCameraController(
    private val session: PtpIpSession,
    private val props: DevicePropController = DevicePropController(session),
    private val pollIntervalMs: Long = 200L,
    private val startTimeoutMs: Long = 5_000L,
    private val stopReadyTimeoutMs: Long = 3_000L,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    private val opMutex = Mutex()
    @Volatile private var active: Boolean = false
    @Volatile private var exposing: Boolean = false
    @Volatile private var originalSnapshot: BulbCameraSnapshot? = null
    private var needsTerminate: Boolean = false
    private var needsRestore: Boolean = false

    /** 当前是否有一轮已开始或正在清理的 B 门控制。 */
    val isCapturing: Boolean get() = active

    /** 相机是否已确认进入 B 门曝光（收到 BULB_RELEASE_BUSY）。 */
    val isExposing: Boolean get() = exposing

    /** 最近一次读取到的相机原始设置快照。 */
    val original: BulbCameraSnapshot? get() = originalSnapshot

    /** 读取相机当前的曝光模式 / 快门 / ShutterSpeed；单项失败记 null。 */
    suspend fun readSnapshot(): BulbCameraSnapshot {
        val mode = readProp(PropSpecs.EXPOSURE_MODE)
        val shutter = readProp(PropSpecs.SHUTTER)
        val shutterSpeed = readProp(PropSpecs.SHUTTER_SPEED)
        return BulbCameraSnapshot(
            exposureMode = mode,
            shutter = shutter,
            shutterSpeed = shutterSpeed,
        )
    }

    /**
     * 设置 M 档 + Bulb 并启动曝光，直到相机返回 BULB_RELEASE_BUSY。
     * 成功返回相机原始设置快照；任意关键步骤失败都会尽力恢复并抛出 [BulbCameraException]。
     */
    suspend fun startCapture(): BulbCameraSnapshot = opMutex.withLock {
        if (active) throw BulbCameraException(BulbCameraError.ALREADY_ACTIVE)
        active = true
        exposing = false
        needsTerminate = false
        needsRestore = false
        originalSnapshot = null
        try {
            val snapshot = readSnapshot()
            originalSnapshot = snapshot
            needsRestore = snapshot.hasAny

            writePropOrThrow(
                spec = PropSpecs.EXPOSURE_MODE,
                value = BulbFormat.MODE_M,
                error = BulbCameraError.WRITE_EXPOSURE_MODE_FAILED,
            )
            writePropOrThrow(
                spec = PropSpecs.SHUTTER,
                value = BulbFormat.BULB_RAW,
                error = BulbCameraError.WRITE_SHUTTER_FAILED,
            )
            writePropOrThrow(
                spec = PropSpecs.SHUTTER_SPEED,
                value = BulbFormat.BULB_RAW,
                error = BulbCameraError.WRITE_SHUTTER_SPEED_FAILED,
            )

            val initiate = try {
                session.sendCommand(NkOps.InitiateCaptureRecInMedia, listOf(-1, 0))
            } catch (e: CancellationException) {
                // 命令可能已发出，清理时尽量 Terminate
                needsTerminate = true
                throw e
            } catch (e: Exception) {
                needsTerminate = true
                throw BulbCameraException(BulbCameraError.INITIATE_FAILED, cause = e)
            }
            if (initiate.code != NkOps.OK) {
                // 明确被相机拒绝：未启动拍摄，无需 Terminate，只需恢复原设置
                throw BulbCameraException(
                    BulbCameraError.INITIATE_REJECTED,
                    responseCode = initiate.code,
                )
            }
            needsTerminate = true
            awaitBulbRelease()
            exposing = true
            snapshot
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                terminateAndRestoreLocked(waitReady = true)
            }
            throw when (e) {
                is BulbCameraException -> e
                is CancellationException -> e
                else -> BulbCameraException(BulbCameraError.INITIATE_FAILED, cause = e)
            }
        }
    }

    /**
     * 结束 B 门曝光：发送 TerminateCapture、尽力等待相机空闲，再恢复原始设置。
     * 幂等：从未启动或已清理完成时直接返回；Terminate 失败时仍会恢复设置并抛出异常。
     */
    suspend fun stopCapture() {
        opMutex.withLock {
            if (!active && !needsTerminate && !needsRestore) return@withLock
            val error = withContext(NonCancellable) {
                terminateAndRestoreLocked(waitReady = true)
            }
            if (error != null) throw error
        }
    }

    private suspend fun readProp(spec: PropSpecs.PropSpec): Long? =
        try {
            props.read(spec)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun writePropOrThrow(
        spec: PropSpecs.PropSpec,
        value: Long,
        error: BulbCameraError,
    ) {
        val ok = try {
            props.write(spec, value)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!ok) throw BulbCameraException(error)
    }

    /** 反复 DeviceReady，直到返回 BULB_RELEASE_BUSY；DEVICE_BUSY / OK 继续，超时或其他错误失败。 */
    private suspend fun awaitBulbRelease() {
        val interval = pollIntervalMs.coerceAtLeast(1L)
        val maxPolls = ((startTimeoutMs / interval) + 1L).coerceIn(1L, 100_000L).toInt()
        val deadline = clock() + startTimeoutMs
        var polls = 0
        while (true) {
            val response = try {
                session.sendCommand(NkOps.DeviceReady, emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw BulbCameraException(BulbCameraError.DEVICE_READY_FAILED, cause = e)
            }
            when (response.code) {
                NkOps.BULB_RELEASE_BUSY -> return
                NkOps.DEVICE_BUSY, NkOps.OK, NkOps.SILENT_RELEASE_BUSY -> Unit
                else -> throw BulbCameraException(
                    BulbCameraError.DEVICE_READY_FAILED,
                    responseCode = response.code,
                )
            }
            polls++
            if (polls >= maxPolls || clock() >= deadline) {
                throw BulbCameraException(BulbCameraError.START_TIMEOUT)
            }
            sleeper(pollIntervalMs)
        }
    }

    /** 停止后尽力轮询 DeviceReady 直到 OK；超时、其他错误或异常都直接返回，不阻塞清理。 */
    private suspend fun awaitDeviceReadyLocked() {
        val interval = pollIntervalMs.coerceAtLeast(1L)
        val maxPolls = ((stopReadyTimeoutMs / interval) + 1L).coerceIn(1L, 100_000L).toInt()
        val deadline = clock() + stopReadyTimeoutMs
        var polls = 0
        while (polls < maxPolls) {
            val response = try {
                session.sendCommand(NkOps.DeviceReady, emptyList())
            } catch (_: Exception) {
                return
            }
            when (response.code) {
                NkOps.OK -> return
                NkOps.DEVICE_BUSY, NkOps.BULB_RELEASE_BUSY, NkOps.SILENT_RELEASE_BUSY -> Unit
                else -> return
            }
            polls++
            if (clock() >= deadline) return
            try {
                sleeper(pollIntervalMs)
            } catch (_: Exception) {
                return
            }
        }
    }

    /**
     * 单轮清理（Terminate → 等待空闲 → 恢复），由调用方保证在 NonCancellable / 互斥区内执行。
     * 返回 Terminate 失败异常（若有）；恢复失败静默忽略，不影响其余恢复项。
     */
    private suspend fun terminateAndRestoreLocked(waitReady: Boolean): BulbCameraException? {
        var terminateError: BulbCameraException? = null
        if (needsTerminate) {
            needsTerminate = false
            exposing = false
            val response = try {
                session.sendCommand(NkOps.TerminateCapture, listOf(0, 0))
            } catch (e: Exception) {
                terminateError = BulbCameraException(BulbCameraError.TERMINATE_FAILED, cause = e)
                null
            }
            if (response != null) {
                if (response.code != NkOps.OK && response.code != NkOps.CAPTURE_ALREADY_TERMINATED) {
                    terminateError = BulbCameraException(
                        BulbCameraError.TERMINATE_FAILED,
                        responseCode = response.code,
                    )
                } else if (waitReady) {
                    awaitDeviceReadyLocked()
                }
            }
        }
        restoreLocked()
        active = false
        exposing = false
        return terminateError
    }

    /** 只恢复成功读到的原始值；先恢复快门（相机仍在 M 档时更可靠），最后恢复拍摄模式。 */
    private suspend fun restoreLocked() {
        if (!needsRestore) return
        needsRestore = false
        val snapshot = originalSnapshot ?: return
        snapshot.shutter?.let { writeQuietly(PropSpecs.SHUTTER, it) }
        snapshot.shutterSpeed?.let { writeQuietly(PropSpecs.SHUTTER_SPEED, it) }
        snapshot.exposureMode?.let { writeQuietly(PropSpecs.EXPOSURE_MODE, it) }
    }

    private suspend fun writeQuietly(spec: PropSpecs.PropSpec, value: Long) {
        try {
            props.write(spec, value)
        } catch (e: CancellationException) {
            // 清理处于 NonCancellable，仍尽力写下一项
        } catch (_: Exception) {
        }
    }
}
