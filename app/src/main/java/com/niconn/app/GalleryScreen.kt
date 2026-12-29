package com.niconn.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.niconn.protocol.PtpDataCodec
import com.niconn.protocol.PtpIpSession
import com.niconn.service.AppSettingsStore
import com.niconn.service.GalleryController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun GalleryScreen(viewModel: ConnectionViewModel, settings: AppSettingsStore) {
    val context = LocalContext.current
    val galleryViewModel: GalleryViewModel = viewModel {
        GalleryViewModel(
            getSession = { viewModel.liveSession },
            // 相机维度隔离缓存；guid 优先，缺失时退回实例名。调用时实时读取，
            // 换相机重连后自动落到新相机的缓存目录。
            getThumbCache = {
                val cam = viewModel.savedCamera.value
                val key = cam?.guid ?: cam?.instanceName ?: "default"
                com.niconn.service.ThumbCache(context.cacheDir, key)
            },
            getFullCache = {
                val cam = viewModel.savedCamera.value
                val key = cam?.guid ?: cam?.instanceName ?: "default"
                // 版本化缓存目录：旧版对 JPEG 误做了内嵌预览提取，换目录自动使旧缓存失效
                com.niconn.service.ThumbCache(context.cacheDir, key, rootName = "camera-full-v2")
            },
            getFhdCache = {
                val cam = viewModel.savedCamera.value
                val key = cam?.guid ?: cam?.instanceName ?: "default"
                com.niconn.service.ThumbCache(context.cacheDir, key, rootName = "camera-fhd-v1")
            },
        )
    }
    val session = viewModel.liveSession
    val items by galleryViewModel.items.collectAsState()
    val thumbs by galleryViewModel.thumbs.collectAsState()
    val selection by galleryViewModel.selection.collectAsState()
    // 滑动多选：pointerInput 闭包常驻，用 rememberUpdatedState 读取最新条目与选择集合
    val latestItems = rememberUpdatedState(items)
    val latestSelection = rememberUpdatedState(selection)
    val haptic = LocalHapticFeedback.current
    val downloading by galleryViewModel.downloading.collectAsState()
    val downloadProgress by galleryViewModel.downloadProgress.collectAsState()
    val cancelling by galleryViewModel.cancelling.collectAsState()
    val error by galleryViewModel.error.collectAsState()
    val filter by galleryViewModel.filter.collectAsState()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewHandle by remember { mutableStateOf<Int?>(null) }
    var lastPreviewHandle by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) { galleryViewModel.refresh() }

    // 全屏看图期间暂停缩略图预取：原图请求与预取共用一条串行会话，
    // 不暂停会被排队中的缩略图挡住（点开一直转圈的根因）
    LaunchedEffect(previewHandle) {
        galleryViewModel.setPrefetchPaused(previewHandle != null)
    }

    // 滚动预取：可见窗口上报给 ViewModel（可见优先 + 预取下一屏，按距离排序）
    LaunchedEffect(items) {
        snapshotFlow {
            val info = galleryViewModel.gridState.layoutInfo
            Triple(
                info.visibleItemsInfo.firstOrNull()?.index ?: 0,
                info.visibleItemsInfo.lastOrNull()?.index ?: 0,
                info.visibleItemsInfo.size,
            )
        }.distinctUntilChanged().collect { (first, last, size) ->
            galleryViewModel.requestWindow(first, last, size, items.size)
        }
    }
    // 记录最后看图句柄，保证关闭动画期间内容不消失
    LaunchedEffect(previewHandle) {
        if (previewHandle != null) lastPreviewHandle = previewHandle
    }

    Box(Modifier.fillMaxSize().background(Graphite.bg)) {
        Column(Modifier.fillMaxSize()) {
            // 顶部：大标题 + 计数 + 刷新
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.gallery_title),
                    color = Graphite.text,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.gallery_count, items.size),
                    color = Graphite.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(
                    visible = downloading,
                    enter = fadeIn(tween(Motion.FAST)),
                    exit = fadeOut(tween(Motion.FAST)),
                ) {
                    CircularProgressIndicator(
                        color = Graphite.accentText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp).padding(end = 2.dp),
                    )
                }
                // 格式筛选：ALL / JPG / NEF（刷新按钮左侧）
                val filterLabels = mapOf(
                    GalleryFilter.ALL to stringResource(R.string.gallery_filter_all),
                    GalleryFilter.JPG to stringResource(R.string.gallery_filter_jpg),
                    GalleryFilter.NEF to stringResource(R.string.gallery_filter_nef),
                )
                GraphiteSegmented(
                    options = GalleryFilter.entries.toList(),
                    selected = filter,
                    modifier = Modifier.width(112.dp),
                    height = 34.dp,
                    fontSize = 11,
                    label = { filterLabels[it] ?: "" },
                    onSelect = { galleryViewModel.setFilter(it) },
                )
                Spacer(Modifier.width(6.dp))
                GraphiteIconButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.gallery_refresh),
                    onClick = { galleryViewModel.refresh() },
                    background = Graphite.surface,
                    tint = Graphite.muted,
                    size = 32,
                )
                Spacer(Modifier.width(4.dp))
                GraphiteIconButton(
                    icon = Icons.Filled.FolderOpen,
                    contentDescription = stringResource(R.string.gallery_open_download_folder),
                    onClick = {
                        if (!DownloadStorage.openFolder(context)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.gallery_download_folder_unavailable),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    background = Graphite.surface,
                    tint = Graphite.muted,
                    size = 32,
                )
                Spacer(Modifier.width(4.dp))
                val canSelectAll = !downloading && items.isNotEmpty()
                val allSelected = items.isNotEmpty() && selection.size == items.size
                GraphiteIconButton(
                    icon = Icons.Filled.SelectAll,
                    contentDescription = stringResource(
                        if (allSelected) R.string.gallery_deselect_all else R.string.gallery_select_all,
                    ),
                    onClick = {
                        if (canSelectAll) galleryViewModel.toggleSelectAll()
                    },
                    background = Graphite.surface,
                    tint = when {
                        !canSelectAll -> Graphite.muted.copy(alpha = 0.35f)
                        allSelected -> Graphite.accentText
                        else -> Graphite.muted
                    },
                    size = 32,
                )
            }
            AnimatedVisibility(
                visible = downloadProgress != null,
                enter = fadeIn(tween(Motion.FAST)),
                exit = fadeOut(tween(Motion.FAST)),
            ) {
                downloadProgress?.let {
                    DownloadProgressBanner(
                        progress = it,
                        cancelling = cancelling,
                        onCancel = { galleryViewModel.cancelDownload() },
                    )
                }
            }
            AnimatedVisibility(
                visible = error != null,
                enter = fadeIn(tween(Motion.FAST)),
                exit = fadeOut(tween(Motion.FAST)),
            ) {
                Text(
                    error ?: "",
                    color = Graphite.danger,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            Box(Modifier.fillMaxSize()) {
                if (items.isEmpty() && error == null) {
                    GraphiteEmptyHint(
                        text = stringResource(
                            if (filter == GalleryFilter.ALL) R.string.gallery_empty
                            else R.string.gallery_filter_empty
                        ),
                        modifier = Modifier.align(Alignment.Center).padding(bottom = 80.dp),
                    )
                }
                val gridColumns by settings.gridColumns.collectAsState()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    state = galleryViewModel.gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectGalleryDragSelect(
                                gridState = galleryViewModel.gridState,
                                itemsState = latestItems,
                                selectionState = latestSelection,
                                onSelect = { handle -> galleryViewModel.addSelection(handle) },
                                onSetSelection = { handle, selected -> galleryViewModel.setSelection(handle, selected) },
                                onLongPressFeedback = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                            )
                        },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(items, key = { it.handle }, contentType = { "photo" }) { item ->
                        // 缩略图来自独立 map：到达时只更新对应格子，不重建网格列表
                        GalleryCell(
                            item = item,
                            thumb = thumbs[item.handle],
                            selected = item.handle in selection,
                            selectionMode = selection.isNotEmpty(),
                            onClick = {
                                if (selection.isEmpty()) {
                                    previewHandle = item.handle
                                } else {
                                    galleryViewModel.toggleSelect(item.handle)
                                }
                            },
                        )
                    }
                }
                // 右侧快速滚动条：滚动时淡入，可按住上下拖动定位
                val gridState = galleryViewModel.gridState
                val layoutInfo = gridState.layoutInfo
                val total = layoutInfo.totalItemsCount
                val visible = layoutInfo.visibleItemsInfo.size
                if (total > 0 && visible > 0 && total > visible) {
                    var trackHeightPx by remember { mutableStateOf(0f) }
                    var dragging by remember { mutableStateOf(false) }
                    var thumbCenterPx by remember { mutableStateOf(0f) }
                    val barAlpha by animateFloatAsState(
                        targetValue = if (dragging || gridState.isScrollInProgress) 1f else 0f,
                        animationSpec = tween(Motion.FAST),
                        label = "scrollbar",
                    )
                    val scope = rememberCoroutineScope()
                    val thumbH = (trackHeightPx * visible / total).coerceAtLeast(48f)
                    val trackRange = (trackHeightPx - thumbH).coerceAtLeast(1f)
                    val progress = (
                        (layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: 0).toFloat() /
                            (total - visible)
                        ).coerceIn(0f, 1f)
                    if (!dragging) thumbCenterPx = thumbH / 2f + trackRange * progress
                    fun scrollToProgress(p: Float) {
                        val maxIdx = total - visible
                        val idx = (p * maxIdx).toInt().coerceIn(0, maxIdx)
                        val avg = layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 0
                        val frac = p * maxIdx - idx
                        scope.launch { gridState.scrollToItem(idx, (frac * avg).toInt()) }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(24.dp)
                            .padding(vertical = 8.dp)
                            .onSizeChanged { trackHeightPx = it.height.toFloat() }
                            .pointerInput(total, visible, trackHeightPx) {
                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        dragging = true
                                        val p = ((offset.y - thumbH / 2f).coerceIn(0f, trackRange)) / trackRange
                                        thumbCenterPx = thumbH / 2f + trackRange * p
                                        scrollToProgress(p)
                                    },
                                    onDragEnd = { dragging = false },
                                    onDragCancel = { dragging = false },
                                ) { change, dragAmount ->
                                    change.consume()
                                    thumbCenterPx = (thumbCenterPx + dragAmount)
                                        .coerceIn(thumbH / 2f, thumbH / 2f + trackRange)
                                    scrollToProgress((thumbCenterPx - thumbH / 2f) / trackRange)
                                }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 6.dp)
                                .width(4.dp)
                                .height(with(LocalDensity.current) { thumbH.toDp() })
                                .graphicsLayer { translationY = thumbCenterPx - thumbH / 2f }
                                .alpha(barAlpha)
                                .background(Graphite.accentText, RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }
        }

        // 底部悬浮操作条：选中时滑入
        AnimatedVisibility(
            visible = selection.isNotEmpty(),
            enter = fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)) +
                slideInVertically(tween(Motion.MEDIUM, easing = Motion.easeOut)) { it / 2 },
            exit = fadeOut(tween(Motion.FAST, easing = Motion.easeIn)) +
                slideOutVertically(tween(Motion.FAST, easing = Motion.easeIn)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SelectionBar(
                count = selection.size,
                downloading = downloading,
                onDownload = { galleryViewModel.downloadSelected(context) },
                onDelete = { showDeleteConfirm = true },
            )
        }

        // 全屏看图：缩放淡入 / 淡出
        AnimatedVisibility(
            visible = previewHandle != null,
            enter = fadeIn(tween(200, easing = Motion.easeOut)) +
                scaleIn(initialScale = 0.96f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f)),
            exit = fadeOut(tween(Motion.FAST, easing = Motion.easeIn)) +
                scaleOut(targetScale = 0.97f, animationSpec = tween(Motion.FAST, easing = Motion.easeIn)),
            modifier = Modifier.fillMaxSize(),
        ) {
            lastPreviewHandle?.let { handle ->
                // 大图查看器跟随主题（浅色模式为浅底，深色模式为深底），不再强制黑底
                FullImageOverlay(
                    handle = handle,
                    session = session,
                    thumbnail = thumbs[handle],
                    loadQuickPreview = { galleryViewModel.loadQuickPreview(handle) },
                    loadSharpPreview = { galleryViewModel.loadSharpPreview(handle) },
                    loadHiResPreview = { galleryViewModel.loadHiResPreview(handle) },
                    loadPhotoExif = { galleryViewModel.loadPhotoExif(handle) },
                    onClose = { previewHandle = null },
                )
            }
        }
    }

    if (showDeleteConfirm) {
        GraphiteAlert(
            title = stringResource(R.string.gallery_delete_confirm_title),
            onDismiss = { showDeleteConfirm = false },
            confirmText = stringResource(R.string.gallery_delete),
            onConfirm = { galleryViewModel.deleteSelected() },
            destructive = true,
            hasBody = true,
        ) {
            Text(
                stringResource(R.string.gallery_delete_confirm_body, selection.size),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = Graphite.muted,
            )
        }
    }
}

/**
 * 相册网格的滑动多选手势（在 Initial 阶段处理，优先于格子点击与列表滚动）：
 *
 * 1. 未进入选择模式时：长按超过 longPressTimeout 选中锚点格子并进入选择模式，
 *    按住继续滑动仍可加选；长按前抬手、单指滚动或双指操作都直接放行，不消费事件。
 * 2. 选择模式已开启后：
 *    - **单指点按**：切换这张照片的选中 / 取消；
 *    - **单指滑动**：进入刷选 —— 第一根手指落点未选中则滑过的格子全部选中；
 *      落点已选中则滑过的格子全部取消（滑一次选择，再滑一次取消）；
 *    - **双指滑动**：手势直接放行给 LazyVerticalGrid，整个界面正常滚动；
 *    - 刷选时沿轨迹采样，贴近上下边缘自动滚动，方便跨屏连续选 / 取消。
 * 3. 刷选期间消费事件，阻止列表滚动与格子点击；全部手指抬起后结束。
 */
private suspend fun PointerInputScope.detectGalleryDragSelect(
    gridState: LazyGridState,
    itemsState: State<List<GalleryViewModel.GalleryItem>>,
    selectionState: State<Set<Int>>,
    onSelect: (Int) -> Unit,
    onSetSelection: (Int, Boolean) -> Unit,
    onLongPressFeedback: () -> Unit,
) {
    val stepPx = 10.dp.toPx().coerceAtLeast(1f)
    val edgePx = 56.dp.toPx().coerceAtLeast(1f)
    val autoScrollPx = 12.dp.toPx().coerceAtLeast(1f)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop

        if (selectionState.value.isNotEmpty()) {
            // ===== 选择模式：单指点按切换，单指滑动刷选 / 擦除，双指滑动滚动 =====
            var lastX = down.position.x
            var lastY = down.position.y
            var brushStarted = false
            var cancelled = false
            while (!cancelled && !brushStarted) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                val primary = event.changes.firstOrNull { it.id == down.id }
                if (pressed.size >= 2) {
                    // 双指：不消费任何事件，交由列表滚动处理
                    cancelled = true
                } else if (primary == null || !primary.pressed) {
                    // 单指点按：交给格子的 clickable 切换选中
                    cancelled = true
                } else {
                    lastX = primary.position.x
                    lastY = primary.position.y
                    if (hypot(lastX - down.position.x, lastY - down.position.y) > slop) {
                        // 单指开始滑动：进入刷选 / 擦除，并消费触发滑动的这次事件阻止列表滚动
                        event.changes.forEach { it.consume() }
                        brushStarted = true
                    }
                }
            }
            if (!brushStarted) return@awaitEachGesture

            // 以第一根手指落点的照片当前状态决定本次模式：未选 → 刷选；已选 → 擦除
            val startCells = visibleGridCells(gridState, itemsState.value)
            val anchorHandle = GalleryDragSelect.hitHandle(startCells, down.position.x, down.position.y)
            val paintSelected = anchorHandle == null || anchorHandle !in selectionState.value
            if (anchorHandle != null) onSetSelection(anchorHandle, paintSelected)
            GalleryDragSelect.handlesAlong(
                startCells,
                down.position.x, down.position.y,
                lastX, lastY,
                stepPx,
            ).forEach { onSetSelection(it, paintSelected) }

            var prevX = lastX
            var prevY = lastY
            while (true) {
                val edgeDelta = autoScrollDelta(prevY, size.height.toFloat(), edgePx, autoScrollPx)
                val event = if (edgeDelta != 0f) {
                    withTimeoutOrNull(16L) { awaitPointerEvent(PointerEventPass.Initial) }
                } else {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
                if (event == null) {
                    // 贴近边缘且手指停住：自动滚动，并按当前模式处理滚到手指下的新格子
                    gridState.dispatchRawDelta(edgeDelta)
                    GalleryDragSelect.hitHandle(
                        visibleGridCells(gridState, itemsState.value),
                        prevX,
                        prevY,
                    )?.let { onSetSelection(it, paintSelected) }
                    continue
                }
                event.changes.forEach { it.consume() }
                if (event.changes.count { it.pressed } > 1) {
                    // 刷选过程中第二根手指才落下：结束本次刷选，并吞掉后续事件直到手指全部抬起，
                    // 避免误触点击或半截滚动；用户抬手后重新双指滑动即可正常滚动。
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.forEach { it.consume() }
                        if (e.changes.none { it.pressed }) break
                    }
                    break
                }
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val x = change.position.x
                val y = change.position.y
                if (!change.pressed) break
                GalleryDragSelect.handlesAlong(
                    visibleGridCells(gridState, itemsState.value),
                    prevX, prevY, x, y,
                    stepPx,
                ).forEach { onSetSelection(it, paintSelected) }
                prevX = x
                prevY = y
            }
            return@awaitEachGesture
        }

        // ===== 未进入选择模式：长按选中进入选择模式，按住继续滑动可加选 =====
        var lastX = down.position.x
        var lastY = down.position.y
        var aborted = false
        val completedBeforeTimeout = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var finished = false
            while (!finished) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    aborted = true
                    finished = true
                } else if (event.changes.count { it.pressed } > 1) {
                    // 双指操作（双指滚动）不触发长按选择
                    aborted = true
                    finished = true
                } else {
                    lastX = change.position.x
                    lastY = change.position.y
                    if (hypot(lastX - down.position.x, lastY - down.position.y) > slop) {
                        aborted = true
                        finished = true
                    }
                }
            }
            true
        }
        // withTimeoutOrNull 返回 null 且未 aborted → 长按成立
        if (aborted || completedBeforeTimeout == true) return@awaitEachGesture

        val anchor = GalleryDragSelect.hitHandle(
            cells = visibleGridCells(gridState, itemsState.value),
            x = lastX,
            y = lastY,
        ) ?: return@awaitEachGesture
        onLongPressFeedback()
        onSelect(anchor)

        var prevX = lastX
        var prevY = lastY
        while (true) {
            val edgeDelta = autoScrollDelta(prevY, size.height.toFloat(), edgePx, autoScrollPx)
            val event = if (edgeDelta != 0f) {
                withTimeoutOrNull(16L) { awaitPointerEvent(PointerEventPass.Initial) }
            } else {
                awaitPointerEvent(PointerEventPass.Initial)
            }
            if (event == null) {
                gridState.dispatchRawDelta(edgeDelta)
                GalleryDragSelect.hitHandle(
                    visibleGridCells(gridState, itemsState.value),
                    prevX,
                    prevY,
                )?.let(onSelect)
                continue
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            event.changes.forEach { it.consume() }
            val x = change.position.x
            val y = change.position.y
            if (!change.pressed) break
            GalleryDragSelect.handlesAlong(
                visibleGridCells(gridState, itemsState.value),
                prevX, prevY, x, y,
                stepPx,
            ).forEach(onSelect)
            prevX = x
            prevY = y
        }
    }
}

/** 滑动选择时贴近网格上下边缘的自动滚动速度（px/帧）；0 表示不滚动。 */
private fun autoScrollDelta(y: Float, viewportHeight: Float, edgePx: Float, maxStepPx: Float): Float {
    if (!y.isFinite() || viewportHeight <= 0f) return 0f
    return when {
        y < edgePx -> {
            val strength = ((edgePx - y) / edgePx).coerceIn(0.35f, 1f)
            -maxStepPx * strength
        }
        y > viewportHeight - edgePx -> {
            val strength = ((y - (viewportHeight - edgePx)) / edgePx).coerceIn(0.35f, 1f)
            maxStepPx * strength
        }
        else -> 0f
    }
}

/** 读取当前可见格子的屏幕矩形（相对网格视口）与句柄，供滑动多选命中。 */
private fun visibleGridCells(
    gridState: LazyGridState,
    items: List<GalleryViewModel.GalleryItem>,
): List<GalleryDragSelect.CellBounds> {
    val visible = gridState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return emptyList()
    val result = ArrayList<GalleryDragSelect.CellBounds>(visible.size)
    for (info in visible) {
        val handle = (info.key as? Int) ?: items.getOrNull(info.index)?.handle ?: continue
        result += GalleryDragSelect.CellBounds(
            handle = handle,
            left = info.offset.x.toFloat(),
            top = info.offset.y.toFloat(),
            right = (info.offset.x + info.size.width).toFloat(),
            bottom = (info.offset.y + info.size.height).toFloat(),
        )
    }
    return result
}

/** 网格单元：缩略图淡入 + 琥珀选中描边 + 勾选角标弹性放大。长按与滑动多选由网格级手势统一处理。 */
@Composable
private fun GalleryCell(
    item: GalleryViewModel.GalleryItem,
    thumb: Bitmap?,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val thumbAlpha by animateFloatAsState(
        targetValue = if (thumb != null) 1f else 0f,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.easeOut),
        label = "thumbAlpha",
    )
    val selectScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.6f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "selectScale",
    )
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Graphite.surface)
            .clickable(onClick = onClick),
    ) {
        if (thumb == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Image,
                    contentDescription = null,
                    tint = Graphite.muted.copy(alpha = 0.28f),
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = stringResource(R.string.gallery_thumb_desc, item.handle),
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = thumbAlpha },
                contentScale = ContentScale.Crop,
            )
        }
        // 格式角标（NEF/JPEG），左下角
        item.formatLabel?.let { label ->
            val isNef = label == "NEF"
            Text(
                text = label,
                color = if (isNef) Graphite.accent else Color.White,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Graphite.scrimStrong)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
        // 选中描边
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, Graphite.accent, shape),
            )
        }
        // 选择态（或选中）右上角勾选角标
        if (selectionMode || selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .graphicsLayer { scaleX = selectScale; scaleY = selectScale }
                    .clip(CircleShape)
                    .background(if (selected) Graphite.accent else Color.Transparent)
                    .border(1.5.dp, if (selected) Graphite.accent else Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = stringResource(R.string.gallery_selected),
                        tint = Graphite.accentInk,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/** 下载进度条：文件计数 + 百分比 + 取消按钮 + 当前文件字节进度平滑动画。 */
@Composable
private fun DownloadProgressBanner(
    progress: GalleryViewModel.DownloadProgress,
    cancelling: Boolean,
    onCancel: () -> Unit,
) {
    val fraction by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0f, 1f),
        animationSpec = tween(180),
        label = "downloadFraction",
    )
    val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Graphite.surface)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    R.string.gallery_download_progress,
                    progress.currentFileIndex.coerceAtMost(progress.totalFiles),
                    progress.totalFiles,
                ),
                color = Graphite.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "$percent%",
                color = Graphite.accentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Graphite.surfaceHigh)
                    .clickable(enabled = !cancelling, onClick = onCancel)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(
                        if (cancelling) R.string.gallery_cancelling else R.string.gallery_cancel_download,
                    ),
                    color = if (cancelling) Graphite.muted else Graphite.danger,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Graphite.surfaceHigh),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.001f))
                    .fillMaxHeight()
                    .background(Graphite.accent),
            )
        }
    }
}

/** 底部悬浮选择操作条。 */
@Composable
private fun SelectionBar(
    count: Int,
    downloading: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(50))
            .background(Graphite.surface)
            .border(1.dp, Graphite.lineStrong, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.gallery_selected_count, count),
            color = Graphite.textDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
        val downInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val downScale = rememberPressScale(downInteraction, 0.94f)
        val delInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val delScale = rememberPressScale(delInteraction, 0.94f)
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = downScale; scaleY = downScale }
                .clip(RoundedCornerShape(50))
                .background(Graphite.accent)
                .clickable(
                    interactionSource = downInteraction,
                    indication = null,
                    enabled = !downloading,
                    onClick = onDownload,
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (downloading) {
                CircularProgressIndicator(
                    color = Graphite.accentInk,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
            } else {
                Icon(Icons.Filled.Download, contentDescription = null, tint = Graphite.accentInk, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                stringResource(if (downloading) R.string.gallery_downloading else R.string.gallery_download, count),
                color = Graphite.accentInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(6.dp))
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = delScale; scaleY = delScale }
                .clip(RoundedCornerShape(50))
                .background(Graphite.surfaceHigh)
                .clickable(interactionSource = delInteraction, indication = null, onClick = onDelete)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = Graphite.danger, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.gallery_delete),
                color = Graphite.danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun FullImageOverlay(
    handle: Int,
    session: PtpIpSession?,
    thumbnail: Bitmap?,
    loadQuickPreview: suspend (Int) -> GalleryViewModel.PreviewResult?,
    loadSharpPreview: suspend (Int) -> GalleryViewModel.PreviewResult?,
    loadHiResPreview: suspend (Int) -> GalleryViewModel.PreviewResult?,
    loadPhotoExif: suspend (Int) -> PhotoExif?,
    onClose: () -> Unit,
) {
    var preview by remember(handle) { mutableStateOf<Bitmap?>(null) }
    var fullResLoaded by remember(handle) { mutableStateOf(false) }
    var hiResAttempted by remember(handle) { mutableStateOf(false) }
    var rotation by remember(handle) { mutableStateOf(0) }
    var showInfo by remember(handle) { mutableStateOf(false) }
    var loadFailed by remember(handle) { mutableStateOf(false) }
    var info by remember(handle) { mutableStateOf<PtpDataCodec.ObjectInfoData?>(null) }
    var infoLoading by remember(handle) { mutableStateOf(true) }
    var exif by remember(handle) { mutableStateOf<PhotoExif?>(null) }
    var exifLoading by remember(handle) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val zoomState = remember(handle) { ZoomableState() }
    var viewSize by remember(handle) { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(handle) {
        // 三级取图（解码在 IO 线程）：快速档先上屏——命中原图缓存即最终画质，
        // 否则 640px 过渡图；清晰档走 GetFhdPicture（最大 1920×1080 小数据量）；
        // 只有全分辨率缓存/放大后才取 NEF 内嵌预览。
        val quick = runCatching { loadQuickPreview(handle) }.getOrNull()
        quick?.bitmap?.let { preview = it }
        exif = richerExif(exif, quick?.exif)
        if (quick?.fullResolution == true) fullResLoaded = true
        var sharp: GalleryViewModel.PreviewResult? = null
        if (quick?.fromFullCache != true) {
            sharp = runCatching { loadSharpPreview(handle) }.getOrNull()
            exif = richerExif(exif, sharp?.exif)
            if (sharp?.fullResolution == true) {
                fullResLoaded = true
                sharp.bitmap?.let { preview = it }
            } else if (!fullResLoaded) {
                // 若放大触发的全分辨率档已先到达，不让 FHD 档把清晰度降回去
                sharp?.bitmap?.let { preview = it }
            }
        }
        if (quick == null && sharp == null) loadFailed = true
        // NEF / 相机预览 JPEG 通常不带完整 EXIF：从照片头部（NEF TIFF IFD）补读
        if ((exif?.fieldCount() ?: 0) < 7) {
            val headerExif = runCatching { loadPhotoExif(handle) }.getOrNull()
            exif = richerExif(exif, headerExif)
        }
        exifLoading = false
    }
    // 放大后按需补全分辨率内嵌预览（不会在打开大图时预先下载整张 RAW）
    LaunchedEffect(handle) {
        snapshotFlow { zoomState.scale >= 1.5f }
            .distinctUntilChanged()
            .collect { zoomed ->
                if (zoomed && !hiResAttempted && !fullResLoaded) {
                    hiResAttempted = true
                    val hi = runCatching { loadHiResPreview(handle) }.getOrNull()
                    hi?.bitmap?.let {
                        preview = it
                        fullResLoaded = true
                    }
                    exif = richerExif(exif, hi?.exif)
                }
            }
    }
    // 信息面板独立并行取，不等待原图下载，也不被原图阻塞
    LaunchedEffect(handle) {
        info = session?.let { runCatching { GalleryController(it).objectInfo(handle) }.getOrNull() }
        infoLoading = false
    }

    val content = preview ?: thumbnail
    LaunchedEffect(content, viewSize, rotation) {
        content?.let {
            // 90° 旋转经 graphicsLayer 完成（零拷贝），边界计算用交换后的宽高
            val (cw, ch) = if (rotation % 180 == 90) it.height to it.width else it.width to it.height
            zoomState.onSizeChanged(viewSize.width.toFloat(), viewSize.height.toFloat(), cw, ch)
        }
    }
    // 预览到达后交叉淡入
    val previewAlpha by animateFloatAsState(
        targetValue = if (preview != null) 1f else 0f,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.easeOut),
        label = "previewFade",
    )
    // 旋转平滑过渡
    val rotationValue by animateFloatAsState(
        targetValue = rotation.toFloat(),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "imageRotation",
    )
    val topBarAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(Motion.MEDIUM),
        label = "topBarAlpha",
    )

    Box(Modifier.fillMaxSize().background(Graphite.bg)) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .zoomable(zoomState, scope)
                .graphicsLayer {
                    scaleX = zoomState.scale
                    scaleY = zoomState.scale
                    translationX = zoomState.offsetX
                    translationY = zoomState.offsetY
                    rotationZ = rotationValue
                },
        ) {
            thumbnail?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = stringResource(R.string.gallery_preview_desc),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - previewAlpha },
                    contentScale = ContentScale.Fit,
                )
            }
            preview?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = stringResource(R.string.gallery_full_desc, handle),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = previewAlpha },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        if (content == null) {
            if (loadFailed) {
                Text(
                    stringResource(R.string.gallery_load_failed),
                    color = Graphite.textDim,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                CircularProgressIndicator(
                    color = Graphite.accentText,
                    strokeWidth = 2.dp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        } else if (preview == null && !loadFailed) {
            // 缩略图已在展示，仅底部小提示
            CircularProgressIndicator(
                color = Graphite.accentText,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
                    .size(22.dp)
                    .alpha(0.8f),
            )
        } else if (preview == null && loadFailed) {
            Text(
                stringResource(R.string.gallery_thumb_only),
                color = Graphite.textDim,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
                    .alpha(0.85f),
            )
        }
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .graphicsLayer { alpha = topBarAlpha },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OverlayIconButton(Icons.Filled.Info, stringResource(R.string.gallery_info_title)) {
                showInfo = true
            }
            OverlayIconButton(Icons.Filled.Refresh, stringResource(R.string.gallery_rotate)) {
                rotation = (rotation + 90) % 360
                zoomState.reset()
            }
            OverlayIconButton(Icons.Filled.Close, stringResource(R.string.gallery_close), onClick = onClose)
        }
        if (showInfo) {
            val loading = stringResource(R.string.gallery_info_loading)
            GraphiteAlert(
                title = stringResource(R.string.gallery_info_title),
                onDismiss = { showInfo = false },
                confirmText = stringResource(R.string.gallery_close),
                onConfirm = { },
                hasBody = true,
                dialogWidth = 318.dp,
            ) {
                val data = info
                val exifBusy = exifLoading
                InfoRow(
                    stringResource(R.string.info_filename),
                    when {
                        infoLoading -> loading
                        else -> data?.filename ?: "IMG_$handle"
                    },
                )
                InfoRow(stringResource(R.string.info_format), if (infoLoading) loading else formatName(data?.format))
                InfoRow(
                    stringResource(R.string.info_size),
                    when {
                        infoLoading -> loading
                        else -> data?.compressedSize?.let { String.format(Locale.US, "%.2f MB", it / 1048576.0) } ?: "—"
                    },
                )
                InfoRow(
                    stringResource(R.string.info_resolution),
                    when {
                        data != null && data.imageWidth > 0 && data.imageHeight > 0 ->
                            "${data.imageWidth} × ${data.imageHeight}"
                        content != null -> "${content.width} × ${content.height}"
                        infoLoading -> loading
                        else -> "—"
                    },
                )
                InfoRow(stringResource(R.string.info_iso), if (exifBusy) loading else exif?.iso ?: "—")
                InfoRow(
                    stringResource(R.string.info_shutter),
                    if (exifBusy) loading else exif?.exposure?.let { formatExifShutter(it) } ?: "—",
                )
                InfoRow(
                    stringResource(R.string.info_aperture),
                    if (exifBusy) loading else exif?.fNumber?.let { raw ->
                        rationalValue(raw)?.let { "f/${formatTrimmed(it)}" } ?: "—"
                    } ?: "—",
                )
                InfoRow(
                    stringResource(R.string.info_focal),
                    if (exifBusy) loading else exif?.focal?.let { raw ->
                        rationalValue(raw)?.let { "${formatTrimmed(it)}mm" } ?: "—"
                    } ?: "—",
                )
                InfoRow(
                    stringResource(R.string.info_lens),
                    if (exifBusy) loading else exif?.lens?.takeIf { it.isNotBlank() } ?: "—",
                )
                InfoRow(
                    stringResource(R.string.info_camera),
                    if (exifBusy) loading else exif?.model?.takeIf { it.isNotBlank() } ?: exif?.make ?: "—",
                )
                InfoRow(
                    stringResource(R.string.info_date),
                    when {
                        exifBusy || (infoLoading && exif?.dateTime == null) -> loading
                        else -> {
                            val raw = exif?.dateTime ?: data?.captureDate
                            raw?.let { value ->
                                // 2026:12:26 16:03:50 -> 2026-12-26 16:03:50
                                value.replaceFirst(Regex("^(\\d{4}):(\\d{2}):(\\d{2})"), "$1-$2-$3")
                            } ?: "—"
                        }
                    },
                )
            }
        }
    }
}

/** 两份 EXIF 取字段更完整的一份，避免预览图空 EXIF 覆盖头部解析结果。 */
private fun richerExif(current: PhotoExif?, candidate: PhotoExif?): PhotoExif? {
    if (candidate == null) return current
    if (current == null) return candidate
    return if (candidate.fieldCount() > current.fieldCount()) candidate else current
}

/** 大图查看器右上角圆形半透明按钮。 */
@Composable
private fun OverlayIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    GraphiteIconButton(
        icon = icon,
        contentDescription = label,
        onClick = onClick,
        background = Graphite.glass,
        tint = Graphite.text,
        size = 36,
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            color = Graphite.muted,
            fontSize = 12.5.sp,
            modifier = Modifier.width(86.dp),
        )
        Text(
            value,
            color = Graphite.text,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatName(format: Int?): String = when (format) {
    0x3000, 0x3800 -> "NEF"
    0x3801 -> "JPEG"
    else -> format?.let { "0x%04X".format(it) } ?: "—"
}

/** 快门 EXIF 文本（"1/250" 或 "0.005"）统一显示成相机风格："1/200s" / "0.5s" / "2s"。 */
private fun formatExifShutter(raw: String): String {
    val seconds = rationalValue(raw)
    if (seconds != null) {
        if (seconds > 0.0 && seconds < 1.0) return "1/${Math.round(1.0 / seconds)}s"
        if (seconds > 0.0) return "${formatTrimmed(seconds)}s"
    }
    return if (raw.endsWith("s")) raw else "${raw}s"
}

/** 保留最多 1 位小数并去掉多余的 .0（5.6 -> "5.6"，4.0 -> "4"）。 */
private fun formatTrimmed(v: Double): String {
    val rounded = Math.round(v * 10) / 10.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else "%.1f".format(rounded)
}

private fun rationalValue(value: String?): Double? {
    val v = value ?: return null
    val parts = v.split("/")
    return if (parts.size == 2) {
        val n = parts[0].toDoubleOrNull() ?: return null
        val d = parts[1].toDoubleOrNull() ?: return null
        if (d == 0.0) null else n / d
    } else {
        v.toDoubleOrNull()
    }
}
