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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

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
    private var catalogJob: Job? = null
    private var errorClearJob: Job? = null

    /** 排队中的写入数量（所有写入协程都在 Main 调度器上增减）。 */
    private var pendingWrites = 0

    /** 优化校准目录缓存（随 session 变化清空）；失败的数据集/能力列表允许后续刷新重试。 */
    private var pcSessionRef: PtpIpSession? = null
    private var pcDataList: List<PictureControlListItem> = emptyList()
    private var pcDataListLoaded = false

    /** 0x9443 返回但不在 ActivePicCtrlItem 描述枚举中的额外目录项（如云创优化校准），保持相机返回顺序。 */
    private var pcExtraItems: List<Int> = emptyList()
    private var pcCapList: Map<Int, PictureControlCapability> = emptyMap()
    private var pcCapListLoaded = false
    private val pcCapAttempted = mutableSetOf<Int>()
    private var pcConsecutiveFailures = 0

    /** 缓存中相机返回的优化校准注册名（item → registrationName）。 */
    private val pcNames = mutableMapOf<Int, String>()

    /** 切换 ActivePicCtrlItem 成功后，下一次刷新强制重新查询该 item 的默认数据与能力。 */
    private var pcForceItemRefresh: Int? = null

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

    /** 相机未连接时清空相机数据，避免参数页展示上一次连接的过期状态。 */
    fun markDisconnected() {
        _state.update { ParamsUiState(connected = false, busy = it.busy) }
    }

    /** 触发一次刷新（刷新按钮）；已有刷新进行中则合并忽略。 */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { refreshNow() }
    }

    /**
     * 实时向相机强制查询优化校准目录与当前项数据/能力（供打开优化校正面板时调用）。
     * 不复用目录缓存；不影响 busy，经 mutex 与轮询/写入串行，结束后复位 querying。
     */
    fun refreshPictureControlCatalog() {
        if (catalogJob?.isActive == true) return
        _state.update { it.copy(pictureControl = it.pictureControl.copy(querying = true)) }
        catalogJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(PC_CATALOG_TIMEOUT_MS) {
                    mutex.withLock { refreshPictureControlCatalogLocked() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 保留已有数据，不因一次主动查询失败误报 unsupported。
            } finally {
                _state.update { it.copy(pictureControl = it.pictureControl.copy(querying = false)) }
            }
        }
    }

    /** 立即刷新一次（挂起，供测试与轮询循环直接调用）。 */
    suspend fun refreshNow() {
        withTimeoutOrNull(REFRESH_TIMEOUT_MS) {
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
    }

    fun setMode(mode: ShootMode) {
        launchWrite(
            failureZh = "设置失败：相机拒绝了该模式",
            failureEn = "Set failed: the camera rejected the mode",
        ) { _, props ->
            props.write(PropSpecs.EXPOSURE_MODE, mode.raw)
        }
    }

    fun setValue(key: ParamKey, rawValue: Long) {
        launchWrite(
            failureZh = "设置失败：相机拒绝了该参数（可能当前模式不允许）",
            failureEn = "Set failed: the camera rejected the value (possibly not allowed in the current mode)",
        ) { _, props ->
            when {
                key.spec.type == PropType.STR -> {
                    val text = _state.value.items[key]?.optionLabels?.get(rawValue)
                    if (text == null) true else props.writeString(key.spec, text)
                }
                key.spec.code > 0xFFFF -> props.writeEx(key.spec, rawValue)
                else -> props.write(key.spec, rawValue)
            }
        }
    }

    /** 直接切换相机静音模式（电子快门，SilentMode 0x0001D011）。 */
    fun setElectronicShutter(enabled: Boolean) {
        val state = _state.value
        if (!state.connected) return
        if (state.electronicShutter == enabled) return
        launchWrite(
            failureZh = "设置失败：相机拒绝了电子快门设置（部分模式或闪光同步下不可用）",
            failureEn = "Set failed: the camera rejected the electronic shutter setting (possibly not allowed in this mode or with flash sync)",
        ) { _, props ->
            props.writeEx(PropSpecs.SILENT_MODE, if (enabled) 1L else 0L)
        }
    }

    /** 切换当前优化校准项（ActivePicCtrlItem）。锁定、未连接或与当前项相同时忽略。 */
    fun selectPictureControl(item: Int) {
        val state = _state.value
        if (PictureControlRules.lockReason(state) != null) return
        if (item == state.pictureControl.item) return
        launchWrite(
            failureZh = PC_SELECT_FAILURE_ZH,
            failureEn = PC_SELECT_FAILURE_EN,
        ) { session, _ ->
            val current = _state.value.pictureControl
            if (PictureControlRules.lockReason(_state.value) != null) return@launchWrite true
            if (item == current.item) return@launchWrite true
            val ok = PictureControlController(session).writeActiveItem(item)
            if (ok) pcForceItemRefresh = item
            ok
        }
    }

    /** 修改当前优化校准的某个可微调字段。锁定或参数未变化时忽略。 */
    fun updatePictureControlField(field: PictureControlField, value: Int) {
        val state = _state.value
        if (PictureControlRules.lockReason(state) != null) return
        if (state.pictureControl.item == null || state.pictureControl.data == null) return
        launchWrite(
            failureZh = PC_FIELD_FAILURE_ZH,
            failureEn = PC_FIELD_FAILURE_EN,
        ) { session, _ ->
            // 在互斥锁内基于最新状态重新应用字段，避免连续排队写入用旧快照互相覆盖。
            if (PictureControlRules.lockReason(_state.value) != null) return@launchWrite true
            val pc = _state.value.pictureControl
            val item = pc.item ?: return@launchWrite true
            val base = pc.data ?: return@launchWrite true
            val newData = PictureControlRules.withField(base, field, value)
            if (newData == base) return@launchWrite true
            PictureControlController(session).setData(item, true, newData)
        }
    }

    /** 将当前优化校准恢复为相机返回的默认参数。 */
    fun resetPictureControl() {
        val state = _state.value
        if (PictureControlRules.lockReason(state) != null) return
        if (state.pictureControl.item == null || state.pictureControl.data == null ||
            state.pictureControl.defaultData == null
        ) return
        launchWrite(
            failureZh = PC_FIELD_FAILURE_ZH,
            failureEn = PC_FIELD_FAILURE_EN,
        ) { session, _ ->
            if (PictureControlRules.lockReason(_state.value) != null) return@launchWrite true
            val pc = _state.value.pictureControl
            val item = pc.item ?: return@launchWrite true
            val defaultData = pc.defaultData ?: return@launchWrite true
            if (pc.data == null) return@launchWrite true
            PictureControlController(session).setData(item, true, defaultData)
        }
    }

    private fun launchWrite(
        failureZh: String,
        failureEn: String,
        write: suspend (PtpIpSession, DevicePropController) -> Boolean,
    ) {
        viewModelScope.launch {
            pendingWrites += 1
            _state.update { it.copy(busy = true) }
            try {
                val finished = withTimeoutOrNull(WRITE_TIMEOUT_MS) {
                    mutex.withLock {
                        val session = currentSession()
                        if (session == null) {
                            _state.update { ParamsUiState(connected = false, busy = it.busy) }
                            return@withLock
                        }
                        val props = DevicePropController(session)
                        val writeResult = try {
                            withTimeoutOrNull(COMMAND_TIMEOUT_MS) { write(session, props) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            false
                        }
                        val ok = writeResult == true
                        val timedOut = writeResult == null
                        if (ok) {
                            errorClearJob?.cancel()
                            errorClearJob = null
                            _state.update { it.copy(error = null) }
                        }
                        try {
                            withTimeoutOrNull(REFRESH_TIMEOUT_MS) { refreshLocked() }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // 回读失败不影响写入结果处理。
                        }
                        when {
                            timedOut -> showError(
                                AppLanguage.tr(
                                    TIMEOUT_ZH,
                                    TIMEOUT_EN,
                                ),
                            )
                            !ok -> showError(AppLanguage.tr(failureZh, failureEn))
                        }
                    }
                }
                if (finished == null) {
                    showError(AppLanguage.tr(TIMEOUT_ZH, TIMEOUT_EN))
                }
            } finally {
                pendingWrites = (pendingWrites - 1).coerceAtLeast(0)
                if (pendingWrites == 0) {
                    _state.update { it.copy(busy = false) }
                }
            }
        }
    }

    private fun showError(message: String) {
        _state.update { it.copy(error = message) }
        errorClearJob?.cancel()
        errorClearJob = viewModelScope.launch {
            delay(ERROR_CLEAR_MS)
            _state.update { current ->
                if (current.error == message) current.copy(error = null) else current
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
            clearPcCache()
            _state.update { ParamsUiState(connected = false, busy = it.busy) }
            return
        }
        if (pcSessionRef !== session) {
            clearPcCache()
            pcSessionRef = session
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
            if (spec.type == PropType.STR) {
                val desc = descSafe(props, spec)
                if (desc != null) {
                    anySuccess = true
                    val texts = desc.stringValues
                    val labels = texts.mapIndexed { index, text -> index.toLong() to text }.toMap()
                    val currentIndex = desc.stringCurrentValue
                        ?.let { current -> texts.indexOf(current).takeIf { it >= 0 }?.toLong() }
                        ?: old.rawValue
                    items = items + (key to ParamItemState(
                        rawValue = currentIndex,
                        options = texts.indices.map { it.toLong() },
                        readOnlyByCamera = !desc.getSet,
                        optionLabels = labels,
                    ))
                }
                continue
            }
            val extended = spec.code > 0xFFFF
            val desc = if (extended) descExSafe(props, spec) else descSafe(props, spec)
            val readValue: suspend () -> Long? = {
                if (extended) readExSafe(props, spec) else readSafe(props, spec)
            }
            if (desc != null) {
                anySuccess = true
                val raw = desc.currentValue ?: readValue() ?: old.rawValue
                val options = if (desc.values.isNotEmpty()) desc.values else old.options
                items = items + (key to ParamItemState(
                    rawValue = raw,
                    options = options,
                    readOnlyByCamera = !desc.getSet,
                    optionLabels = old.optionLabels,
                ))
            } else {
                val value = readValue()
                if (value != null) {
                    anySuccess = true
                    items = items + (key to old.copy(rawValue = value))
                }
            }
        }

        // 静音模式（电子快门，4 字节扩展属性）：读取失败保留上次值，不支持时保持 null。
        var electronicShutter = prev.electronicShutter
        val silentRaw = readExSafe(props, PropSpecs.SILENT_MODE)
        if (silentRaw != null) {
            anySuccess = true
            electronicShutter = silentRaw != 0L
        }

        // 先提交普通 8 项参数：后续优化校准阶段即使超时/被外层取消，也不丢失已读结果。
        if (anySuccess) {
            _state.update { current ->
                ParamsUiState(
                    connected = true,
                    loaded = true,
                    modeRaw = modeRaw,
                    modeCode = modeCode,
                    effectiveMode = effectiveMode,
                    items = items,
                    busy = current.busy,
                    lastSyncAtMs = System.currentTimeMillis(),
                    error = current.error,
                    pictureControl = current.pictureControl,
                    electronicShutter = electronicShutter,
                )
            }
        }

        // 优化校准阶段：独立短预算，不占用普通参数的提交路径。
        val pcPrev = if (anySuccess) _state.value.pictureControl else prev.pictureControl
        val pcResult = try {
            withTimeoutOrNull(PC_REFRESH_TIMEOUT_MS) {
                refreshPictureControl(session, pcPrev)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (pcResult != null && pcResult.second) {
            pcConsecutiveFailures = 0
            _state.update { current ->
                current.copy(
                    connected = true,
                    loaded = true,
                    pictureControl = pcResult.first.copy(
                        querying = current.pictureControl.querying,
                    ),
                    lastSyncAtMs = System.currentTimeMillis(),
                )
            }
        } else {
            pcConsecutiveFailures += 1
            // 超时/瞬时失败不立即判为不支持；连续失败达到阈值才置灰为“相机不支持”。
            if (!pcPrev.loaded && !pcPrev.unsupported && pcConsecutiveFailures >= PC_UNSUPPORTED_THRESHOLD) {
                _state.update { current ->
                    if (current.pictureControl.loaded) current
                    else current.copy(pictureControl = current.pictureControl.copy(unsupported = true))
                }
            }
        }
    }

    /**
     * 读取优化校准实时状态。每个相机调用独立 3 秒超时并吞掉单次失败；
     * 失败时返回 (prev, false)，是否判定“不支持”由调用方按连续失败阈值决定。
     * 每次轮询仍重新读取 ActivePicCtrlItem 描述：若相机枚举 values 可用，
     * 则目录项以相机实时枚举为准更新，而不只停留在首次缓存。
     */
    private suspend fun refreshPictureControl(
        session: PtpIpSession,
        prev: PictureControlState,
    ): Pair<PictureControlState, Boolean> {
        val controller = PictureControlController(session)
        return try {
            val activeDesc = pcCall { controller.activeItemDesc() }
            val activeValue = activeDesc?.currentValue ?: pcCall { controller.readActiveItem() }
            if (activeValue == null) {
                return prev to false
            }
            val item = activeValue.toInt()
            val readOnly = activeDesc?.let { !it.getSet } ?: prev.readOnly
            val descValues = activeDesc?.values?.map { it.toInt() }?.distinct().orEmpty()

            if (!pcDataListLoaded) {
                val dataList = pcCall { controller.fetchDataList() }
                if (dataList != null) {
                    pcDataList = dataList
                    pcDataListLoaded = true
                    updatePcExtraItems(descValues, dataList.map { it.item })
                    for (entry in dataList) {
                        updatePcName(pcNames, entry.item, entry.currentData.registrationName)
                    }
                }
            }
            if (!pcCapListLoaded) {
                val capList = pcCall { controller.fetchCapabilityList() }
                if (capList != null) {
                    pcCapList = capList.associate { it.item to it.capability }
                    pcCapListLoaded = true
                }
            }

            val catalogItems = pcDataList.map { it.item }.distinct()
            // 轮询时 desc.values 为准（缓存可能已过期，不能把相机已移除的旧项重新并入），
            // 但保留上次 0x9443 实时返回的额外项（如云创优化校准）；desc.values 为空时回退到缓存的 dataList。
            val items = buildPcItems(descValues, catalogItems, pcExtraItems, item)
            val listItem = pcDataList.firstOrNull { it.item == item }
            val sameItem = prev.item == item
            val forceItem = pcForceItemRefresh == item

            val fetchedData = pcCall { controller.fetchData(item, false) }
            val currentData = fetchedData
                ?: listItem?.currentData
                ?: if (sameItem) prev.data else null
            if (currentData != null) {
                updatePcName(pcNames, item, currentData.registrationName)
            }

            val defaultData = if (forceItem) {
                pcCall { controller.fetchData(item, true) }
                    ?: listItem?.defaultData
                    ?: if (sameItem) prev.defaultData else null
            } else {
                listItem?.defaultData
                    ?: pcCall { controller.fetchData(item, true) }
                    ?: if (sameItem) prev.defaultData else null
            }

            var capability: PictureControlCapability? = null
            if (forceItem) {
                // 切换成功后强制重新查询新选中项的能力，旧的 capability 列表缓存仅作失败回退。
                pcCapAttempted += item
                val fetchedCap = pcCall { controller.fetchCapability(item) }
                if (fetchedCap != null) {
                    pcCapList = pcCapList + (item to fetchedCap)
                    capability = fetchedCap
                }
                if (pcForceItemRefresh == item) pcForceItemRefresh = null
            }
            if (capability == null) capability = pcCapList[item]
            if (capability == null && item !in pcCapAttempted) {
                pcCapAttempted += item
                val fetchedCap = pcCall { controller.fetchCapability(item) }
                if (fetchedCap != null) {
                    pcCapList = pcCapList + (item to fetchedCap)
                    capability = fetchedCap
                }
            }
            if (capability == null && sameItem) capability = prev.capability

            val toneMode = pcCall { controller.readToneMode() }
            val hlgTone = if (toneMode != null) toneMode == TONE_MODE_HLG else prev.hlgTone

            val state = PictureControlState(
                loaded = currentData != null,
                item = item,
                data = currentData,
                defaultData = defaultData,
                capability = capability,
                items = items,
                readOnly = readOnly,
                hlgTone = hlgTone,
                unsupported = false,
                names = pcNames.toMap(),
            )
            state to true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            prev to false
        }
    }

    /**
     * 调用方需持有 [mutex]。强制重新查询相机当前优化校准目录与当前项的实时数据/能力，
     * 不使用目录缓存替代本次请求；部分失败时按相机返回与上次值合理回退。
     */
    private suspend fun refreshPictureControlCatalogLocked() {
        val session = currentSession() ?: return
        if (pcSessionRef !== session) {
            clearPcCache()
            pcSessionRef = session
        }
        val controller = PictureControlController(session)
        val prev = _state.value.pictureControl

        val activeDesc = pcCall { controller.activeItemDesc() }
        val activeValue = activeDesc?.currentValue ?: pcCall { controller.readActiveItem() }
            ?: return
        val item = activeValue.toInt()
        val readOnly = activeDesc?.let { !it.getSet } ?: prev.readOnly
        val descValues = activeDesc?.values?.map { it.toInt() }?.distinct().orEmpty()

        val oldDataList = pcDataList
        val oldCapMap = pcCapList
        val oldNames = pcNames.toMap()

        // 强制重新获取两个列表；失败时保留旧缓存仅用于字段/能力回退，不用于臆造目录项。
        val fetchedDataList = pcCall { controller.fetchDataList() }
        if (fetchedDataList != null) {
            pcDataList = fetchedDataList
            pcDataListLoaded = true
            // 成功返回时用本次 dataList 重建额外项（反映新增/删除）；失败时保留旧 extras。
            updatePcExtraItems(descValues, fetchedDataList.map { it.item })
        }
        val fetchedCapList = pcCall { controller.fetchCapabilityList() }
        if (fetchedCapList != null) {
            pcCapList = fetchedCapList.associate { it.item to it.capability }
            pcCapListLoaded = true
        }

        val sameItem = prev.item == item
        val listItem = (fetchedDataList ?: oldDataList).firstOrNull { it.item == item }
        val currentData = pcCall { controller.fetchData(item, false) }
            ?: listItem?.currentData
            ?: if (sameItem) prev.data else null
        val defaultData = pcCall { controller.fetchData(item, true) }
            ?: listItem?.defaultData
            ?: if (sameItem) prev.defaultData else null
        val fetchedCap = pcCall { controller.fetchCapability(item) }
        if (fetchedCap != null) {
            pcCapList = pcCapList + (item to fetchedCap)
            pcCapAttempted += item
        }
        val capability = fetchedCap
            ?: pcCapList[item]
            ?: oldCapMap[item]
            ?: if (sameItem) prev.capability else null

        val toneMode = pcCall { controller.readToneMode() }
        val hlgTone = if (toneMode != null) toneMode == TONE_MODE_HLG else prev.hlgTone

        val dataItems = fetchedDataList?.map { it.item }?.distinct().orEmpty()
        val items = buildPcItems(descValues, dataItems, pcExtraItems, item)

        val names = oldNames.toMutableMap()
        if (fetchedDataList != null) {
            for (entry in fetchedDataList) {
                updatePcName(names, entry.item, entry.currentData.registrationName)
            }
        }
        if (currentData != null) updatePcName(names, item, currentData.registrationName)

        // desc.values 中未出现在 dataList 的项，按需拉取 currentData 以收集相机注册名（限定次数）。
        val listDataItems = fetchedDataList?.map { it.item }?.toSet().orEmpty()
        var nameFetchCount = 0
        for (candidate in descValues) {
            if (candidate == item || candidate in listDataItems) continue
            if (nameFetchCount >= PC_NAME_FETCH_LIMIT) break
            nameFetchCount += 1
            val data = pcCall { controller.fetchData(candidate, false) }
            if (data != null) {
                updatePcName(names, candidate, data.registrationName)
            }
        }
        pcNames.clear()
        pcNames.putAll(names)
        pcConsecutiveFailures = 0

        val newPc = prev.copy(
            loaded = currentData != null,
            item = item,
            data = currentData,
            defaultData = defaultData,
            capability = capability,
            items = items,
            readOnly = readOnly,
            hlgTone = hlgTone,
            unsupported = false,
            names = names.toMap(),
        )
        _state.update { current ->
            current.copy(
                pictureControl = newPc.copy(querying = current.pictureControl.querying),
            )
        }
    }

    /**
     * 构建优化校准目录项：
     * - desc.values 非空时按相机枚举顺序在前，追加 0x9443 返回但不在描述枚举中的额外项（保持返回顺序）；
     * - desc.values 为空时使用相机 dataList 项（按既有顺序排序）；都缺失时回退到持久化的额外项；
     * - 最后补充当前 ActivePicCtrlItem（若不在上述列表中）。
     * 所有项均来自相机返回，不添加静态预设。
     */
    private fun buildPcItems(
        descValues: List<Int>,
        dataItems: List<Int>,
        extraItems: List<Int>,
        currentItem: Int,
    ): List<Int> {
        val result = LinkedHashSet<Int>()
        if (descValues.isNotEmpty()) {
            result.addAll(descValues)
            result.addAll(extraItems)
        } else {
            val fallback = if (dataItems.isNotEmpty()) dataItems else extraItems
            result.addAll(fallback.distinct().sortedWith(PC_ITEM_COMPARATOR))
        }
        result.add(currentItem)
        return result.toList()
    }

    /** desc.values 非空时记录 0x9443 中不属于描述枚举的额外项；desc.values 为空时不持久化额外项。 */
    private fun updatePcExtraItems(descValues: List<Int>, dataItems: List<Int>) {
        pcExtraItems = if (descValues.isEmpty()) {
            emptyList()
        } else {
            val descSet = descValues.toSet()
            dataItems.distinct().filter { it !in descSet }
        }
    }

    private fun updatePcName(names: MutableMap<Int, String>, item: Int, rawName: String?) {
        val name = rawName?.trim().orEmpty()
        if (name.isNotEmpty()) names[item] = name else names.remove(item)
    }

    private suspend fun <T> pcCall(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(COMMAND_TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun clearPcCache() {
        pcSessionRef = null
        pcDataList = emptyList()
        pcDataListLoaded = false
        pcExtraItems = emptyList()
        pcCapList = emptyMap()
        pcCapListLoaded = false
        pcCapAttempted.clear()
        pcNames.clear()
        pcForceItemRefresh = null
        pcConsecutiveFailures = 0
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
        withTimeoutOrNull(COMMAND_TIMEOUT_MS) { props.desc(spec) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun readSafe(
        props: DevicePropController,
        spec: PropSpecs.PropSpec,
    ): Long? = try {
        withTimeoutOrNull(COMMAND_TIMEOUT_MS) { props.read(spec) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun readExSafe(
        props: DevicePropController,
        spec: PropSpecs.PropSpec,
    ): Long? = try {
        withTimeoutOrNull(COMMAND_TIMEOUT_MS) { props.readEx(spec) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun descExSafe(
        props: DevicePropController,
        spec: PropSpecs.PropSpec,
    ): PtpDataCodec.PropDesc? = try {
        withTimeoutOrNull(COMMAND_TIMEOUT_MS) { props.descEx(spec) }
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
        catalogJob?.cancel()
        catalogJob = null
        errorClearJob?.cancel()
        errorClearJob = null
        super.onCleared()
    }

    companion object {
        const val POLL_MS = 800L
        private const val ERROR_CLEAR_MS = 3000L

        /** 单条相机命令超时。 */
        const val COMMAND_TIMEOUT_MS = 3000L

        /** 单次完整刷新的总超时（含锁等待）。 */
        const val REFRESH_TIMEOUT_MS = 5000L

        /** 优化校准读取阶段预算：需明显小于 [REFRESH_TIMEOUT_MS]，且普通参数已先行提交。 */
        private const val PC_REFRESH_TIMEOUT_MS = 1800L

        /** 主动实时查询优化校准目录的整体预算（含锁等待与所有命令）。 */
        private const val PC_CATALOG_TIMEOUT_MS = 4000L

        /** 为 desc.values 中缺失 dataList 的项补拉注册名时最多额外发起的命令数。 */
        private const val PC_NAME_FETCH_LIMIT = 8

        /** 连续读取优化校准失败达到该次数才判定为“相机不支持”，避免瞬时超时误报。 */
        private const val PC_UNSUPPORTED_THRESHOLD = 3

        private const val TONE_MODE_HLG = 2

        /** 单次写入的总超时（含锁等待、写入与回读）。 */
        const val WRITE_TIMEOUT_MS = 6000L

        private const val TIMEOUT_ZH = "设置超时：相机未响应"
        private const val TIMEOUT_EN = "Set timed out: the camera did not respond"

        private const val PC_SELECT_FAILURE_ZH =
            "设置失败：相机拒绝了该优化校准（可能当前模式不允许）"
        private const val PC_SELECT_FAILURE_EN =
            "Set failed: the camera rejected the picture control (possibly not allowed in the current mode)"
        private const val PC_FIELD_FAILURE_ZH = "设置失败：相机拒绝了该优化校准参数"
        private const val PC_FIELD_FAILURE_EN = "Set failed: the camera rejected the picture control setting"

        private fun pcItemRank(item: Int): Int = when (item) {
            in 1..11 -> 0
            in 101..120 -> 1
            in 201..209 -> 2
            else -> 3
        }

        private val PC_ITEM_COMPARATOR = compareBy<Int>({ pcItemRank(it) }, { it })

        private const val U1_RAW = 0x8050L
        private const val U2_RAW = 0x8051L
        private const val U3_RAW = 0x8052L
        private val U_MODE_RAWS = setOf(U1_RAW, U2_RAW, U3_RAW)

        /** UserMode（0xD0FC，UINT8），仅 U1/U2/U3 时读取。 */
        private val USER_MODE = PropSpecs.PropSpec(0xD0FC, PropType.UINT8)
    }
}
