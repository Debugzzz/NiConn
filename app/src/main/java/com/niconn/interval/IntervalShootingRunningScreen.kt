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
import com.niconn.app.Graphite
import com.niconn.app.GraphiteAlert
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import com.niconn.service.IntervalShootingPhase
import com.niconn.service.IntervalShootingProgress
import kotlin.math.roundToInt

/**
 * 间隔拍摄运行 / 结果页：
 * - 只展示相机内置间隔拍摄的阶段、实时进度与停止控制，不启动 LiveView 预览；
 * - 照片由相机直接写入存储卡，App 不扫描、不下载、不生成视频；
 * - 停止 / 完成 / 中断后停留在本页展示结果，由用户选择「再拍一次」或返回设置页。
 */
@Composable
fun IntervalShootingRunningScreen(
    viewModel: IntervalShootingViewModel,
    cameraName: String?,
    onExitToSetup: () -> Unit,
) {
    val context = LocalContext.current
    val progress by viewModel.progress.collectAsState()
    val phase = progress.phase
    var showStopConfirm by remember { mutableStateOf(false) }

    val handleBack: () -> Unit = {
        when (phase) {
            IntervalShootingPhase.STARTING, IntervalShootingPhase.SHOOTING -> showStopConfirm = true
            // 停止中：留在本页等待相机完成停止与结果，不响应返回
            IntervalShootingPhase.STOPPING -> Unit
            else -> onExitToSetup()
        }
    }
    BackHandler { handleBack() }

    // 确认框打开期间若拍摄自然结束，自动收起确认框
    LaunchedEffect(phase) {
        if (phase != IntervalShootingPhase.STARTING && phase != IntervalShootingPhase.SHOOTING) {
            showStopConfirm = false
        }
    }

    val onRestart: () -> Unit = {
        if (!viewModel.startIntervalShooting()) {
            val error = viewModel.startError.value
            val message = if (error != null) {
                context.getString(R.string.intv_restart_failed, error)
            } else {
                context.getString(R.string.intv_start_failed)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        RunningHeroHeader(
            phase = phase,
            cameraName = cameraName,
            onBack = handleBack,
        )

        Spacer(Modifier.height(14.dp))

        if (phase == IntervalShootingPhase.ERROR) {
            ErrorSection(progress)
        } else {
            ProgressSection(progress)
            if (phase == IntervalShootingPhase.COMPLETED || phase == IntervalShootingPhase.STOPPED) {
                Spacer(Modifier.height(12.dp))
                ResultSection(progress)
            }
        }

        Spacer(Modifier.height(16.dp))

        // ===== 底部操作区 =====
        when (phase) {
            IntervalShootingPhase.ERROR -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.intv_back),
                    modifier = Modifier
                        .width(118.dp)
                        .height(56.dp),
                    onClick = onExitToSetup,
                )
                AccentActionButton(
                    text = stringResource(R.string.intv_restart),
                    icon = Icons.Filled.Refresh,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    onClick = onRestart,
                )
            }
            IntervalShootingPhase.COMPLETED, IntervalShootingPhase.STOPPED -> Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.intv_restart_again),
                    modifier = Modifier
                        .width(118.dp)
                        .height(56.dp),
                    onClick = onRestart,
                )
                AccentActionButton(
                    text = stringResource(R.string.intv_done),
                    icon = Icons.Filled.Check,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    onClick = onExitToSetup,
                )
            }
            IntervalShootingPhase.STARTING, IntervalShootingPhase.SHOOTING -> StopShootingButton(
                text = stringResource(R.string.intv_stop),
                enabled = true,
                loading = false,
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                onClick = { showStopConfirm = true },
            )
            IntervalShootingPhase.STOPPING -> StopShootingButton(
                text = stringResource(R.string.intv_stopping_button),
                enabled = false,
                loading = true,
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                onClick = {},
            )
            IntervalShootingPhase.IDLE -> SecondaryActionButton(
                text = stringResource(R.string.intv_back),
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                onClick = onExitToSetup,
            )
        }

        if (phase != IntervalShootingPhase.ERROR) {
            Text(
                text = stringResource(R.string.intv_running_footer),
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

    if (showStopConfirm) {
        val bodyText = when {
            progress.totalShots > 0 -> stringResource(
                R.string.intv_stop_confirm_body_counts,
                progress.shotsTaken,
                progress.totalShots,
            )
            progress.shotsTaken > 0 -> stringResource(
                R.string.intv_stop_confirm_body_taken,
                progress.shotsTaken,
            )
            else -> stringResource(R.string.intv_stop_confirm_body_generic)
        }
        GraphiteAlert(
            title = stringResource(R.string.intv_stop_confirm_title),
            onDismiss = { showStopConfirm = false },
            confirmText = stringResource(R.string.intv_stop_confirm_yes),
            onConfirm = { viewModel.stopIntervalShooting() },
            dismissText = stringResource(R.string.intv_stop_confirm_no),
            destructive = true,
            hasBody = true,
        ) {
            Text(
                text = bodyText,
                color = Graphite.textDim,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun RunningHeroHeader(
    phase: IntervalShootingPhase,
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
                    contentDescription = stringResource(R.string.intv_back),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            val badgeColor = when (phase) {
                IntervalShootingPhase.COMPLETED -> Graphite.ok
                IntervalShootingPhase.ERROR -> Graphite.danger
                IntervalShootingPhase.STOPPED, IntervalShootingPhase.IDLE -> Graphite.muted
                else -> Graphite.accent
            }
            val pulsing = phase == IntervalShootingPhase.STARTING ||
                phase == IntervalShootingPhase.SHOOTING ||
                phase == IntervalShootingPhase.STOPPING
            HeroPill(
                text = stringResource(phaseLabelRes(phase)),
                dotColor = badgeColor,
                pulsing = pulsing,
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.intv_running_title),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.intv_hero_readout,
                    cameraName ?: stringResource(R.string.intv_camera_fallback),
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
private fun HeroPill(
    text: String,
    dotColor: Color,
    pulsing: Boolean,
) {
    val shape = RoundedCornerShape(50)
    val transition = rememberInfiniteTransition(label = "intvPulse")
    val alpha by transition.animateFloat(
        initialValue = if (pulsing) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "intvPulseAlpha",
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
                .background(dotColor.copy(alpha = if (pulsing) alpha else 1f)),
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

private fun phaseLabelRes(phase: IntervalShootingPhase): Int = when (phase) {
    IntervalShootingPhase.IDLE -> R.string.intv_phase_idle
    IntervalShootingPhase.STARTING -> R.string.intv_phase_starting
    IntervalShootingPhase.SHOOTING -> R.string.intv_phase_shooting
    IntervalShootingPhase.STOPPING -> R.string.intv_phase_stopping
    IntervalShootingPhase.COMPLETED -> R.string.intv_phase_completed
    IntervalShootingPhase.STOPPED -> R.string.intv_phase_stopped
    IntervalShootingPhase.ERROR -> R.string.intv_phase_error
}

private fun phaseStatusSubRes(phase: IntervalShootingPhase): Int = when (phase) {
    IntervalShootingPhase.IDLE -> R.string.intv_status_idle
    IntervalShootingPhase.STARTING -> R.string.intv_status_starting
    IntervalShootingPhase.SHOOTING -> R.string.intv_status_shooting
    IntervalShootingPhase.STOPPING -> R.string.intv_status_stopping
    IntervalShootingPhase.COMPLETED -> R.string.intv_status_completed
    IntervalShootingPhase.STOPPED -> R.string.intv_status_stopped
    IntervalShootingPhase.ERROR -> R.string.intv_status_error
}

@Composable
private fun ProgressSection(progress: IntervalShootingProgress) {
    val phase = progress.phase
    // 相机优先上报剩余时间；remainingMs 由控制器换算，缺失时回退到相机原始剩余秒数
    val effectiveRemainingMs = progress.remainingMs.takeIf { it > 0L }
        ?: progress.remainingTimeSec?.takeIf { it >= 0L }?.let { it * 1000L }
    val fraction = IntervalShootingFormat.progressFraction(
        totalTimeSec = progress.totalTimeSec,
        remainingMs = effectiveRemainingMs,
        shotsTaken = progress.shotsTaken,
        totalShots = progress.totalShots,
        completed = phase == IntervalShootingPhase.COMPLETED,
    )
    val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
    val accent = when (phase) {
        IntervalShootingPhase.COMPLETED -> Graphite.ok
        IntervalShootingPhase.STOPPED, IntervalShootingPhase.IDLE -> Graphite.muted
        IntervalShootingPhase.ERROR -> Graphite.danger
        else -> Graphite.accent
    }
    val statusIcon: ImageVector = when (phase) {
        IntervalShootingPhase.COMPLETED -> Icons.Filled.CheckCircle
        IntervalShootingPhase.STOPPED, IntervalShootingPhase.STOPPING -> Icons.Filled.Stop
        IntervalShootingPhase.ERROR -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.PlayArrow
    }

    val elapsedText = IntervalShootingFormat.formatClockMs(progress.elapsedMs)
    val remainingForDisplayMs = when (phase) {
        IntervalShootingPhase.STARTING,
        IntervalShootingPhase.SHOOTING,
        IntervalShootingPhase.STOPPING -> effectiveRemainingMs ?: 0L
        else -> 0L
    }
    val remainingText = IntervalShootingFormat.formatClockMs(remainingForDisplayMs, roundUp = true)
    val totalText = IntervalShootingFormat.formatDurationOrDash(progress.totalTimeSec)
    val startedClock = if (progress.startedAtWallMs > 0L) {
        IntervalShootingFormat.formatClockOfDay(progress.startedAtWallMs)
    } else {
        null
    }
    val endClock = if (phase == IntervalShootingPhase.IDLE || phase == IntervalShootingPhase.ERROR) {
        null
    } else {
        IntervalShootingFormat.estimateEndClock(
            startedAtWallMs = progress.startedAtWallMs,
            elapsedMs = progress.elapsedMs,
            remainingMs = remainingForDisplayMs,
        )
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
        // 阶段状态行
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(phaseLabelRes(phase)),
                    color = Graphite.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(phaseStatusSubRes(phase)),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 张数 + 百分比
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.intv_progress_label),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (progress.totalShots > 0) {
                        stringResource(
                            R.string.intv_progress_shots_value,
                            progress.shotsTaken,
                            progress.totalShots,
                        )
                    } else {
                        stringResource(R.string.intv_progress_shots_unknown, progress.shotsTaken)
                    },
                    color = Graphite.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 24.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.intv_percent, percent),
                color = accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 24.sp,
            )
        }

        Spacer(Modifier.height(8.dp))
        IntervalProgressBar(fraction = fraction, color = accent)
        Spacer(Modifier.height(12.dp))

        // 开始 / 预计结束时刻
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.intv_time_started, startedClock ?: "--:--"),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.intv_time_estimated_end, endClock ?: "--:--"),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Spacer(Modifier.height(12.dp))

        // 已用 / 预计剩余 / 相机总时长
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetricCell(
                label = stringResource(R.string.intv_metric_elapsed),
                value = elapsedText,
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricCell(
                label = stringResource(R.string.intv_metric_remaining),
                value = remainingText,
                modifier = Modifier.weight(1f),
            )
            MetricDivider()
            MetricCell(
                label = stringResource(R.string.intv_metric_total_time),
                value = totalText,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (phase == IntervalShootingPhase.STARTING || phase == IntervalShootingPhase.SHOOTING) {
        Spacer(Modifier.height(10.dp))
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
                text = stringResource(R.string.intv_shooting_note),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.5.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun IntervalProgressBar(
    fraction: Float,
    color: Color,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(300, easing = Motion.easeOut),
        label = "intvProgressBar",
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
private fun MetricDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(34.dp)
            .background(Graphite.line),
    )
}

@Composable
private fun MetricCell(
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
private fun ResultSection(progress: IntervalShootingProgress) {
    val completed = progress.phase == IntervalShootingPhase.COMPLETED
    val shape = RoundedCornerShape(22.dp)
    val icon: ImageVector = if (completed) Icons.Filled.CheckCircle else Icons.Filled.Stop
    val accent = if (completed) Graphite.ok else Graphite.muted
    val title = if (completed) {
        stringResource(R.string.intv_result_completed_title)
    } else {
        stringResource(R.string.intv_result_stopped_title)
    }
    val countText = if (completed) {
        val count = maxOf(progress.shotsTaken, progress.totalShots)
        stringResource(R.string.intv_result_completed_count, count)
    } else if (progress.totalShots > 0) {
        stringResource(
            R.string.intv_result_stopped_count_total,
            progress.shotsTaken,
            progress.totalShots,
        )
    } else {
        stringResource(R.string.intv_result_stopped_count, progress.shotsTaken)
    }
    val subText = if (completed) {
        stringResource(R.string.intv_result_completed_sub)
    } else {
        stringResource(R.string.intv_result_stopped_sub)
    }

    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            color = Graphite.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = countText,
            color = Graphite.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subText,
            color = Graphite.muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorSection(progress: IntervalShootingProgress) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Graphite.dangerSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = Graphite.danger,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.intv_phase_error),
            color = Graphite.danger,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = progress.error ?: stringResource(R.string.intv_error_fallback),
            color = Graphite.textDim,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.intv_error_hint),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (progress.shotsTaken > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.intv_error_shots, progress.shotsTaken),
                color = Graphite.muted,
                fontSize = 10.5.sp,
                textAlign = TextAlign.Center,
            )
        }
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
private fun StopShootingButton(
    text: String,
    enabled: Boolean,
    loading: Boolean,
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
            .background(if (enabled) Graphite.danger else Graphite.surfaceHigh)
            .border(1.dp, if (enabled) Graphite.danger else Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = Graphite.muted,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Stop,
                contentDescription = null,
                tint = if (enabled) Color.White else Graphite.muted,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = if (enabled) Color.White else Graphite.muted,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
        )
    }
}
