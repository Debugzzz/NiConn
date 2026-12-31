package com.niconn.tools.bracket

import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.protocol.NkOps
import com.niconn.protocol.PtpIpSession
import com.niconn.service.DevicePropController
import com.niconn.service.PropSpecs
import com.niconn.tools.bulb.BulbFormat
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class BracketCameraStatus(
    val exposureMode: Long? = null,
    val hdrMode: Long? = null,
    val exposureEvStep: Long? = null,
    val enableBracketing: Long? = null,
    val bracketingType: Long? = null,
    val aePattern: Long? = null,
    val aeStep: Long? = null,
    val aeOrder: Long? = null,
    val selectChangeFactor: Long? = null,
    val aeNextIndex: Long? = null,
    val wbPattern: Long? = null,
    val wbStep: Long? = null,
    val adlPattern: Long? = null,
    val adlStep: Long? = null,
    val userMode: Long? = null,
) {
    val connected: Boolean
        get() = exposureMode != null || enableBracketing != null || exposureEvStep != null
    val active: Boolean get() = enableBracketing == 1L
}

enum class BracketStage { PREPARE, WRITE, CAPTURE, RESTORE }

class BracketControllerException(
    val stage: BracketStage,
    val responseCode: Int? = null,
    message: String? = null,
    cause: Throwable? = null,
) : Exception(message ?: stage.name, cause)

/**
 * 自动包围相机控制：读取状态/快照、写入包围参数、逐张拍摄并等待相机就绪、结束后恢复设置。
 */
class BracketController(
    private val session: PtpIpSession,
    private val props: DevicePropController = DevicePropController(session),
    private val deviceReadyPollMs: Long = 100L,
    private val captureReadyTimeoutMs: Long = 10_000L,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    /** 读取相机拍摄模式与包围状态；逐属性容错，关键项全部不可读或连接 IO 失败时返回 null。 */
    suspend fun readStatus(): BracketCameraStatus? {
        return try {
            val exposureMode = safeRead(PropSpecs.EXPOSURE_MODE)
            val userMode = if (isUserMode(exposureMode)) {
                safeRead(PropSpecs.USER_MODE)
            } else {
                null
            }
            val status = BracketCameraStatus(
                exposureMode = exposureMode,
                hdrMode = safeRead(PropSpecs.HDR_MODE),
                exposureEvStep = safeRead(PropSpecs.EXPOSURE_EV_STEP),
                enableBracketing = safeRead(PropSpecs.ENABLE_BRACKETING),
                bracketingType = safeRead(PropSpecs.BRACKETING_TYPE),
                aePattern = safeRead(PropSpecs.AE_BRACKETING_PATTERN),
                aeStep = safeRead(PropSpecs.AE_BRACKETING_STEP),
                aeOrder = safeRead(PropSpecs.BRACKETING_ORDER),
                selectChangeFactor = safeRead(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR),
                aeNextIndex = safeRead(PropSpecs.AE_BRACKETING_COUNT),
                wbPattern = safeRead(PropSpecs.WB_BRACKETING_PATTERN),
                wbStep = safeRead(PropSpecs.WB_BRACKETING_STEP),
                adlPattern = safeRead(PropSpecs.ADL_BRACKETING_PATTERN),
                adlStep = safeRead(PropSpecs.ADL_BRACKETING_STEP),
                userMode = userMode,
            )
            status.takeIf { it.connected }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        }
    }

    private fun isUserMode(raw: Long?): Boolean =
        raw == BulbFormat.MODE_U1 || raw == BulbFormat.MODE_U2 || raw == BulbFormat.MODE_U3

    /** 读取包围相关属性快照（用于结束后恢复）；全部不可读或连接 IO 失败时返回 null。 */
    suspend fun readSnapshot(): BracketSnapshot? {
        return try {
            val snapshot = BracketSnapshot(
                enableBracketing = safeRead(PropSpecs.ENABLE_BRACKETING),
                bracketingType = safeRead(PropSpecs.BRACKETING_TYPE),
                aePattern = safeRead(PropSpecs.AE_BRACKETING_PATTERN),
                aeStep = safeRead(PropSpecs.AE_BRACKETING_STEP),
                bracketingOrder = safeRead(PropSpecs.BRACKETING_ORDER),
                selectChangeFactor = safeRead(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR),
                wbPattern = safeRead(PropSpecs.WB_BRACKETING_PATTERN),
                wbStep = safeRead(PropSpecs.WB_BRACKETING_STEP),
                adlPattern = safeRead(PropSpecs.ADL_BRACKETING_PATTERN),
                adlStep = safeRead(PropSpecs.ADL_BRACKETING_STEP),
            )
            snapshot.takeIf { it.hasAny }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        }
    }

    /** 写入包围参数并打开包围；失败抛 [BracketControllerException]（stage=WRITE）。 */
    suspend fun apply(draft: BracketDraft) {
        writeProp(PropSpecs.ENABLE_BRACKETING, 0L)
        writeProp(PropSpecs.BRACKETING_TYPE, draft.type.wireValue.toLong())
        when (draft.type) {
            BracketType.AE -> {
                val count = BracketPlan.normalizeAeCount(draft.aeCount, draft.aeStepEv)
                writeProp(PropSpecs.AE_BRACKETING_STEP, BracketPlan.aeStepCode(draft.aeStepEv).toLong())
                writeProp(PropSpecs.AE_BRACKETING_PATTERN, BracketPlan.patternForAeCount(count).toLong())
                writeProp(PropSpecs.BRACKETING_ORDER, draft.aeOrder.toLong())
                writeProp(PropSpecs.SELECT_BRACKET_CHANGE_FACTOR, draft.aeFactor.toLong())
            }
            BracketType.WB -> {
                val count = when {
                    draft.wbCount <= 3 -> 3
                    draft.wbCount <= 5 -> 5
                    draft.wbCount <= 7 -> 7
                    else -> 9
                }
                writeProp(PropSpecs.WB_BRACKETING_STEP, draft.wbStep.toLong())
                writeProp(PropSpecs.WB_BRACKETING_PATTERN, BracketPlan.patternForWbCount(count).toLong())
            }
            BracketType.ADL -> {
                val shots = draft.adlShots.coerceIn(2, 5)
                writeProp(PropSpecs.ADL_BRACKETING_STEP, BracketPlan.adlStepWire(draft.adlStep).toLong())
                writeProp(PropSpecs.ADL_BRACKETING_PATTERN, shots.toLong())
            }
        }
        writeProp(PropSpecs.ENABLE_BRACKETING, 1L)
        val enabled = try {
            props.read(PropSpecs.ENABLE_BRACKETING)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BracketControllerException(
                BracketStage.WRITE,
                null,
                writeFailedMessage(PropSpecs.ENABLE_BRACKETING.code),
                e,
            )
        }
        if (enabled != 1L) {
            throw BracketControllerException(
                BracketStage.WRITE,
                null,
                AppLanguage.tr(
                    "回读 EnableBracketing 未开启（0x%04X）",
                    "EnableBracketing readback was not on (0x%04X)",
                ).format(Locale.US, PropSpecs.ENABLE_BRACKETING.code),
            )
        }
    }

    /**
     * 触发一次拍摄并等待相机回到可拍摄状态：
     * DEVICE_BUSY 最多重试 5 次；随后轮询 DeviceReady 直到 OK（忙码持续轮询，超时/拒绝/IO 失败抛错）。
     */
    suspend fun captureOnce() {
        var busyRetries = 0
        while (true) {
            val response = try {
                session.sendCommand(NkOps.InitiateCaptureRecInMedia, listOf(-1, 0))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw BracketControllerException(
                    BracketStage.CAPTURE,
                    null,
                    connectionLostMessage(e),
                    e,
                )
            }
            if (response.code == NkOps.OK) break
            if (response.code == NkOps.DEVICE_BUSY && busyRetries < MAX_BUSY_RETRIES) {
                busyRetries += 1
                val retryDelay = deviceReadyPollMs.coerceAtLeast(0L)
                if (retryDelay > 0L) sleeper(retryDelay)
                continue
            }
            throw BracketControllerException(
                BracketStage.CAPTURE,
                response.code,
                captureRejectedMessage(response.code),
            )
        }

        val deadline = clock() + captureReadyTimeoutMs.coerceAtLeast(0L)
        while (true) {
            val ready = try {
                session.sendCommand(NkOps.DeviceReady)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw BracketControllerException(
                    BracketStage.CAPTURE,
                    null,
                    connectionLostMessage(e),
                    e,
                )
            }
            when {
                ready.code == NkOps.OK -> return
                isBusyCode(ready.code) -> {
                    val now = clock()
                    if (now >= deadline) {
                        throw BracketControllerException(
                            BracketStage.CAPTURE,
                            null,
                            captureTimeoutMessage(),
                        )
                    }
                    val remaining = deadline - now
                    val sleepMs = minOf(deviceReadyPollMs.coerceAtLeast(1L), remaining)
                    sleeper(sleepMs)
                }
                else -> throw BracketControllerException(
                    BracketStage.CAPTURE,
                    ready.code,
                    captureReadyFailedMessage(ready.code),
                )
            }
        }
    }

    /**
     * 取消/停止后、恢复设置前有界等待相机完成当前曝光：
     * 轮询 DeviceReady（忙码继续，OK 立即返回；超时/异常/非忙码错误直接返回，不抛异常）。
     */
    suspend fun settleBeforeRestore(timeoutMs: Long = 1_500L) {
        val deadline = clock() + timeoutMs.coerceAtLeast(0L)
        while (true) {
            val response = try {
                session.sendCommand(NkOps.DeviceReady)
            } catch (e: Exception) {
                return
            }
            when {
                response.code == NkOps.OK -> return
                isBusyCode(response.code) -> {
                    val now = clock()
                    if (now >= deadline) return
                    val remaining = deadline - now
                    val sleepMs = minOf(deviceReadyPollMs.coerceAtLeast(1L), remaining)
                    try {
                        sleeper(sleepMs)
                    } catch (e: Exception) {
                        return
                    }
                }
                else -> return
            }
        }
    }

    /** 读取 AE 包围下一张序号（0xD0C3），失败返回 null（取消仍抛出）。 */
    suspend fun readNextIndex(): Long? = try {
        safeRead(PropSpecs.AE_BRACKETING_COUNT)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        null
    }

    /** 读取 SilentMode（电子快门）：非 OK / 空数据 / 异常返回 null（取消仍抛出）。 */
    suspend fun readSilentMode(): Int? = try {
        val response = session.sendCommand(
            NkOps.GetDevicePropValueEx,
            listOf(SILENT_MODE_PROPERTY),
        )
        when {
            response.code != NkOps.OK -> {
                AppLog.d(
                    TAG,
                    "electronic shutter read SilentMode failed code=0x%04X"
                        .format(Locale.US, response.code),
                )
                null
            }
            response.data.isEmpty() -> {
                AppLog.d(TAG, "electronic shutter read SilentMode returned empty data")
                null
            }
            else -> response.data[0].toInt() and 0xFF
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.d(TAG, "electronic shutter read SilentMode failed: ${e.message}")
        null
    }

    /** 写入 SilentMode（电子快门）：返回是否成功；异常记录日志并返回 false（取消仍抛出）。 */
    suspend fun writeSilentMode(value: Int): Boolean = try {
        val response = session.sendCommandWithData(
            NkOps.SetDevicePropValueEx,
            listOf(SILENT_MODE_PROPERTY),
            byteArrayOf(value.toByte()),
        )
        if (response.code == NkOps.OK) {
            true
        } else {
            AppLog.d(
                TAG,
                "electronic shutter set SilentMode=$value failed code=0x%04X"
                    .format(Locale.US, response.code),
            )
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.d(TAG, "electronic shutter set SilentMode=$value failed: ${e.message}")
        false
    }

    /** 恢复 SilentMode 原值：失败仅记录日志，不抛出非取消异常。 */
    suspend fun restoreSilentMode(original: Int) {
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
     * 恢复包围设置：先关闭包围；按类型分组恢复对应 Pattern/Step（每组先切换 BracketingType）；
     * 最后写回原 BracketingType 与 EnableBracketing。逐项容错不抛异常，任一实际尝试的写失败
     * 返回 false；遇到 IOException（连接已断）立即停止后续写入。snapshot 为 null 时仅关闭包围
     * 并返回 false（无法确认原设置已恢复）。
     */
    suspend fun restore(snapshot: BracketSnapshot?): Boolean {
        if (snapshot == null) {
            runCatching { props.write(PropSpecs.ENABLE_BRACKETING, 0L) }
            return false
        }

        val steps = ArrayList<Pair<PropSpecs.PropSpec, Long>>()
        steps += PropSpecs.ENABLE_BRACKETING to 0L
        snapshot.bracketingOrder?.let { steps += PropSpecs.BRACKETING_ORDER to it }
        snapshot.selectChangeFactor?.let { steps += PropSpecs.SELECT_BRACKET_CHANGE_FACTOR to it }

        if (snapshot.aePattern != null || snapshot.aeStep != null) {
            val original = snapshot.bracketingType
            val aeType = if (original == 0L || original == 1L || original == 2L) original else 1L
            steps += PropSpecs.BRACKETING_TYPE to aeType
            snapshot.aeStep?.let { steps += PropSpecs.AE_BRACKETING_STEP to it }
            snapshot.aePattern?.let { steps += PropSpecs.AE_BRACKETING_PATTERN to it }
        }
        if (snapshot.wbPattern != null || snapshot.wbStep != null) {
            steps += PropSpecs.BRACKETING_TYPE to 3L
            snapshot.wbStep?.let { steps += PropSpecs.WB_BRACKETING_STEP to it }
            snapshot.wbPattern?.let { steps += PropSpecs.WB_BRACKETING_PATTERN to it }
        }
        if (snapshot.adlPattern != null || snapshot.adlStep != null) {
            steps += PropSpecs.BRACKETING_TYPE to 4L
            snapshot.adlStep?.let { steps += PropSpecs.ADL_BRACKETING_STEP to it }
            snapshot.adlPattern?.let { steps += PropSpecs.ADL_BRACKETING_PATTERN to it }
        }

        snapshot.bracketingType?.let { steps += PropSpecs.BRACKETING_TYPE to it }
        snapshot.enableBracketing?.let { steps += PropSpecs.ENABLE_BRACKETING to it }

        var ok = true
        var aborted = false
        for ((spec, value) in steps) {
            if (aborted) break
            val result = runCatching { props.write(spec, value) }
            if (!result.getOrDefault(false)) ok = false
            if (result.exceptionOrNull() is IOException) aborted = true
        }
        return ok
    }

    private suspend fun safeRead(spec: PropSpecs.PropSpec): Long? = try {
        props.read(spec)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun writeProp(spec: PropSpecs.PropSpec, value: Long) {
        val ok = try {
            props.write(spec, value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BracketControllerException(
                BracketStage.WRITE,
                null,
                writeFailedMessage(spec.code),
                e,
            )
        }
        if (!ok) {
            throw BracketControllerException(
                BracketStage.WRITE,
                null,
                writeFailedMessage(spec.code),
            )
        }
    }

    private fun isBusyCode(code: Int): Boolean =
        code == NkOps.DEVICE_BUSY || code == 0xA200 || code == 0xA201 || code == 0xA207

    private fun writeFailedMessage(propCode: Int): String = String.format(
        Locale.US,
        AppLanguage.tr(
            "写入包围属性失败（0x%04X）",
            "Failed to write bracketing property (0x%04X)",
        ),
        propCode,
    )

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
        const val MAX_BUSY_RETRIES = 5
        const val SILENT_MODE_PROPERTY = 0x0001D011
        const val TAG = "BRACKET"
    }
}
