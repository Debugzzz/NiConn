package com.niconn.interval

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.niconn.app.AppLanguage
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphitePrimaryButton
import com.niconn.app.GraphiteSegmented
import com.niconn.app.GraphiteSwitch
import com.niconn.app.R
import com.niconn.service.AppIntervalConfig
import com.niconn.service.AppIntervalPlan
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class LinkedPicker {
    NONE,
    SHOTS,
    DURATION,
}

/**
 * App 控制模式设置内容：主视觉 + 拍摄计划（间隔 + 张数/时长联动）+ 成片时长/fps + 选项与开始按钮。
 * 作为设置页外层滚动 Column 的子内容使用，自身不创建纵向滚动。
 */
@Composable
fun AppIntervalSetupContent(
    viewModel: IntervalShootingViewModel,
    connected: Boolean,
    onGoConnect: () -> Unit,
    onStarted: () -> Unit,
) {
    val config by viewModel.config.collectAsState()
    val startError by viewModel.startError.collectAsState()
    val english by AppLanguage.isEnglish.collectAsState()
    val context = LocalContext.current
    var picker by remember { mutableStateOf(LinkedPicker.NONE) }
    var lastPicker by remember { mutableStateOf(LinkedPicker.SHOTS) }

    val startNow: () -> Unit = {
        viewModel.clearStartError()
        if (viewModel.startAppInterval()) onStarted()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // 无论通知权限是否授予都继续开始；未授权时仅没有常驻通知。
        startNow()
    }

    val onStartClick: () -> Unit = {
        if (connected) {
            val needsNotificationPermission = config.guardEnabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            if (needsNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startNow()
            }
        }
    }

    val durationSec = config.shootingDurationSec
    val endClock = AppIntervalPlan.formatEndClock(
        System.currentTimeMillis(),
        durationSec * 1000L,
    )
    val estimatedSize = AppIntervalPlan.formatBytes(
        AppIntervalPlan.estimateBytes(config.totalShots),
    )
    val clipDurationText = AppIntervalPlan.formatClipDuration(config.clipDurationSec, english)

    Column(Modifier.fillMaxWidth()) {
        // ===== 主视觉 + 统计卡 =====
        AppSetupHeroCard(
            totalShots = config.totalShots,
            durationSec = durationSec,
            endClock = endClock,
            fps = config.fps,
            clipDuration = clipDurationText,
        )

        Spacer(Modifier.height(4.dp))

        // ===== 拍摄计划标题 =====
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.appint_plan_title),
                color = Graphite.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.appint_plan_auto),
                color = Graphite.accentText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // ===== 拍摄间隔标题 =====
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.appint_plan_interval_label),
                color = Graphite.muted,
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.appint_plan_every,
                    AppIntervalPlan.intervalShort(config.intervalSec, english),
                ),
                color = Graphite.accentText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(8.dp))

        IntervalChips(
            selectedSec = config.intervalSec,
            onSelect = { viewModel.setIntervalSec(it) },
        )

        Spacer(Modifier.height(12.dp))

        LinkedPlanSection(
            config = config,
            picker = picker,
            displayPicker = if (picker != LinkedPicker.NONE) picker else lastPicker,
            english = english,
            onPickerChange = { next ->
                if (next != LinkedPicker.NONE) lastPicker = next
                picker = next
            },
            onSelectShots = { viewModel.setShots(it) },
            onSelectDuration = { viewModel.setDurationSeconds(it) },
        )

        Spacer(Modifier.height(10.dp))

        // ===== 成片时长 + fps =====
        ClipDurationRow(
            clipDuration = clipDurationText,
            fps = config.fps,
            onFpsSelect = { viewModel.setFps(it) },
        )

        Spacer(Modifier.height(14.dp))

        // ===== 拍摄选项 =====
        Text(
            text = stringResource(R.string.appint_options_title),
            color = Graphite.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OptionSwitchRow(
                    title = stringResource(R.string.appint_opt_prefocus_title),
                    subtitle = stringResource(R.string.appint_opt_prefocus_sub),
                    checked = config.preFocus,
                    onCheckedChange = { viewModel.setPreFocus(it) },
                )
                GraphiteDivider()
                OptionSwitchRow(
                    title = stringResource(R.string.appint_opt_guard_title),
                    subtitle = stringResource(R.string.appint_opt_guard_sub),
                    checked = config.guardEnabled,
                    onCheckedChange = { viewModel.setGuardEnabled(it) },
                )
                GraphiteDivider()
                OptionSwitchRow(
                    title = stringResource(R.string.appint_opt_beep_title),
                    subtitle = stringResource(R.string.appint_opt_beep_sub),
                    checked = config.beepEnabled,
                    onCheckedChange = { viewModel.setBeepEnabled(it) },
                )
                GraphiteDivider()
                OptionSwitchRow(
                    title = stringResource(R.string.appint_opt_eshutter_title),
                    subtitle = stringResource(R.string.appint_opt_eshutter_sub),
                    checked = config.electronicShutter,
                    onCheckedChange = { viewModel.setElectronicShutter(it) },
                )
            }
        }

        if (!connected) {
            AppConnectHint(onClick = onGoConnect)
        }

        AnimatedVisibility(visible = startError != null) {
            startError?.let { error ->
                Text(
                    text = error,
                    color = Graphite.danger,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        GraphitePrimaryButton(
            text = stringResource(R.string.appint_start),
            onClick = onStartClick,
            icon = Icons.Filled.PlayArrow,
            enabled = connected,
            modifier = Modifier.padding(horizontal = 18.dp),
        )

        Text(
            text = stringResource(R.string.appint_setup_footer, endClock, estimatedSize),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 10.dp),
        )
    }
}

@Composable
private fun AppSetupHeroCard(
    totalShots: Int,
    durationSec: Long,
    endClock: String,
    fps: Int,
    clipDuration: String,
) {
    val heroShape = RoundedCornerShape(26.dp)
    val statsShape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .height(232.dp),
    ) {
        // 深色主视觉卡片
        Box(
            Modifier
                .fillMaxWidth()
                .height(178.dp)
                .clip(heroShape)
                .background(Color(0xFF0A1529))
                .border(1.dp, Graphite.line, heroShape),
        ) {
            AppIntervalHeroArt(Modifier.matchParentSize())

            // 左上 GlassChip：预计成片
            GlassChip(
                text = stringResource(R.string.appint_hero_clip_chip),
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 12.dp),
            )

            // 右上 GlassChip：fps
            GlassChip(
                text = stringResource(R.string.appint_hero_fps_chip, fps),
                mono = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 14.dp, top = 12.dp),
            )

            // 左下：标题 + 副标题
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 27.dp),
            ) {
                Text(
                    text = stringResource(R.string.appint_hero_title),
                    color = Color.White,
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.appint_hero_sub),
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 右下：成片时长
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 25.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = stringResource(R.string.appint_hero_clip_label),
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 9.8.sp,
                    maxLines = 1,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = clipDuration,
                    color = Color(0xFFFFD58A),
                    fontSize = 23.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // 底部叠加统计卡：拍摄张数 / 拍摄时长 / 预计结束
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(72.dp)
                .shadow(6.dp, statsShape)
                .clip(statsShape)
                .background(Graphite.surface)
                .border(1.dp, Graphite.line, statsShape)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlanStat(
                label = stringResource(R.string.appint_stat_shots),
                value = totalShots.toString(),
                suffix = stringResource(R.string.appint_unit_shot),
                valueFontSize = 22.sp,
                modifier = Modifier.weight(1f),
            )
            PlanStatDivider()
            PlanStat(
                label = stringResource(R.string.appint_stat_duration),
                value = AppIntervalPlan.formatClockMs(durationSec * 1000L, alwaysHours = true),
                valueFontSize = 21.sp,
                modifier = Modifier.weight(1f),
            )
            PlanStatDivider()
            PlanStat(
                label = stringResource(R.string.appint_stat_end),
                value = endClock,
                valueFontSize = 22.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GlassChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    mono: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color(0x99080D15))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (mono) FontFamily.Monospace else null,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlanStat(
    label: String,
    value: String,
    valueFontSize: TextUnit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
) {
    Column(
        modifier = modifier.padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = Graphite.text,
                fontSize = valueFontSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (suffix != null) {
                Spacer(Modifier.width(3.dp))
                Text(
                    text = suffix,
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(bottom = 3.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlanStatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(40.dp)
            .background(Graphite.line),
    )
}

@Composable
private fun IntervalChips(
    selectedSec: Int,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(AppIntervalPlan.intervalOptionsSec) { _, sec ->
            val selected = sec == selectedSec
            val shape = RoundedCornerShape(13.dp)
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(shape)
                    .background(if (selected) Graphite.accent else Graphite.surface)
                    .border(
                        width = 1.dp,
                        color = if (selected) Graphite.accent else Graphite.line,
                        shape = shape,
                    )
                    .clickable { onSelect(sec) }
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = AppIntervalPlan.intervalCompact(sec),
                    color = if (selected) Graphite.accentInk else Graphite.textDim,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LinkedPlanSection(
    config: AppIntervalConfig,
    picker: LinkedPicker,
    displayPicker: LinkedPicker,
    english: Boolean,
    onPickerChange: (LinkedPicker) -> Unit,
    onSelectShots: (Int) -> Unit,
    onSelectDuration: (Long) -> Unit,
) {
    val durationSec = config.shootingDurationSec
    val nearestDuration = AppIntervalPlan.nearestDurationPresetSec(durationSec)
    val boxShape = RoundedCornerShape(22.dp)

    Column(Modifier.padding(horizontal = 18.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(boxShape)
                .background(Graphite.surface)
                .border(1.dp, Graphite.line, boxShape),
        ) {
            Row(Modifier.fillMaxSize()) {
                PlanFieldHalf(
                    label = stringResource(R.string.appint_linked_shots_label),
                    value = config.totalShots.toString(),
                    unit = stringResource(R.string.appint_unit_shot),
                    valueFontSize = 25.sp,
                    active = picker == LinkedPicker.SHOTS,
                    onClick = {
                        onPickerChange(
                            if (picker == LinkedPicker.SHOTS) LinkedPicker.NONE else LinkedPicker.SHOTS,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterVertically)
                        .width(1.dp)
                        .height(46.dp)
                        .background(Graphite.line),
                )
                PlanFieldHalf(
                    label = stringResource(R.string.appint_linked_duration_label),
                    value = AppIntervalPlan.formatClockMs(durationSec * 1000L, alwaysHours = true),
                    unit = null,
                    valueFontSize = 21.sp,
                    active = picker == LinkedPicker.DURATION,
                    onClick = {
                        onPickerChange(
                            if (picker == LinkedPicker.DURATION) LinkedPicker.NONE else LinkedPicker.DURATION,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Graphite.bg)
                    .border(1.dp, Graphite.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    tint = Graphite.accentText,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = picker != LinkedPicker.NONE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                val panelShape = RoundedCornerShape(18.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(panelShape)
                        .background(Graphite.surface)
                        .border(1.dp, Graphite.line, panelShape)
                        .padding(vertical = 10.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                if (displayPicker == LinkedPicker.SHOTS) {
                                    R.string.appint_picker_shots_title
                                } else {
                                    R.string.appint_picker_duration_title
                                },
                            ),
                            color = Graphite.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.appint_picker_hint),
                            color = Graphite.muted.copy(alpha = 0.72f),
                            fontSize = 9.5.sp,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    key(displayPicker) {
                        if (displayPicker == LinkedPicker.SHOTS) {
                            WheelPicker(
                                values = AppIntervalPlan.shotWheelValues(config.totalShots),
                                selected = config.totalShots,
                                label = { AppIntervalPlan.shotsLabel(it, english) },
                                onSelect = onSelectShots,
                            )
                        } else {
                            WheelPicker(
                                values = AppIntervalPlan.durationPresetsSec,
                                selected = nearestDuration,
                                label = { AppIntervalPlan.durationPresetLabel(it, english) },
                                onSelect = onSelectDuration,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanFieldHalf(
    label: String,
    value: String,
    unit: String?,
    valueFontSize: TextUnit,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .background(if (active) Graphite.surfaceHigh.copy(alpha = 0.45f) else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = Graphite.muted,
                modifier = Modifier
                    .size(14.dp)
                    .rotate(if (active) 180f else 0f),
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = Graphite.text,
                fontSize = valueFontSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (unit != null) {
                Spacer(Modifier.width(3.dp))
                Text(
                    text = unit,
                    color = Graphite.muted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(bottom = 3.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T : Any> WheelPicker(
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (values.isEmpty()) return
    val initialIndex = values.indexOf(selected).let { if (it >= 0) it else 0 }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
    ) {
        val itemWidth = 96.dp
        val edgePad = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
        val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
        val scope = rememberCoroutineScope()
        val latestValues by rememberUpdatedState(values)
        val latestSelected by rememberUpdatedState(selected)
        val latestOnSelect by rememberUpdatedState(onSelect)

        val centeredIndex by remember {
            derivedStateOf {
                val info = listState.layoutInfo
                if (info.visibleItemsInfo.isEmpty()) return@derivedStateOf listState.firstVisibleItemIndex
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - center)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }

        // 外部修改选中值（例如时长换算张数）时，把滚轮对齐到对应项
        LaunchedEffect(values, selected) {
            val index = values.indexOf(selected)
            if (index >= 0 && !listState.isScrollInProgress && centeredIndex != index) {
                listState.scrollToItem(index)
            }
        }

        // 滚动停止后提交居中项
        LaunchedEffect(listState, values) {
            snapshotFlow { listState.isScrollInProgress }
                .distinctUntilChanged()
                .drop(1)
                .collect { scrolling ->
                    if (!scrolling) {
                        val currentValues = latestValues
                        if (currentValues.isNotEmpty()) {
                            val index = centeredIndex.coerceIn(0, currentValues.lastIndex)
                            val value = currentValues[index]
                            if (value != latestSelected) latestOnSelect(value)
                        }
                    }
                }
        }

        // 居中选中指示条：92x40，圆角14，track 底 + accentLine 描边
        val indicatorShape = RoundedCornerShape(14.dp)
        Box(
            Modifier
                .align(Alignment.Center)
                .width(92.dp)
                .height(40.dp)
                .clip(indicatorShape)
                .background(Graphite.track)
                .border(1.dp, Graphite.accentLine, indicatorShape),
        )

        LazyRow(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(horizontal = edgePad),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(values, key = { _, value -> value }) { index, value ->
                val isCentered = centeredIndex == index
                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .fillParentMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (latestValues.getOrNull(index) != latestSelected) {
                                    latestOnSelect(value)
                                }
                                scope.launch {
                                    listState.animateScrollToItem(index)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(value),
                        color = if (isCentered) Graphite.accentText else Graphite.muted,
                        fontSize = 15.sp,
                        fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipDurationRow(
    clipDuration: String,
    fps: Int,
    onFpsSelect: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Graphite.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Graphite.accentText,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.appint_clip_row_label, fps),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = clipDuration,
                color = Graphite.text,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        GraphiteSegmented(
            options = AppIntervalPlan.fpsOptions,
            selected = fps,
            modifier = Modifier.width(122.dp),
            height = 32.dp,
            fontSize = 10,
            label = { it.toString() },
            onSelect = onFpsSelect,
        )
    }
}

@Composable
internal fun OptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.width(10.dp))
        GraphiteSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppConnectHint(onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.CameraAlt,
            contentDescription = null,
            tint = Graphite.muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.appint_connect_hint),
            color = Graphite.textDim,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.appint_go_connect),
            color = Graphite.accentText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
