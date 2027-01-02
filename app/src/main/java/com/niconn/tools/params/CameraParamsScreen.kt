package com.niconn.tools.params

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.niconn.app.AppLanguage
import com.niconn.app.BreathingDot
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphiteSwitch
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun CameraParamsScreen(
    viewModel: CameraParamsViewModel,
    onBack: () -> Unit,
    cameraModel: String? = null,
) {
    val state by viewModel.state.collectAsState()
    val english = AppLanguage.isEnglish.collectAsState().value
    val context = LocalContext.current

    var sheetKey by remember { mutableStateOf<ParamKey?>(null) }
    var shownKey by remember { mutableStateOf<ParamKey?>(null) }
    var sheetNonce by remember { mutableIntStateOf(0) }
    var pcSheetOpen by remember { mutableStateOf(false) }
    val pcLock = PictureControlRules.lockReason(state)

    LaunchedEffect(pcLock, state.connected) {
        if (pcLock != null) pcSheetOpen = false
    }

    BackHandler {
        when {
            pcSheetOpen -> pcSheetOpen = false
            sheetKey != null -> sheetKey = null
            else -> onBack()
        }
    }

    LaunchedEffect(state.error) {
        val message = state.error
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            // ===== 顶栏 =====
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 16.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GraphiteIconButton(
                    icon = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.params_back),
                    onClick = onBack,
                    background = Graphite.surface,
                    tint = Graphite.text,
                    size = 36,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.params_breadcrumb),
                        color = Graphite.accentText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.params_title),
                        color = Graphite.text,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ===== 当前模式卡 =====
            CurrentModeCard(
                state = state,
                modifier = Modifier.padding(horizontal = 18.dp),
            )

            Spacer(Modifier.height(18.dp))

            // ===== 参数分组 =====
            ParamGroup.entries.forEachIndexed { index, group ->
                if (index > 0) Spacer(Modifier.height(14.dp))
                ParamGroupSection(
                    group = group,
                    state = state,
                    english = english,
                    onOpen = { key ->
                        pcSheetOpen = false
                        shownKey = key
                        sheetNonce += 1
                        sheetKey = key
                    },
                )
                // 优化校准组：位于「色彩与测光」之后、「对焦」之前。
                if (group == ParamGroup.COLOR) {
                    Spacer(Modifier.height(14.dp))
                    PictureControlSection(
                        state = state,
                        english = english,
                        onOpen = {
                            sheetKey = null
                            pcSheetOpen = true
                            viewModel.refreshPictureControlCatalog()
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ===== 拍摄选项 =====
            ShootingOptionsSection(
                state = state,
                english = english,
                onElectronicShutterChange = viewModel::setElectronicShutter,
            )

            Spacer(Modifier.height(16.dp))

            // ===== 脚注 =====
            Footnote(connected = state.connected)
        }

        // ===== 遮罩 =====
        val scrimInteraction = remember { MutableInteractionSource() }
        AnimatedVisibility(
            visible = sheetKey != null,
            enter = fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)),
            exit = fadeOut(tween(Motion.FAST, easing = Motion.easeIn)),
            modifier = Modifier
                .matchParentSize()
                .zIndex(2f),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                    ) { sheetKey = null },
            )
        }

        // ===== 底部选择面板 =====
        AnimatedVisibility(
            visible = sheetKey != null,
            enter = slideInVertically(
                animationSpec = tween(Motion.MEDIUM + 20, easing = Motion.easeOut),
                initialOffsetY = { it },
            ) + fadeIn(tween(Motion.FAST)),
            exit = slideOutVertically(
                animationSpec = tween(200, easing = Motion.easeIn),
                targetOffsetY = { it },
            ) + fadeOut(tween(Motion.FAST)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(3f),
        ) {
            val activeKey = shownKey
            if (activeKey != null) {
                key(activeKey, sheetNonce) {
                    PickerSheet(
                        paramKey = activeKey,
                        state = state,
                        english = english,
                        onDismiss = { sheetKey = null },
                        onSelect = { raw -> viewModel.setValue(activeKey, raw) },
                    )
                }
            }
        }

        // ===== 优化校准遮罩 =====
        val pcVisible = pcSheetOpen && pcLock == null
        val pcScrimInteraction = remember { MutableInteractionSource() }
        AnimatedVisibility(
            visible = pcVisible,
            enter = fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)),
            exit = fadeOut(tween(Motion.FAST, easing = Motion.easeIn)),
            modifier = Modifier
                .matchParentSize()
                .zIndex(6f),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(
                        interactionSource = pcScrimInteraction,
                        indication = null,
                    ) { pcSheetOpen = false },
            )
        }

        // ===== 优化校准底部面板 =====
        AnimatedVisibility(
            visible = pcVisible,
            enter = slideInVertically(
                animationSpec = tween(Motion.MEDIUM + 20, easing = Motion.easeOut),
                initialOffsetY = { it },
            ) + fadeIn(tween(Motion.FAST)),
            exit = slideOutVertically(
                animationSpec = tween(200, easing = Motion.easeIn),
                targetOffsetY = { it },
            ) + fadeOut(tween(Motion.FAST)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .zIndex(7f),
        ) {
            PictureControlSheet(
                state = state,
                english = english,
                cameraModel = cameraModel,
                onDismiss = { pcSheetOpen = false },
                onSelectStyle = viewModel::selectPictureControl,
                onUpdateField = viewModel::updatePictureControlField,
                onReset = viewModel::resetPictureControl,
                onQueryCatalog = viewModel::refreshPictureControlCatalog,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun CurrentModeCard(
    state: ParamsUiState,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val glyph = state.modeCode ?: "--"
    val glyphSize = if (glyph.length <= 1) 28.sp else 13.sp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Graphite.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = glyph,
                    color = Graphite.accentInk,
                    fontSize = glyphSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.params_mode_eyebrow),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = paramsModeTitle(state),
                    color = Graphite.text,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = paramsModeDesc(state),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            SyncCapsule(state = state)
        }
    }
}

@Composable
private fun SyncCapsule(state: ParamsUiState) {
    val shape = RoundedCornerShape(13.dp)
    val rowModifier = Modifier
        .clip(shape)
        .background(Graphite.surfaceHigh)
        .border(1.dp, Graphite.line, shape)
        .padding(horizontal = 9.dp, vertical = 6.dp)
    if (state.connected) {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.loaded) {
                BreathingDot(Graphite.ok, 6.dp)
            } else {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Graphite.muted),
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.params_sync_auto),
                color = Graphite.text,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    } else {
        Box(modifier = rowModifier) {
            Text(
                text = stringResource(R.string.params_sync_disconnected),
                color = Graphite.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ParamGroupSection(
    group: ParamGroup,
    state: ParamsUiState,
    english: Boolean,
    onOpen: (ParamKey) -> Unit,
) {
    val keys = remember(group) { ParamsRules.groupKeys(group) }
    val lockedCount = keys.count { ParamsRules.lockReason(state, it) != null }
    val unlocked = keys.size - lockedCount
    val countText = if (lockedCount == 0) {
        stringResource(R.string.params_group_count_all, unlocked)
    } else {
        stringResource(R.string.params_group_count_mixed, unlocked, lockedCount)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(groupTitleRes(group)),
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = countText,
                color = Graphite.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        keys.chunked(2).forEachIndexed { rowIndex, rowKeys ->
            if (rowIndex > 0) Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                rowKeys.forEach { key ->
                    ParamTile(
                        key = key,
                        state = state,
                        english = english,
                        onOpen = { onOpen(key) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowKeys.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ParamTile(
    key: ParamKey,
    state: ParamsUiState,
    english: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = state.items[key]
    val rawValue = item?.rawValue
    val lock = if (!state.connected) ParamLock.CAMERA_READ_ONLY else ParamsRules.lockReason(state, key)
    // busy 只影响相机写入，不应阻止打开选择面板；否则一次卡住的写入会让全部 tile 无法点击。
    val canOpen = state.connected && rawValue != null && lock == null
    val lockedVisual = lock != null || (state.connected && rawValue == null)
    val valueText = ParamsFormat.valueLabel(key, rawValue, state, english)
    val valueSize = when {
        valueText.length >= 9 -> 17.sp
        valueText.length >= 7 -> 19.sp
        else -> 22.sp
    }
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)

    Box(
        modifier = modifier
            .height(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (lockedVisual) Graphite.track else Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = canOpen,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(paramLabelRes(key)),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (lockedVisual) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = Graphite.muted,
                        modifier = Modifier.size(12.dp),
                    )
                } else {
                    Box(
                        Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(Graphite.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.accent),
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = valueText,
                color = if (lockedVisual) Graphite.muted else Graphite.text,
                fontSize = valueSize,
                lineHeight = when {
                    valueSize == 17.sp -> 21.sp
                    valueSize == 19.sp -> 23.sp
                    else -> 26.sp
                },
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (lockedVisual) {
                    lockHint(lock = lock, state = state)
                } else {
                    stringResource(R.string.params_tap_to_adjust)
                },
                color = Graphite.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun lockHint(lock: ParamLock?, state: ParamsUiState): String {
    if (!state.connected) return stringResource(R.string.params_lock_disconnected)
    return when (lock) {
        ParamLock.CAMERA_READ_ONLY -> stringResource(R.string.params_lock_camera_read_only)
        ParamLock.MODE_AUTO_MATCH -> stringResource(
            R.string.params_lock_mode_auto_match,
            state.effectiveMode?.code ?: "--",
        )
        ParamLock.MODE_LOCKED -> if (state.effectiveMode == ShootMode.SCENE) {
            stringResource(R.string.params_lock_mode_locked_scene)
        } else {
            stringResource(R.string.params_lock_mode_locked_auto)
        }
        ParamLock.BULB_LOCK -> stringResource(R.string.params_lock_bulb)
        ParamLock.MF_FIXED_SINGLE -> stringResource(R.string.params_lock_mf_single)
        ParamLock.ISO_AUTO_OFF -> stringResource(R.string.params_lock_iso_auto_off)
        ParamLock.HDR_OFF -> stringResource(R.string.params_lock_hdr_off)
        ParamLock.SILENT_MODE_ON -> stringResource(R.string.params_lock_silent_mode_on)
        ParamLock.HLG_TONE -> stringResource(R.string.params_lock_hlg_tone)
        ParamLock.RAW_FORMAT -> stringResource(R.string.params_lock_raw_format)
        ParamLock.HDR_ON -> stringResource(R.string.params_lock_hdr_on)
        ParamLock.MF_LOCKED -> stringResource(R.string.params_lock_mf_locked)
        null -> stringResource(R.string.params_lock_unavailable)
    }
}

@Composable
private fun PictureControlSection(
    state: ParamsUiState,
    english: Boolean,
    onOpen: () -> Unit,
) {
    val pc = state.pictureControl
    val lock = PictureControlRules.lockReason(state)
    val ready = pc.loaded && pc.data != null && pc.item != null
    val name = if (ready) {
        pc.item?.let { PictureControlFormat.itemName(it, english, pc.names[it]) }
    } else {
        null
    }
    val trailing = when {
        lock != null -> pcLockReason(lock)
        name != null -> name
        pc.querying -> stringResource(R.string.params_pc_querying)
        else -> stringResource(R.string.params_pc_loading)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.params_pc_group_title),
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = trailing,
                color = Graphite.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        PictureControlTile(
            state = state,
            english = english,
            lock = lock,
            onOpen = onOpen,
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun PictureControlTile(
    state: ParamsUiState,
    english: Boolean,
    lock: PictureControlLock?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pc = state.pictureControl
    val ready = pc.loaded && pc.data != null && pc.item != null
    val locked = lock != null
    val loading = !locked && !ready
    val canOpen = !locked && ready
    val name = if (ready) {
        pc.item?.let { PictureControlFormat.itemName(it, english, pc.names[it]) } ?: "--"
    } else {
        "--"
    }
    val valueSize = when {
        name.length >= 9 -> 17.sp
        name.length >= 7 -> 19.sp
        else -> 22.sp
    }
    val helper = when {
        locked -> pcLockReason(lock)
        loading -> if (pc.querying) {
            stringResource(R.string.params_pc_querying)
        } else {
            stringResource(R.string.params_pc_loading)
        }
        else -> {
            val specs = PictureControlRules.fieldSpecs(state)
            val hasApplyLevel = specs.any { it.field == PictureControlField.APPLY_LEVEL }
            val applyLevel = pc.data?.applyLevel
            when {
                hasApplyLevel && applyLevel != null -> stringResource(
                    R.string.params_pc_apply_level_summary,
                    PictureControlFormat.valueLabel(
                        PictureControlField.APPLY_LEVEL,
                        applyLevel,
                        english,
                    ),
                )
                specs.isEmpty() -> stringResource(R.string.params_pc_tap_to_switch_style)
                else -> stringResource(R.string.params_pc_tap_to_adjust)
            }
        }
    }
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)

    Box(
        modifier = modifier
            .height(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (locked) Graphite.track else Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = canOpen,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.params_pc_tile_label),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (locked) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = Graphite.muted,
                        modifier = Modifier.size(12.dp),
                    )
                } else {
                    Box(
                        Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(Graphite.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.accent),
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = name,
                color = if (locked || loading) Graphite.muted else Graphite.text,
                fontSize = valueSize,
                lineHeight = when {
                    valueSize == 17.sp -> 21.sp
                    valueSize == 19.sp -> 23.sp
                    else -> 26.sp
                },
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = helper,
                color = Graphite.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun pcLockReason(lock: PictureControlLock?): String = when (lock) {
    PictureControlLock.DISCONNECTED -> stringResource(R.string.params_pc_lock_disconnected)
    PictureControlLock.SCENE_MODE -> stringResource(R.string.params_pc_lock_scene_mode)
    PictureControlLock.HLG_TONE -> stringResource(R.string.params_pc_lock_hlg_tone)
    PictureControlLock.CAMERA_READ_ONLY -> stringResource(R.string.params_pc_lock_camera_read_only)
    PictureControlLock.UNSUPPORTED -> stringResource(R.string.params_pc_lock_unsupported)
    null -> stringResource(R.string.params_pc_tap_to_adjust)
}

@Composable
private fun ShootingOptionsSection(
    state: ParamsUiState,
    english: Boolean,
    onElectronicShutterChange: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.params_options_title),
            color = Graphite.text,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.params_options_eshutter),
                        color = Graphite.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = ParamsFormat.shutterStateLabel(state.electronicShutter, english),
                        color = Graphite.muted,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                GraphiteSwitch(
                    checked = state.electronicShutter == true,
                    onCheckedChange = onElectronicShutterChange,
                    enabled = state.connected && state.electronicShutter != null,
                )
            }
        }
    }
}

@Composable
private fun Footnote(connected: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (connected) {
            BreathingDot(Graphite.ok, 5.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.params_foot_live),
                color = Graphite.muted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = stringResource(R.string.params_foot_disconnected),
                color = Graphite.muted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 底部滚轮选择面板：LazyRow + 居中吸附，拖动实时预览，停稳或点选后写入。 */
@Composable
private fun PickerSheet(
    paramKey: ParamKey,
    state: ParamsUiState,
    english: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
) {
    val options = ParamsRules.options(state, paramKey)
    val currentRaw = state.items[paramKey]?.rawValue
    val initialIndex = options.indexOf(currentRaw).takeIf { it >= 0 } ?: 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val scope = rememberCoroutineScope()

    val latestCurrentRaw by rememberUpdatedState(currentRaw)
    val latestOnSelect by rememberUpdatedState(onSelect)
    var previewRaw by remember { mutableStateOf(currentRaw) }
    var skipSettleFor by remember { mutableStateOf<Long?>(null) }

    val centeredIndex by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                info.visibleItemsInfo.minByOrNull { item ->
                    abs((item.offset + item.size / 2f) - center)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    // 拖动过程中实时更新顶部大字预览（不写 VM）
    LaunchedEffect(listState, options) {
        snapshotFlow { centeredIndex }.collect { idx ->
            val raw = options.getOrNull(idx)
            if (raw != null) previewRaw = raw
        }
    }

    // 滚动停稳后提交居中项；首次打开不会误触发
    LaunchedEffect(listState, options) {
        var userScrolled = false
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    userScrolled = true
                } else if (userScrolled) {
                    userScrolled = false
                    val raw = options.getOrNull(centeredIndex) ?: return@collect
                    if (raw == skipSettleFor) {
                        skipSettleFor = null
                    } else if (raw != latestCurrentRaw) {
                        latestOnSelect(raw)
                    }
                }
            }
    }

    val previewLabel = ParamsFormat.valueLabel(paramKey, previewRaw, state, english)
    val paramLabel = stringResource(paramLabelRes(paramKey))
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val sheetInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, sheetShape)
            .clickable(
                interactionSource = sheetInteraction,
                indication = null,
            ) { /* 消费点击，避免穿透到遮罩 */ }
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
    ) {
        // grab handle
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Graphite.surfaceHigher),
        )

        // 标题行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.params_sheet_title, paramLabel),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = previewLabel,
                        color = Graphite.text,
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.params_sheet_current),
                        color = Graphite.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            val closeInteraction = remember { MutableInteractionSource() }
            val closeScale = rememberPressScale(closeInteraction, 0.9f)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        scaleX = closeScale
                        scaleY = closeScale
                    }
                    .clip(CircleShape)
                    .background(Graphite.surfaceHigh)
                    .border(1.dp, Graphite.line, CircleShape)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.params_sheet_close),
                    tint = Graphite.muted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        // 横向滚轮
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            val itemWidth = minOf(146.dp, maxWidth * 0.38f)
            val edgePad = if (maxWidth > itemWidth) (maxWidth - itemWidth) / 2 else 0.dp

            // 居中槽（在 LazyRow 下层）
            Box(
                Modifier
                    .align(Alignment.Center)
                    .width(itemWidth)
                    .height(64.dp)
                    .zIndex(0f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Graphite.track)
                    .border(1.dp, Graphite.accentLine, RoundedCornerShape(14.dp)),
            )

            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(listState),
                contentPadding = PaddingValues(horizontal = edgePad),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .zIndex(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(
                    items = options,
                    key = { _, raw -> raw },
                ) { index, raw ->
                    val isCentered = centeredIndex == index
                    val label = ParamsFormat.valueLabel(paramKey, raw, state, english)
                    val textColor by animateColorAsState(
                        targetValue = if (isCentered) Graphite.accentText else Graphite.muted,
                        animationSpec = tween(Motion.FAST, easing = Motion.easeOut),
                        label = "paramsWheelColor",
                    )
                    val itemInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = itemInteraction,
                                indication = null,
                                role = Role.Button,
                            ) {
                                if (raw != latestCurrentRaw) {
                                    latestOnSelect(raw)
                                    if (index != centeredIndex) {
                                        skipSettleFor = raw
                                    }
                                }
                                if (index != centeredIndex) {
                                    scope.launch { listState.animateScrollToItem(index) }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            fontSize = wheelFontSize(label),
                            fontWeight = if (isCentered) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.params_sheet_hint),
            color = Graphite.muted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        )

        Spacer(Modifier.height(14.dp))

        // 完成按钮
        val doneInteraction = remember { MutableInteractionSource() }
        val doneScale = rememberPressScale(doneInteraction, 0.97f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .graphicsLayer {
                    scaleX = doneScale
                    scaleY = doneScale
                }
                .clip(RoundedCornerShape(16.dp))
                .background(Graphite.accent)
                .clickable(
                    interactionSource = doneInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onDismiss,
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Graphite.accentInk,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.params_sheet_done),
                color = Graphite.accentInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun wheelFontSize(text: String) = when {
    text.length >= 16 -> 13.5.sp
    text.length >= 12 -> 14.sp
    text.length >= 9 -> 14.5.sp
    else -> 16.sp
}

@Composable
internal fun paramsModeTitle(state: ParamsUiState): String {
    val code = state.modeCode
    return when {
        code == "U1" -> stringResource(R.string.params_mode_title_u1)
        code == "U2" -> stringResource(R.string.params_mode_title_u2)
        code == "U3" -> stringResource(R.string.params_mode_title_u3)
        else -> when (state.effectiveMode ?: ShootMode.entries.firstOrNull { it.code == code }) {
            ShootMode.P -> stringResource(R.string.params_mode_title_p)
            ShootMode.A -> stringResource(R.string.params_mode_title_a)
            ShootMode.S -> stringResource(R.string.params_mode_title_s)
            ShootMode.M -> stringResource(R.string.params_mode_title_m)
            ShootMode.AUTO -> stringResource(R.string.params_mode_title_auto)
            ShootMode.SCENE -> stringResource(R.string.params_mode_title_scene)
            null -> stringResource(R.string.params_mode_unknown)
        }
    }
}

@Composable
internal fun paramsModeDesc(state: ParamsUiState): String {
    if (!state.connected) return stringResource(R.string.params_mode_desc_disconnected)
    val code = state.modeCode
    return when {
        code == "U1" || code == "U2" || code == "U3" -> stringResource(R.string.params_mode_desc_user)
        else -> when (state.effectiveMode ?: ShootMode.entries.firstOrNull { it.code == code }) {
            ShootMode.P -> stringResource(R.string.params_mode_desc_p)
            ShootMode.A -> stringResource(R.string.params_mode_desc_a)
            ShootMode.S -> stringResource(R.string.params_mode_desc_s)
            ShootMode.M -> stringResource(R.string.params_mode_desc_m)
            ShootMode.AUTO -> stringResource(R.string.params_mode_desc_auto)
            ShootMode.SCENE -> stringResource(R.string.params_mode_desc_scene)
            null -> stringResource(R.string.params_mode_desc_unknown)
        }
    }
}

private fun groupTitleRes(group: ParamGroup): Int = when (group) {
    ParamGroup.EXPOSURE -> R.string.params_group_exposure
    ParamGroup.EXPOSURE_AID -> R.string.params_group_exposure_aid
    ParamGroup.COLOR -> R.string.params_group_color
    ParamGroup.QUALITY -> R.string.params_group_quality
    ParamGroup.LENS -> R.string.params_group_lens
    ParamGroup.HDR -> R.string.params_group_hdr
    ParamGroup.FOCUS -> R.string.params_group_focus
    ParamGroup.FLASH -> R.string.params_group_flash
}

private fun paramLabelRes(key: ParamKey): Int = when (key) {
    ParamKey.APERTURE -> R.string.params_param_aperture
    ParamKey.SHUTTER -> R.string.params_param_shutter
    ParamKey.ISO -> R.string.params_param_iso
    ParamKey.EV -> R.string.params_param_ev
    ParamKey.WB -> R.string.params_param_wb
    ParamKey.METERING -> R.string.params_param_metering
    ParamKey.FOCUS_MODE -> R.string.params_param_focus_mode
    ParamKey.FOCUS_AREA -> R.string.params_param_focus_area
    ParamKey.ISO_AUTO -> R.string.params_param_iso_auto
    ParamKey.ISO_AUTO_HIGH_LIMIT -> R.string.params_param_iso_auto_limit
    ParamKey.ISO_AUTO_MIN_SHUTTER -> R.string.params_param_iso_auto_min_shutter
    ParamKey.SHUTTER_TYPE -> R.string.params_param_shutter_type
    ParamKey.ACTIVE_D_LIGHTING -> R.string.params_param_active_d_lighting
    ParamKey.COLOR_SPACE -> R.string.params_param_color_space
    ParamKey.TONE_MODE -> R.string.params_param_tone_mode
    ParamKey.HDR_MODE -> R.string.params_param_hdr_mode
    ParamKey.HDR_STRENGTH -> R.string.params_param_hdr_strength
    ParamKey.EXPOSURE_EV_STEP -> R.string.params_param_exposure_ev_step
    ParamKey.ISO_STEP -> R.string.params_param_iso_step
    ParamKey.EXPOSURE_DELAY -> R.string.params_param_exposure_delay
    ParamKey.FLICKER_REDUCTION -> R.string.params_param_flicker_reduction
    ParamKey.FLICKER_FREQUENCY -> R.string.params_param_flicker_frequency
    ParamKey.IMAGE_SIZE -> R.string.params_param_image_size
    ParamKey.COMPRESSION -> R.string.params_param_compression
    ParamKey.RAW_COMPRESSION -> R.string.params_param_raw_compression
    ParamKey.NOISE_REDUCTION -> R.string.params_param_noise_reduction
    ParamKey.NOISE_REDUCTION_HI_ISO -> R.string.params_param_noise_reduction_hi_iso
    ParamKey.VIGNETTE_CONTROL -> R.string.params_param_vignette_control
    ParamKey.AUTO_DISTORTION -> R.string.params_param_auto_distortion
    ParamKey.DIFFRACTION_COMPENSATION -> R.string.params_param_diffraction_compensation
    ParamKey.VIBRATION_REDUCTION -> R.string.params_param_vibration_reduction
    ParamKey.AF_SUBJECT_DETECTION -> R.string.params_param_af_subject_detection
    ParamKey.AF_C_PRIORITY -> R.string.params_param_af_c_priority
    ParamKey.AF_S_PRIORITY -> R.string.params_param_af_s_priority
    ParamKey.AF_LOCK_ON -> R.string.params_param_af_lock_on
    ParamKey.WIDE_AREA_AF_C1 -> R.string.params_param_wide_area_af_c1
    ParamKey.WIDE_AREA_AF_C2 -> R.string.params_param_wide_area_af_c2
    ParamKey.INTERNAL_FLASH_MODE -> R.string.params_param_internal_flash_mode
    ParamKey.FLASH_COMPENSATION -> R.string.params_param_flash_compensation
    ParamKey.FLASH_SYNC_SPEED -> R.string.params_param_flash_sync_speed
    ParamKey.FLASH_SLOW_SPEED_LIMIT -> R.string.params_param_flash_slow_speed_limit
}
