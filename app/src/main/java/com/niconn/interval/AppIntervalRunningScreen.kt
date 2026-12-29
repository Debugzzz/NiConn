package com.niconn.interval

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.AppLanguage
import com.niconn.app.Graphite
import com.niconn.app.GraphiteAlert
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import com.niconn.service.AppIntervalPhase
import com.niconn.service.AppIntervalPlan
import com.niconn.service.AppIntervalProgress

/**
 * App 控制模式运行 / 结果页：
 * - 展示 App 侧逐张触发拍摄的实时进度、倒计时与结果，不需要 LiveView 预览；
 * - 支持暂停 / 继续、结束确认、失败重试本张、完成后再次拍摄；
 * - 照片由相机写入存储卡，App 不下载、不合成视频。
 */
@Composable
fun AppIntervalRunningScreen(
    viewModel: IntervalShootingViewModel,
    cameraName: String?,
    onExitToSetup: () -> Unit,
) {
    val context = LocalContext.current
    val progress by viewModel.appProgress.collectAsState()
    val config by viewModel.config.collectAsState()
    val english by AppLanguage.isEnglish.collectAsState()
    val phase = progress.phase
    var showStopConfirm by remember { mutableStateOf(false) }

    val isOngoing = when (phase) {
        AppIntervalPhase.PREPARING,
        AppIntervalPhase.WAITING,
        AppIntervalPhase.CAPTURING,
        AppIntervalPhase.PAUSED,
        -> true
        else -> false
    }

    val handleBack: () -> Unit = {
        if (isOngoing) showStopConfirm = true else onExitToSetup()
    }
    BackHandler { handleBack() }

    // 确认框打开期间若拍摄自然结束，自动收起
    LaunchedEffect(phase) {
        val stillOngoing = when (phase) {
            AppIntervalPhase.PREPARING,
            AppIntervalPhase.WAITING,
            AppIntervalPhase.CAPTURING,
            AppIntervalPhase.PAUSED,
            -> true
            else -> false
        }
        if (!stillOngoing) showStopConfirm = false
    }

    val onRestart: () -> Unit = {
        if (!viewModel.startAppInterval()) {
            val error = viewModel.startError.value ?: context.getString(R.string.appint_start_failed)
            Toast.makeText(
                context,
                context.getString(R.string.appint_restart_failed, error),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        AppRunningHeroHeader(
            phase = phase,
            cameraName = cameraName,
            onBack = handleBack,
        )

        Spacer(Modifier.height(14.dp))

        ProgressOverviewCard(progress = progress)

        Spacer(Modifier.height(10.dp))

        CountdownCard(progress = progress, english = english)

        Spacer(Modifier.height(16.dp))

        // ===== 底部操作区 =====
        when (phase) {
            AppIntervalPhase.PREPARING,
            AppIntervalPhase.WAITING,
            AppIntervalPhase.CAPTURING,
            AppIntervalPhase.PAUSED,
            -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DangerActionButton(
                    text = stringResource(R.string.appint_stop),
                    modifier = Modifier
                        .width(118.dp)
                        .height(56.dp),
                    onClick = { showStopConfirm = true },
                )
                AccentActionButton(
                    text = stringResource(
                        if (phase == AppIntervalPhase.PAUSED) {
                            R.string.appint_resume
                        } else {
                            R.string.appint_pause
                        },
                    ),
                    icon = if (phase == AppIntervalPhase.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    onClick = {
                        if (phase == AppIntervalPhase.PAUSED) {
                            viewModel.resumeAppInterval()
                        } else {
                            viewModel.pauseAppInterval()
                        }
                    },
                )
            }

            AppIntervalPhase.ERROR -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.appint_stop),
                    modifier = Modifier
                        .width(118.dp)
                        .height(56.dp),
                    onClick = {
                        viewModel.stopAppInterval()
                        onExitToSetup()
                    },
                )
                AccentActionButton(
                    text = stringResource(R.string.appint_retry_shot),
                    icon = Icons.Filled.Refresh,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    onClick = { viewModel.retryAppInterval() },
                )
            }

            AppIntervalPhase.COMPLETED -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.appint_shoot_again),
                    modifier = Modifier
                        .width(118.dp)
                        .height(56.dp),
                    onClick = onRestart,
                )
                AccentActionButton(
                    text = stringResource(R.string.appint_done),
                    icon = Icons.Filled.Check,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    onClick = onExitToSetup,
                )
            }

            AppIntervalPhase.STOPPED,
            AppIntervalPhase.IDLE,
            -> AccentActionButton(
                text = stringResource(R.string.appint_done),
                icon = Icons.Filled.Check,
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                onClick = onExitToSetup,
            )
        }

        if (isOngoing) {
            Spacer(Modifier.height(10.dp))
            ActiveHint(guardEnabled = config.guardEnabled)
        }
    }

    if (showStopConfirm) {
        GraphiteAlert(
            title = stringResource(R.string.appint_stop_confirm_title),
            onDismiss = { showStopConfirm = false },
            confirmText = stringResource(R.string.appint_stop_confirm_yes),
            onConfirm = {
                viewModel.stopAppInterval()
                onExitToSetup()
            },
            dismissText = stringResource(R.string.appint_stop_confirm_no),
            destructive = true,
            hasBody = true,
        ) {
            Text(
                text = stringResource(
                    R.string.appint_stop_confirm_body,
                    progress.shotsTaken,
                    progress.totalShots,
                ),
                color = Graphite.textDim,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun AppRunningHeroHeader(
    phase: AppIntervalPhase,
    cameraName: String?,
    onBack: () -> Unit,
) {
    val shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(shape)
            .background(Color(0xFF0B0E13)),
    ) {
        IntervalShootingHeroArt(Modifier.matchParentSize())

        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val interaction = remember { MutableInteractionSource() }
            val scale = rememberPressScale(interaction, 0.9f)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(CircleShape)
                    .background(Color(0x99080D15))
                    .border(1.dp, Color.White.copy(alpha = 0.17f), CircleShape)
                    .clickable(interactionSource = interaction, indication = null, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.appint_back),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            val dotColor = when (phase) {
                AppIntervalPhase.COMPLETED -> Graphite.ok
                AppIntervalPhase.ERROR -> Graphite.danger
                AppIntervalPhase.STOPPED, AppIntervalPhase.IDLE -> Graphite.muted
                AppIntervalPhase.PAUSED -> Graphite.accent.copy(alpha = 0.62f)
                else -> Graphite.accent
            }
            val pulsing = when (phase) {
                AppIntervalPhase.PREPARING,
                AppIntervalPhase.WAITING,
                AppIntervalPhase.CAPTURING,
                -> true
                else -> false
            }
            AppHeroPill(
                text = stringResource(appPhaseLabelRes(phase)),
                dotColor = dotColor,
                pulsing = pulsing,
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.appint_running_title),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.appint_hero_readout,
                    cameraName ?: stringResource(R.string.appint_camera_fallback),
                ),
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.1.sp,
            )
        }
    }
}

@Composable
private fun AppHeroPill(
    text: String,
    dotColor: Color,
    pulsing: Boolean,
) {
    val shape = RoundedCornerShape(50)
    val transition = rememberInfiniteTransition(label = "appIntPulse")
    val alpha by transition.animateFloat(
        initialValue = if (pulsing) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "appIntPulseAlpha",
    )
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Color(0x99080C13))
            .border(1.dp, Color.White.copy(alpha = 0.17f), shape)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = dotColor.alpha * (if (pulsing) alpha else 1f))),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private fun appPhaseLabelRes(phase: AppIntervalPhase): Int = when (phase) {
    AppIntervalPhase.IDLE -> R.string.appint_phase_idle
    AppIntervalPhase.PREPARING -> R.string.appint_phase_preparing
    AppIntervalPhase.WAITING -> R.string.appint_phase_waiting
    AppIntervalPhase.CAPTURING -> R.string.appint_phase_capturing
    AppIntervalPhase.PAUSED -> R.string.appint_phase_paused
    AppIntervalPhase.COMPLETED -> R.string.appint_phase_completed
    AppIntervalPhase.STOPPED -> R.string.appint_phase_stopped
    AppIntervalPhase.ERROR -> R.string.appint_phase_error
}

@Composable
private fun ProgressOverviewCard(progress: AppIntervalProgress) {
    val phase = progress.phase
    val totalShots = progress.totalShots.coerceAtLeast(0)
    val shownTaken = if (phase == AppIntervalPhase.COMPLETED) {
        maxOf(progress.shotsTaken, totalShots)
    } else {
        progress.shotsTaken
    }
    val fraction = AppIntervalPlan.progressFraction(shownTaken, totalShots)
    val percent = AppIntervalPlan.percent(shownTaken, totalShots)
    val barColor = when (phase) {
        AppIntervalPhase.COMPLETED -> Graphite.ok
        AppIntervalPhase.ERROR -> Graphite.danger
        AppIntervalPhase.STOPPED, AppIntervalPhase.IDLE -> Graphite.muted
        AppIntervalPhase.PAUSED -> Graphite.accent.copy(alpha = 0.55f)
        else -> Graphite.accent
    }
    val accentTextColor = when (phase) {
        AppIntervalPhase.COMPLETED -> Graphite.ok
        AppIntervalPhase.ERROR -> Graphite.danger
        AppIntervalPhase.STOPPED, AppIntervalPhase.IDLE -> Graphite.muted
        AppIntervalPhase.PAUSED -> Graphite.accentText.copy(alpha = 0.72f)
        else -> Graphite.accentText
    }
    val ongoing = when (phase) {
        AppIntervalPhase.PREPARING,
        AppIntervalPhase.WAITING,
        AppIntervalPhase.CAPTURING,
        AppIntervalPhase.PAUSED,
        -> true
        else -> false
    }
    val remainingMs = if (ongoing) progress.remainingMs.coerceAtLeast(0L) else 0L
    val startedClock = if (progress.startedAtWallMs > 0L) {
        AppIntervalPlan.formatClockOfDay(progress.startedAtWallMs)
    } else {
        "--:--"
    }
    val endClock = if (
        progress.startedAtWallMs > 0L &&
        phase != AppIntervalPhase.IDLE &&
        phase != AppIntervalPhase.ERROR
    ) {
        AppIntervalPlan.formatEndClock(
            progress.startedAtWallMs + progress.elapsedMs.coerceAtLeast(0L),
            remainingMs,
        )
    } else {
        "--:--"
    }

    val cardShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, cardShape)
            .padding(16.dp),
    ) {
        // 进度标题 + 百分比
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = stringResource(
                    R.string.appint_progress_shots,
                    shownTaken,
                    totalShots,
                ),
                color = Graphite.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 23.sp,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.appint_percent, percent),
                color = accentTextColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 23.sp,
            )
        }

        Spacer(Modifier.height(9.dp))
        AppProgressBar(fraction = fraction, color = barColor)
        Spacer(Modifier.height(12.dp))

        // 开始 / 预计结束时刻
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.appint_time_started, startedClock),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.appint_time_estimated_end, endClock),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Spacer(Modifier.height(12.dp))

        // 已用时间 / 剩余时间 / 已拍摄
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppMetricCell(
                label = stringResource(R.string.appint_metric_elapsed),
                value = AppIntervalPlan.formatClockMs(progress.elapsedMs),
                modifier = Modifier.weight(1f),
            )
            AppMetricDivider()
            AppMetricCell(
                label = stringResource(R.string.appint_metric_remaining),
                value = AppIntervalPlan.formatClockMs(remainingMs, roundUp = true),
                modifier = Modifier.weight(1f),
            )
            AppMetricDivider()
            AppMetricCell(
                label = stringResource(R.string.appint_metric_taken),
                value = stringResource(
                    R.string.appint_metric_taken_value,
                    shownTaken,
                    totalShots,
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AppProgressBar(
    fraction: Float,
    color: Color,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(300, easing = Motion.easeOut),
        label = "appIntProgressBar",
    )
    val track = Graphite.surfaceHigh
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(12.dp),
    ) {
        val cy = size.height / 2f
        val barHeight = 8.dp.toPx()
        val radius = barHeight / 2f
        drawRoundRect(
            color = track,
            topLeft = Offset(0f, cy - radius),
            size = Size(size.width, barHeight),
            cornerRadius = CornerRadius(radius, radius),
        )
        val fillWidth = size.width * animated
        if (fillWidth > 0f) {
            val drawn = fillWidth.coerceAtLeast(barHeight).coerceAtMost(size.width)
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, cy - radius),
                size = Size(drawn, barHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}

@Composable
private fun AppMetricDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(34.dp)
            .background(Graphite.line),
    )
}

@Composable
private fun AppMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = Graphite.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun CountdownCard(
    progress: AppIntervalProgress,
    english: Boolean,
) {
    val phase = progress.phase
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, cardShape)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (phase) {
            AppIntervalPhase.PREPARING -> BusyStatus(
                title = stringResource(R.string.appint_card_preparing_title),
                subtitle = stringResource(R.string.appint_card_preparing_sub),
                accent = Graphite.accent,
            )

            AppIntervalPhase.CAPTURING -> BusyStatus(
                title = stringResource(R.string.appint_card_capturing_title),
                subtitle = stringResource(R.string.appint_card_capturing_sub),
                accent = Graphite.accent,
            )

            AppIntervalPhase.WAITING -> CountdownRingSection(
                fraction = AppIntervalPlan.countdownFraction(
                    progress.msUntilNextShot,
                    progress.intervalMs,
                ),
                ringColor = Graphite.accent,
                countdown = AppIntervalPlan.formatCountdown(progress.msUntilNextShot),
                title = stringResource(R.string.appint_card_waiting_title),
                subtitle = stringResource(
                    R.string.appint_card_waiting_sub,
                    AppIntervalPlan.intervalShort(
                        (progress.intervalMs / 1000L).toInt(),
                        english,
                    ),
                ),
            )

            AppIntervalPhase.PAUSED -> CountdownRingSection(
                fraction = AppIntervalPlan.countdownFraction(
                    progress.msUntilNextShot,
                    progress.intervalMs,
                ),
                ringColor = Graphite.accent.copy(alpha = 0.45f),
                countdown = AppIntervalPlan.formatCountdown(progress.msUntilNextShot),
                title = stringResource(R.string.appint_card_paused_title),
                subtitle = stringResource(R.string.appint_card_paused_sub),
                accent = true,
            )

            AppIntervalPhase.COMPLETED -> {
                val count = maxOf(progress.shotsTaken, progress.totalShots)
                StatusBadge(
                    icon = Icons.Filled.CheckCircle,
                    tint = Graphite.ok,
                    background = Graphite.ok.copy(alpha = 0.14f),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.appint_card_completed_title),
                    color = Graphite.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.appint_card_completed_sub, count),
                    color = Graphite.textDim,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.appint_card_completed_note),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                )
            }

            AppIntervalPhase.STOPPED -> {
                StatusBadge(
                    icon = Icons.Filled.Stop,
                    tint = Graphite.muted,
                    background = Graphite.surfaceHigh,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.appint_card_stopped_title),
                    color = Graphite.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.appint_card_stopped_sub,
                        progress.shotsTaken,
                    ),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                )
            }

            AppIntervalPhase.ERROR -> {
                StatusBadge(
                    icon = Icons.Filled.ErrorOutline,
                    tint = Graphite.danger,
                    background = Graphite.dangerSoft,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.appint_card_error_title),
                    color = Graphite.danger,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = progress.error ?: stringResource(R.string.appint_error_fallback),
                    color = Graphite.textDim,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.appint_card_error_shots, progress.shotsTaken),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                )
            }

            AppIntervalPhase.IDLE -> {
                StatusBadge(
                    icon = Icons.Filled.PlayArrow,
                    tint = Graphite.muted,
                    background = Graphite.surfaceHigh,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.appint_card_idle_title),
                    color = Graphite.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.appint_card_idle_sub),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun BusyStatus(
    title: String,
    subtitle: String,
    accent: Color,
) {
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = accent,
            strokeWidth = 3.dp,
            modifier = Modifier.size(52.dp),
        )
    }
    Spacer(Modifier.height(14.dp))
    Text(
        text = title,
        color = Graphite.text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = subtitle,
        color = Graphite.muted,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun CountdownRingSection(
    fraction: Float,
    ringColor: Color,
    countdown: String,
    title: String,
    subtitle: String,
    accent: Boolean = false,
) {
    Text(
        text = title,
        color = if (accent) Graphite.accentText else Graphite.textDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Box(
        Modifier.size(154.dp),
        contentAlignment = Alignment.Center,
    ) {
        val track = Graphite.track
        Canvas(Modifier.matchParentSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = countdown,
                color = Graphite.text,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = stringResource(R.string.appint_countdown_unit),
                color = Graphite.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        text = subtitle,
        color = Graphite.muted,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StatusBadge(
    icon: ImageVector,
    tint: Color,
    background: Color,
) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
private fun ActiveHint(guardEnabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.Info,
            contentDescription = null,
            tint = Graphite.accentText,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = stringResource(
                if (guardEnabled) R.string.appint_hint_guard_on else R.string.appint_hint_guard_off,
            ),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.5.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AccentActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (enabled) Graphite.accent else Graphite.surfaceHigh)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Graphite.accentInk else Graphite.muted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = if (enabled) Graphite.accentInk else Graphite.muted,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Graphite.accentText,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DangerActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Graphite.danger)
            .border(1.dp, Graphite.danger, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Stop,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
        )
    }
}
