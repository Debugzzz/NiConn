package com.niconn.interval

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.BreathingDot
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphitePrimaryButton
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import com.niconn.service.CameraDetails
import com.niconn.service.IntervalPlanInfo
import com.niconn.tools.CameraStatusPill

/**
 * 间隔拍摄设置页（双模式）：
 * - App 控制（默认）：在 App 内设置间隔 / 张数 / 选项，按计划逐张触发相机拍摄；
 * - 相机内置：App 不能修改相机菜单参数，只读取当前配置并直接启停 / 监控；
 * - 设置页顶部提供两种模式的切换卡片，切换时通过 ViewModel 保存选择。
 */
@Composable
fun IntervalShootingSetupScreen(
    viewModel: IntervalShootingViewModel,
    connected: Boolean,
    details: CameraDetails?,
    onBack: () -> Unit,
    onGoConnect: () -> Unit,
    onStarted: () -> Unit,
) {
    val mode by viewModel.mode.collectAsState()
    val cameraPlan by viewModel.cameraPlan.collectAsState()
    val planLoading by viewModel.planLoading.collectAsState()
    val planError by viewModel.planError.collectAsState()
    val startError by viewModel.startError.collectAsState()
    val cameraElectronicShutter by viewModel.cameraElectronicShutter.collectAsState()

    BackHandler(onBack = onBack)

    // 首次进入清掉旧的启动错误；连接由断开恢复为已连接时也清掉「请先连接相机」之类错误
    var wasConnected by remember { mutableStateOf(connected) }
    var firstComposition by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (firstComposition) {
            firstComposition = false
            if (connected) viewModel.clearStartError()
        }
    }
    LaunchedEffect(connected, mode) {
        if (connected) {
            if (!wasConnected) viewModel.clearStartError()
            if (mode == IntervalMode.CAMERA_BUILT_IN) viewModel.refreshCameraPlan()
        }
        wasConnected = connected
    }

    val onStartClick: () -> Unit = {
        if (connected && viewModel.startIntervalShooting()) {
            onStarted()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        // ===== 顶部栏：返回 / 面包屑 + 标题 / 相机状态胶囊 =====
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GraphiteIconButton(
                icon = Icons.Filled.ChevronLeft,
                contentDescription = stringResource(R.string.intv_back),
                onClick = onBack,
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.intv_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.intv_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            CameraStatusPill(
                connected = connected,
                details = details,
                onClick = if (connected) null else onGoConnect,
            )
        }

        Spacer(Modifier.height(12.dp))

        // ===== 模式选择：App 控制（默认）/ 相机内置 =====
        IntervalModeSelector(
            mode = mode,
            onSelect = { next ->
                if (next != mode) {
                    viewModel.clearStartError()
                    viewModel.setMode(next)
                }
            },
        )

        Spacer(Modifier.height(14.dp))

        if (mode == IntervalMode.APP_CONTROLLED) {
            AppIntervalSetupContent(
                viewModel = viewModel,
                connected = connected,
                onGoConnect = onGoConnect,
                onStarted = onStarted,
            )
        } else {
            // ===== 头图：相机内置间隔拍摄定位 =====
            SetupHeroCard(
                connected = connected,
                plan = cameraPlan,
                planLoading = planLoading,
            )

            Spacer(Modifier.height(14.dp))

            // ===== 三步引导 =====
            Text(
                text = stringResource(R.string.intv_guide_title),
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    GuideStep(
                        index = 1,
                        title = stringResource(R.string.intv_guide_step1_title),
                        subtitle = stringResource(R.string.intv_guide_step1_sub),
                    )
                    GraphiteDivider()
                    GuideStep(
                        index = 2,
                        title = stringResource(R.string.intv_guide_step2_title),
                        subtitle = stringResource(R.string.intv_guide_step2_sub),
                    )
                    GraphiteDivider()
                    GuideStep(
                        index = 3,
                        title = stringResource(R.string.intv_guide_step3_title),
                        subtitle = stringResource(R.string.intv_guide_step3_sub),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ===== 相机当前配置卡片 =====
            CameraPlanCard(
                connected = connected,
                plan = cameraPlan,
                planLoading = planLoading,
                planError = planError,
                onReload = { viewModel.refreshCameraPlan() },
                onGoConnect = onGoConnect,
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
                        title = stringResource(R.string.appint_opt_eshutter_title),
                        subtitle = stringResource(R.string.intv_builtin_opt_eshutter_sub),
                        checked = cameraElectronicShutter,
                        onCheckedChange = viewModel::setCameraElectronicShutter,
                    )
                }
            }

            // 启动失败提示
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

            Spacer(Modifier.height(14.dp))

            // ===== 主按钮：开始间隔拍摄 =====
            GraphitePrimaryButton(
                text = stringResource(R.string.intv_start),
                onClick = onStartClick,
                icon = Icons.Filled.PlayArrow,
                enabled = connected,
                modifier = Modifier.padding(horizontal = 18.dp),
            )

            Text(
                text = stringResource(R.string.intv_setup_footer),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun IntervalModeSelector(
    mode: IntervalMode,
    onSelect: (IntervalMode) -> Unit,
) {
    Column(Modifier.padding(horizontal = 18.dp)) {
        Text(
            text = stringResource(R.string.appint_mode_section),
            color = Graphite.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IntervalModeCard(
                title = stringResource(R.string.appint_mode_app_title),
                subtitle = stringResource(R.string.appint_mode_app_sub),
                selected = mode == IntervalMode.APP_CONTROLLED,
                onClick = { onSelect(IntervalMode.APP_CONTROLLED) },
                modifier = Modifier.weight(1f),
            )
            IntervalModeCard(
                title = stringResource(R.string.appint_mode_builtin_title),
                subtitle = stringResource(R.string.appint_mode_builtin_sub),
                selected = mode == IntervalMode.CAMERA_BUILT_IN,
                onClick = { onSelect(IntervalMode.CAMERA_BUILT_IN) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun IntervalModeCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.98f)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 112.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (selected) Graphite.accentSoft else Graphite.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Graphite.accent else Graphite.line,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = if (selected) Graphite.accentText else Graphite.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = if (selected) Graphite.textDim else Graphite.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun SetupHeroCard(
    connected: Boolean,
    plan: IntervalPlanInfo?,
    planLoading: Boolean,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .height(184.dp)
            .clip(shape)
            .background(Color(0xFF0B0E13))
            .border(1.dp, Graphite.line, shape),
    ) {
        IntervalShootingHeroArt(Modifier.matchParentSize())

        // 顶部标签
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Graphite.accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.intv_hero_badge),
                    color = Graphite.accentInk,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99080C13))
                    .border(1.dp, Color.White.copy(alpha = 0.17f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = Color(0xFFF2B64C),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.intv_hero_chip),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // 底部定位文案 + 已读取的相机计划摘要
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.intv_hero_title),
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.intv_hero_sub),
                color = Color.White.copy(alpha = 0.76f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (connected && !planLoading && plan != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (plan.active) {
                        BreathingDot(Graphite.ok, 5.dp)
                    } else {
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF2B64C)),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (plan.totalShots > 0) {
                            stringResource(
                                R.string.intv_hero_plan_summary,
                                plan.totalShots,
                                IntervalShootingFormat.formatDurationOrDash(plan.totalTimeSec),
                            )
                        } else {
                            stringResource(
                                R.string.intv_hero_plan_summary_time,
                                IntervalShootingFormat.formatDurationOrDash(plan.totalTimeSec),
                            )
                        },
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideStep(
    index: Int,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Graphite.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = index.toString(),
                color = Graphite.accentText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun CameraPlanCard(
    connected: Boolean,
    plan: IntervalPlanInfo?,
    planLoading: Boolean,
    planError: String?,
    onReload: () -> Unit,
    onGoConnect: () -> Unit,
) {
    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Graphite.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = Graphite.accentText,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.intv_config_title),
                    color = Graphite.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                ReloadPill(
                    enabled = connected && !planLoading,
                    onClick = onReload,
                )
            }

            Spacer(Modifier.height(12.dp))

            when {
                !connected -> ConnectHintRow(onClick = onGoConnect)
                planLoading -> PlanLoadingRow()
                plan != null -> PlanInfoBody(plan = plan)
                else -> PlanMissingBody(planError = planError)
            }
        }
    }
}

@Composable
private fun ReloadPill(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.96f)
    val shape = RoundedCornerShape(50)
    val tint = if (enabled) Graphite.accentText else Graphite.muted
    Row(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (enabled) Graphite.accentSoft else Graphite.surfaceHigh)
            .border(1.dp, if (enabled) Graphite.accentLine else Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.intv_config_reload),
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConnectHintRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surfaceHigh)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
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
            text = stringResource(R.string.intv_connect_hint),
            color = Graphite.textDim,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.intv_go_connect),
            color = Graphite.accentText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlanLoadingRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            color = Graphite.accentText,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.intv_plan_loading),
                color = Graphite.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.intv_plan_loading_sub),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.5.sp,
            )
        }
    }
}

@Composable
private fun PlanInfoBody(plan: IntervalPlanInfo) {
    Column {
        if (plan.active) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BreathingDot(Graphite.ok, 8.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = activePlanText(plan),
                    color = Graphite.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Text(
                text = idlePlanText(plan),
                color = Graphite.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 19.sp,
            )
        }

        val intervalSec = plan.estimatedIntervalSec
        if (intervalSec != null && intervalSec > 0L) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = Graphite.accentText,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        R.string.intv_plan_interval,
                        intervalUnitText(intervalSec),
                    ),
                    color = Graphite.textDim,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.intv_plan_note),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun idlePlanText(plan: IntervalPlanInfo): String {
    val shots = plan.totalShots
    val time = plan.totalTimeSec
    return when {
        shots > 0 && time > 0L -> stringResource(
            R.string.intv_plan_totals,
            shots,
            IntervalShootingFormat.formatDurationOrDash(time),
        )
        shots > 0 -> stringResource(R.string.intv_plan_totals_shots, shots)
        time > 0L -> stringResource(
            R.string.intv_plan_totals_time,
            IntervalShootingFormat.formatDurationOrDash(time),
        )
        else -> stringResource(R.string.intv_plan_unset)
    }
}

@Composable
private fun activePlanText(plan: IntervalPlanInfo): String {
    val shots = plan.totalShots
    val time = plan.totalTimeSec
    return when {
        shots > 0 && time > 0L -> stringResource(
            R.string.intv_plan_active,
            shots,
            IntervalShootingFormat.formatDurationOrDash(time),
        )
        shots > 0 -> stringResource(R.string.intv_plan_active_shots, shots)
        time > 0L -> stringResource(
            R.string.intv_plan_active_time,
            IntervalShootingFormat.formatDurationOrDash(time),
        )
        else -> stringResource(R.string.intv_plan_active_generic)
    }
}

@Composable
private fun PlanMissingBody(planError: String?) {
    Column {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = Graphite.muted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.intv_plan_missing),
                color = Graphite.textDim,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.weight(1f),
            )
        }
        if (!planError.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.intv_plan_error, planError),
                color = Graphite.danger,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
            )
        }
    }
}

@Composable
private fun intervalUnitText(sec: Long): String {
    val total = sec.coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return when {
        hours > 0L && minutes == 0L && seconds == 0L ->
            stringResource(R.string.intv_interval_unit_hours, hours)
        hours > 0L && seconds == 0L ->
            stringResource(R.string.intv_interval_unit_hours_min, hours, minutes)
        hours > 0L ->
            stringResource(R.string.intv_interval_unit_hours_min_sec, hours, minutes, seconds)
        minutes > 0L && seconds == 0L ->
            stringResource(R.string.intv_interval_unit_minutes, minutes)
        minutes > 0L ->
            stringResource(R.string.intv_interval_unit_min_sec, minutes, seconds)
        else ->
            stringResource(R.string.intv_interval_unit_seconds, seconds)
    }
}
