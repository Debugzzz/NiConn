package com.niconn.tools.bracket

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 自动包围运行 / 完成 / 已停止 / 出错页。
 *
 * - 活跃态（STARTING / RUNNING / STOPPING）：展示进度、序列胶片条、原设置快照与恢复状态，
 *   只有「停止拍摄」按钮（确认后调用 stopBracket，由 VM 负责取消并恢复相机原设置）；
 * - 终态（COMPLETED / STOPPED）：展示「再拍一组」+「完成」；
 * - ERROR：展示错误条 +「完成」+「重试」。
 * - 运行期间保持屏幕常亮；返回键在活跃态弹停止确认框，终态直接 finish 回设置页。
 */
@Composable
fun BracketRunningScreen(
    viewModel: BracketViewModel,
    cameraName: String? = null,
) {
    val state by viewModel.state.collectAsState()
    val phase = state.phase
    var showStopConfirm by remember { mutableStateOf(false) }

    val handleBack: () -> Unit = {
        when (phase) {
            BracketPhase.STARTING, BracketPhase.RUNNING -> showStopConfirm = true
            // 正在恢复相机设置：不再弹确认框 / 重复取消
            BracketPhase.STOPPING -> Unit
            else -> viewModel.finish()
        }
    }
    BackHandler { handleBack() }

    // 运行中保持屏幕常亮；结束或离开时恢复进入前的原值
    val view = LocalView.current
    DisposableEffect(phase.isActive) {
        if (phase.isActive) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        } else {
            onDispose { }
        }
    }

    // 确认框打开期间若进入恢复阶段 / 自然结束 / 出错，自动收起
    LaunchedEffect(phase) {
        if (phase != BracketPhase.STARTING && phase != BracketPhase.RUNNING) {
            showStopConfirm = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        BracketRunningHero(
            state = state,
            phase = phase,
            cameraName = cameraName,
            onBack = handleBack,
        )

        Spacer(Modifier.height(12.dp))

        BracketProgressCard(
            state = state,
            phase = phase,
            modifier = Modifier.padding(horizontal = 18.dp),
        )

        Spacer(Modifier.height(10.dp))

        BracketSequenceCard(
            state = state,
            phase = phase,
            modifier = Modifier.padding(horizontal = 18.dp),
        )

        Spacer(Modifier.height(10.dp))

        BracketRestoreCard(
            state = state,
            phase = phase,
            modifier = Modifier.padding(horizontal = 18.dp),
        )

        Spacer(Modifier.height(11.dp))

        BracketFooterHint(
            state = state,
            phase = phase,
        )

        Spacer(Modifier.height(10.dp))

        BracketActions(
            state = state,
            phase = phase,
            onStop = {
                if (phase == BracketPhase.STARTING || phase == BracketPhase.RUNNING) {
                    showStopConfirm = true
                }
            },
            onAgain = { viewModel.startBracket() },
            onFinish = { viewModel.finish() },
            onRetry = { viewModel.startBracket() },
            onRetryRestore = { viewModel.retryRestore() },
        )
    }

    if (showStopConfirm && (phase == BracketPhase.STARTING || phase == BracketPhase.RUNNING)) {
        GraphiteAlert(
            title = stringResource(R.string.bracket_run_stop_confirm_title),
            onDismiss = { showStopConfirm = false },
            confirmText = stringResource(R.string.bracket_run_stop_confirm_yes),
            onConfirm = { viewModel.stopBracket() },
            dismissText = stringResource(R.string.bracket_run_stop_confirm_no),
            destructive = true,
            hasBody = true,
        ) {
            Text(
                text = stringResource(
                    R.string.bracket_run_stop_confirm_body,
                    state.shotsDone,
                    state.totalShots,
                ),
                color = Graphite.textDim,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

// =====================================================================
// Hero
// =====================================================================

@Composable
private fun BracketRunningHero(
    state: BracketUiState,
    phase: BracketPhase,
    cameraName: String?,
    onBack: () -> Unit,
) {
    val shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
    val cameraLabel = cameraName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.bracket_run_camera_fallback)
    val readout = stringResource(
        R.string.bracket_run_hero_readout,
        cameraLabel,
        BracketPlan.typeToken(state.runDraft.type),
        BracketPlan.summaryText(state.runDraft),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(shape)
            .background(Color(0xFF0B0E13)),
    ) {
        BracketHeroArt(Modifier.matchParentSize())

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
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(Color(0x94080D15))
                    .border(1.dp, Color.White.copy(alpha = 0.17f), CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onBack,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.bracket_run_back),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            BracketHeroPill(
                text = stringResource(phasePillLabelRes(phase)),
                dotColor = if (hasRestoreIssue(state)) Graphite.danger else phaseDotColor(phase),
                pulsing = phase.isActive,
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(phaseTitleRes(phase)),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                lineHeight = 28.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = readout,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.1.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BracketHeroPill(
    text: String,
    dotColor: Color,
    pulsing: Boolean,
) {
    val shape = RoundedCornerShape(50)
    val transition = rememberInfiniteTransition(label = "bracketHeroPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = if (pulsing) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bracketHeroPulseAlpha",
    )
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Color(0x94080C13))
            .border(1.dp, Color.White.copy(alpha = 0.17f), shape)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = dotColor.alpha * (if (pulsing) pulseAlpha else 1f))),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
        )
    }
}

private fun phaseTitleRes(phase: BracketPhase): Int = when (phase) {
    BracketPhase.STARTING -> R.string.bracket_run_title_starting
    BracketPhase.RUNNING -> R.string.bracket_run_title_running
    BracketPhase.STOPPING -> R.string.bracket_run_title_stopping
    BracketPhase.COMPLETED -> R.string.bracket_run_title_completed
    BracketPhase.STOPPED, BracketPhase.IDLE -> R.string.bracket_run_title_stopped
    BracketPhase.ERROR -> R.string.bracket_run_title_error
}

private fun phasePillLabelRes(phase: BracketPhase): Int = when (phase) {
    BracketPhase.STARTING -> R.string.bracket_run_pill_starting
    BracketPhase.RUNNING -> R.string.bracket_run_pill_running
    BracketPhase.STOPPING -> R.string.bracket_run_pill_stopping
    BracketPhase.COMPLETED -> R.string.bracket_run_pill_completed
    BracketPhase.STOPPED, BracketPhase.IDLE -> R.string.bracket_run_pill_stopped
    BracketPhase.ERROR -> R.string.bracket_run_pill_error
}

@Composable
private fun phaseDotColor(phase: BracketPhase): Color = when (phase) {
    BracketPhase.STARTING, BracketPhase.RUNNING, BracketPhase.STOPPING -> Graphite.accent
    BracketPhase.COMPLETED -> Graphite.ok
    BracketPhase.STOPPED, BracketPhase.IDLE -> Graphite.muted
    BracketPhase.ERROR -> Graphite.danger
}

// =====================================================================
// 进度卡
// =====================================================================

@Composable
private fun BracketProgressCard(
    state: BracketUiState,
    phase: BracketPhase,
    modifier: Modifier = Modifier,
) {
    val totalShots = state.totalShots.coerceAtLeast(0)
    val completed = phase == BracketPhase.COMPLETED
    val doneRaw = state.shotsDone.coerceIn(0, totalShots.coerceAtLeast(0))
    val shownDone = if (completed) totalShots else doneRaw
    val fraction = when {
        completed -> 1f
        totalShots > 0 -> shownDone.toFloat() / totalShots.toFloat()
        else -> 0f
    }.coerceIn(0f, 1f)

    val restoreIssue = hasRestoreIssue(state)
    // 活跃态每 250ms 刷新墙钟用于真实耗时 / 剩余 / 预计结束；离开活跃态后停止刷新
    val active = phase.isActive
    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = active) {
        if (active) {
            while (true) {
                value = System.currentTimeMillis()
                delay(250L)
            }
        } else {
            value = System.currentTimeMillis()
        }
    }
    val ringColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.COMPLETED -> Graphite.ok
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE || phase == BracketPhase.ERROR ->
            Graphite.muted
        else -> Graphite.accent
    }
    val barColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.COMPLETED -> Graphite.ok
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE -> Graphite.muted
        phase == BracketPhase.ERROR -> Graphite.danger
        else -> Graphite.accent
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(450, easing = Motion.easeOut),
        label = "bracketProgressFill",
    )

    val title = when (phase) {
        BracketPhase.COMPLETED -> stringResource(R.string.bracket_run_progress_title_completed)
        BracketPhase.STOPPED, BracketPhase.IDLE -> stringResource(
            R.string.bracket_run_progress_title_stopped,
            shownDone,
            totalShots,
        )
        BracketPhase.ERROR -> stringResource(
            R.string.bracket_run_progress_title_error,
            shownDone,
            totalShots,
        )
        else -> {
            val current = if (totalShots > 0) minOf(shownDone + 1, totalShots) else 0
            stringResource(R.string.bracket_run_progress_title_active, current, totalShots)
        }
    }

    val restoreFailedText = stringResource(R.string.bracket_run_progress_sub_restore_failed)
    val subText = when (phase) {
        BracketPhase.STARTING -> stringResource(R.string.bracket_run_progress_sub_starting)
        BracketPhase.RUNNING -> {
            val label = state.sequence.getOrNull(state.shotsDone)?.label
            if (label.isNullOrBlank()) {
                stringResource(R.string.bracket_run_progress_sub_running_fallback)
            } else {
                stringResource(R.string.bracket_run_progress_sub_running, label)
            }
        }
        BracketPhase.STOPPING -> stringResource(R.string.bracket_run_progress_sub_stopping)
        BracketPhase.COMPLETED -> if (restoreIssue) {
            restoreFailedText
        } else {
            stringResource(
                R.string.bracket_run_progress_sub_completed,
                BracketPlan.summaryText(state.runDraft),
            )
        }
        BracketPhase.STOPPED, BracketPhase.IDLE -> if (restoreIssue) {
            restoreFailedText
        } else {
            stringResource(R.string.bracket_run_progress_sub_stopped)
        }
        BracketPhase.ERROR -> if (restoreIssue) {
            restoreFailedText
        } else {
            state.error?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.bracket_run_error_fallback)
        }
    }
    val subColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.STARTING ||
            phase == BracketPhase.RUNNING ||
            phase == BracketPhase.STOPPING -> Graphite.accentText
        phase == BracketPhase.COMPLETED -> Graphite.ok
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE -> Graphite.muted
        else -> Graphite.danger
    }

    val elapsedMs = elapsedMillis(state, phase, nowMs)
    val remainingMs: Long? = if (phase == BracketPhase.RUNNING && state.shotsDone > 0) {
        val remainingShots = (totalShots - state.shotsDone).coerceAtLeast(0)
        elapsedMs / state.shotsDone.toLong() * remainingShots.toLong()
    } else {
        null
    }
    val startClock = formatClockTime(state.startedAtWallMs)
    val finishClock = formatClockTime(state.finishedAtWallMs)
    val endClock = if (
        phase == BracketPhase.RUNNING &&
        remainingMs != null &&
        state.startedAtWallMs > 0L
    ) {
        formatClockTime(state.startedAtWallMs + elapsedMs + remainingMs)
    } else {
        null
    }
    val rightTime = when (phase) {
        BracketPhase.COMPLETED -> stringResource(R.string.bracket_run_time_completed, finishClock)
        BracketPhase.STOPPED, BracketPhase.ERROR, BracketPhase.IDLE -> stringResource(
            R.string.bracket_run_time_stopped,
            finishClock,
        )
        BracketPhase.RUNNING -> stringResource(
            R.string.bracket_run_time_estimated_end,
            endClock ?: "--:--:--",
        )
        BracketPhase.STARTING, BracketPhase.STOPPING -> ""
    }

    val placeholderDuration = stringResource(R.string.bracket_run_metric_placeholder)
    val remainingText = when (phase) {
        BracketPhase.COMPLETED -> formatMmSs(0L)
        BracketPhase.STOPPED, BracketPhase.ERROR, BracketPhase.IDLE ->
            stringResource(R.string.bracket_run_metric_dash)
        BracketPhase.RUNNING -> if (remainingMs != null) {
            formatMmSs(remainingMs)
        } else {
            placeholderDuration
        }
        BracketPhase.STARTING, BracketPhase.STOPPING -> placeholderDuration
    }
    val takenText = stringResource(R.string.bracket_run_metric_taken_value, shownDone, totalShots)
    val takenColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.COMPLETED -> Graphite.ok
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE -> Graphite.textDim
        phase == BracketPhase.ERROR -> Graphite.danger
        else -> Graphite.accentText
    }

    val cardShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .then(modifier)
            .fillMaxWidth()
            .clip(cardShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, cardShape)
            .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BracketProgressRing(
                fraction = animatedFraction,
                color = ringColor,
                value = stringResource(
                    R.string.bracket_run_metric_taken_value,
                    shownDone,
                    totalShots,
                ),
                caption = stringResource(
                    if (completed) {
                        R.string.bracket_run_ring_caption_done
                    } else {
                        R.string.bracket_run_ring_caption_taken
                    },
                ),
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Graphite.text,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.1).sp,
                    lineHeight = 21.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subText,
                    color = subColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.1.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                BracketProgressBar(
                    fraction = animatedFraction,
                    color = barColor,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.bracket_run_time_started, startClock),
                        color = Graphite.muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 12.sp,
                        maxLines = 1,
                    )
                    Text(
                        text = rightTime,
                        color = Graphite.muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Graphite.line),
        )
        Spacer(Modifier.height(11.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BracketMetricCell(
                label = stringResource(R.string.bracket_run_metric_elapsed),
                value = formatMmSs(elapsedMs),
                valueColor = Graphite.text,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(Graphite.line),
            )
            BracketMetricCell(
                label = stringResource(R.string.bracket_run_metric_remaining),
                value = remainingText,
                valueColor = Graphite.text,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(Graphite.line),
            )
            BracketMetricCell(
                label = stringResource(R.string.bracket_run_metric_taken),
                value = takenText,
                valueColor = takenColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BracketProgressRing(
    fraction: Float,
    color: Color,
    value: String,
    caption: String,
) {
    val track = Graphite.surfaceHigh
    Box(
        Modifier.size(92.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 6.5.dp.toPx()
            val radius = 38.5.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = track,
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0.01f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value,
                color = Graphite.text,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-0.6).sp,
                lineHeight = 23.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = caption,
                color = Graphite.muted,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                lineHeight = 11.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BracketProgressBar(
    fraction: Float,
    color: Color,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(50))
            .background(Graphite.surfaceHigh),
    ) {
        if (clamped > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(clamped)
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun BracketMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            lineHeight = 20.sp,
            maxLines = 1,
        )
    }
}

// =====================================================================
// 序列胶片条卡
// =====================================================================

@Composable
private fun BracketSequenceCard(
    state: BracketUiState,
    phase: BracketPhase,
    modifier: Modifier = Modifier,
) {
    val draft = state.runDraft
    val titleRes = when (draft.type) {
        BracketType.AE -> R.string.bracket_run_seq_title_ae
        BracketType.WB -> R.string.bracket_run_seq_title_wb
        BracketType.ADL -> R.string.bracket_run_seq_title_adl
    }
    val orderText = when (draft.type) {
        BracketType.AE -> stringResource(
            R.string.bracket_run_seq_order_ae,
            BracketPlan.aeOrderLabel(draft.aeOrder),
        )
        BracketType.WB -> stringResource(
            R.string.bracket_run_seq_order_wb,
            draft.wbStep.toString(),
        )
        BracketType.ADL -> stringResource(R.string.bracket_run_seq_order_adl)
    }
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .then(modifier)
            .fillMaxWidth()
            .clip(cardShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, cardShape)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 11.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(titleRes),
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.05.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = orderText,
                color = Graphite.muted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
            )
        }

        Spacer(Modifier.height(9.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.sequence.forEachIndexed { index, item ->
                val isDone = when (phase) {
                    BracketPhase.COMPLETED -> true
                    else -> index < state.shotsDone
                }
                val isCurrent = phase == BracketPhase.RUNNING && index == state.shotsDone
                val isPending = !isDone && !isCurrent
                BracketFilmItem(
                    item = item,
                    index = index,
                    isDone = isDone,
                    isCurrent = isCurrent,
                    isPending = isPending,
                    phase = phase,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(9.dp))

        BracketSequenceHint(state = state, phase = phase)
    }
}

@Composable
private fun BracketFilmItem(
    item: BracketSequenceItem,
    index: Int,
    isDone: Boolean,
    isCurrent: Boolean,
    isPending: Boolean,
    phase: BracketPhase,
    modifier: Modifier = Modifier,
) {
    val frameShape = RoundedCornerShape(12.dp)
    val accent = Graphite.accent
    val accentSoft = Graphite.accentSoft
    val accentLine = Graphite.accentLine
    val line = Graphite.line
    val stoppedTone = phase == BracketPhase.STOPPED ||
        phase == BracketPhase.ERROR ||
        phase == BracketPhase.IDLE
    val borderColor = when {
        isCurrent -> accent
        isDone && !stoppedTone -> accentLine.copy(alpha = 0.55f)
        else -> line
    }
    val borderWidth = if (isCurrent) 1.5.dp else 1.dp
    val currentGlow = if (isCurrent) {
        Modifier.drawBehind {
            val inset = 2.dp.toPx()
            drawRoundRect(
                color = accentSoft,
                topLeft = Offset(-inset, -inset),
                size = Size(size.width + inset * 2f, size.height + inset * 2f),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
            )
        }
    } else {
        Modifier
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .then(currentGlow)
                .clip(frameShape)
                .background(Color(0xFF0B0E16))
                .border(borderWidth, borderColor, frameShape),
        ) {
            BracketFilmArt(
                item = item,
                modifier = Modifier.matchParentSize(),
            )
            if (isPending) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color(0xFF080A0F).copy(alpha = 0.46f)),
                )
            }
            // 左上序号
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(Color(0x9E07090D)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (index + 1).toString(),
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 8.sp,
                    maxLines = 1,
                )
            }
            // 右上完成勾
            if (isDone) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (stoppedTone) Graphite.muted else accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (stoppedTone) Graphite.surface else Graphite.accentInk,
                        modifier = Modifier.size(9.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.label,
            color = when {
                isCurrent -> Graphite.accentText
                isDone -> Graphite.textDim
                else -> Graphite.muted
            },
            fontSize = 9.sp,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = (-0.1).sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BracketSequenceHint(
    state: BracketUiState,
    phase: BracketPhase,
) {
    val restoreIssue = hasRestoreIssue(state)
    val totalShots = state.totalShots.coerceAtLeast(0)
    val shotsDone = state.shotsDone.coerceAtLeast(0)
    val sequence = state.sequence
    val hintText = when (phase) {
        BracketPhase.STARTING -> stringResource(R.string.bracket_run_seq_hint_starting)
        BracketPhase.RUNNING -> {
            val nextLabel = sequence.getOrNull(shotsDone + 1)?.label
            if (!nextLabel.isNullOrBlank()) {
                stringResource(R.string.bracket_run_seq_hint_next, nextLabel)
            } else {
                stringResource(R.string.bracket_run_seq_hint_last)
            }
        }
        BracketPhase.STOPPING -> stringResource(R.string.bracket_run_seq_hint_stopping)
        BracketPhase.COMPLETED -> if (restoreIssue) {
            stringResource(R.string.bracket_run_seq_hint_restore_failed)
        } else {
            stringResource(R.string.bracket_run_seq_hint_completed, totalShots)
        }
        BracketPhase.STOPPED, BracketPhase.IDLE -> if (restoreIssue) {
            stringResource(R.string.bracket_run_seq_hint_restore_failed)
        } else {
            stringResource(R.string.bracket_run_seq_hint_stopped, shotsDone)
        }
        BracketPhase.ERROR -> if (restoreIssue) {
            stringResource(R.string.bracket_run_seq_hint_restore_failed)
        } else {
            state.error?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.bracket_run_error_fallback)
        }
    }
    val dotColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.COMPLETED -> Graphite.ok
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE -> Graphite.muted
        phase == BracketPhase.ERROR -> Graphite.danger
        else -> Graphite.accent
    }
    val hintColor = if (restoreIssue) Graphite.danger else Graphite.muted
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BracketStatusDot(color = dotColor)
        Spacer(Modifier.width(6.dp))
        Text(
            text = hintText,
            color = hintColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BracketStatusDot(color: Color) {
    Box(
        Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}

// =====================================================================
// 原设置快照 / 恢复卡
// =====================================================================

private data class RestoreStyle(
    val title: String,
    val sub: String,
    val pill: String,
    val icon: ImageVector,
    val iconBg: Color,
    val iconTint: Color,
    val pillBg: Color,
    val pillTint: Color,
)

@Composable
private fun BracketRestoreCard(
    state: BracketUiState,
    phase: BracketPhase,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val restoreIssue = hasRestoreIssue(state)
    val activeLike = phase.isActive || phase == BracketPhase.IDLE
    val ok = Graphite.ok
    val danger = Graphite.danger

    val style = when {
        activeLike -> RestoreStyle(
            title = stringResource(R.string.bracket_run_restore_title_active),
            sub = stringResource(
                R.string.bracket_run_restore_sub_original,
                BracketPlan.onOffLabel(state.originalEnabled),
                BracketPlan.onOffLabel(state.hdrOn),
                BracketPlan.evStepLabel(state.exposureEvStepRaw),
            ),
            pill = stringResource(
                if (state.snapshotTaken) {
                    R.string.bracket_run_restore_pill_snapshot
                } else {
                    R.string.bracket_run_restore_pill_preparing
                },
            ),
            icon = Icons.Outlined.Description,
            iconBg = Graphite.accentSoft,
            iconTint = Graphite.accentText,
            pillBg = Graphite.accentSoft,
            pillTint = Graphite.accentText,
        )
        restoreIssue -> RestoreStyle(
            title = stringResource(R.string.bracket_run_restore_title_failed),
            sub = stringResource(R.string.bracket_run_restore_sub_failed),
            pill = stringResource(R.string.bracket_run_restore_pill_check),
            icon = Icons.Filled.ErrorOutline,
            iconBg = Graphite.dangerSoft,
            iconTint = danger,
            pillBg = Graphite.dangerSoft,
            pillTint = danger,
        )
        phase == BracketPhase.ERROR -> {
            if (state.snapshotTaken) {
                // ERROR 但恢复成功：中性灰展示已恢复，不使用成功绿色
                RestoreStyle(
                    title = stringResource(R.string.bracket_run_restore_title_restored),
                    sub = stringResource(
                        R.string.bracket_run_restore_sub_restored,
                        BracketPlan.onOffLabel(state.originalEnabled),
                        BracketPlan.onOffLabel(state.hdrOn),
                        BracketPlan.evStepLabel(state.exposureEvStepRaw),
                    ),
                    pill = stringResource(R.string.bracket_run_restore_pill_restored),
                    icon = Icons.Filled.Check,
                    iconBg = Graphite.surfaceHigh,
                    iconTint = Graphite.textDim,
                    pillBg = Graphite.surfaceHigh,
                    pillTint = Graphite.textDim,
                )
            } else {
                // ERROR 且未触碰相机设置：中性「未修改相机设置」，不误报恢复失败
                RestoreStyle(
                    title = stringResource(R.string.bracket_run_restore_title_untouched),
                    sub = stringResource(R.string.bracket_run_restore_sub_untouched),
                    pill = stringResource(R.string.bracket_run_restore_pill_untouched),
                    icon = Icons.Outlined.Description,
                    iconBg = Graphite.surfaceHigh,
                    iconTint = Graphite.textDim,
                    pillBg = Graphite.surfaceHigh,
                    pillTint = Graphite.textDim,
                )
            }
        }
        else -> {
            val stoppedTone = phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE
            val toneBg = if (stoppedTone) Graphite.surfaceHigh else ok.copy(alpha = 0.14f)
            val toneFg = if (stoppedTone) Graphite.textDim else ok
            RestoreStyle(
                title = stringResource(R.string.bracket_run_restore_title_restored),
                sub = stringResource(
                    R.string.bracket_run_restore_sub_restored,
                    BracketPlan.onOffLabel(state.originalEnabled),
                    BracketPlan.onOffLabel(state.hdrOn),
                    BracketPlan.evStepLabel(state.exposureEvStepRaw),
                ),
                pill = stringResource(R.string.bracket_run_restore_pill_restored),
                icon = Icons.Filled.Check,
                iconBg = toneBg,
                iconTint = toneFg,
                pillBg = toneBg,
                pillTint = toneFg,
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(style.iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = style.iconTint,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = style.title,
                color = Graphite.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.05.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = style.sub,
                color = Graphite.muted,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.1.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(style.pillBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style.pill,
                color = style.pillTint,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                lineHeight = 11.sp,
                maxLines = 1,
            )
        }
    }
}

// =====================================================================
// 脚注
// =====================================================================

@Composable
private fun BracketFooterHint(
    state: BracketUiState,
    phase: BracketPhase,
) {
    val restoreIssue = hasRestoreIssue(state)
    val text = when {
        restoreIssue && phase == BracketPhase.COMPLETED ->
            stringResource(R.string.bracket_run_foot_completed_restore_failed)
        restoreIssue ->
            stringResource(R.string.bracket_run_foot_error_restore_failed)
        phase == BracketPhase.STARTING ||
            phase == BracketPhase.RUNNING ||
            phase == BracketPhase.STOPPING ->
            stringResource(R.string.bracket_run_foot_active)
        phase == BracketPhase.COMPLETED -> stringResource(R.string.bracket_run_foot_completed)
        phase == BracketPhase.STOPPED || phase == BracketPhase.IDLE ->
            stringResource(R.string.bracket_run_foot_stopped)
        else -> stringResource(R.string.bracket_run_foot_error)
    }
    val dotColor = when {
        restoreIssue -> Graphite.danger
        phase == BracketPhase.COMPLETED ||
            phase == BracketPhase.STARTING ||
            phase == BracketPhase.RUNNING ||
            phase == BracketPhase.STOPPING -> Graphite.ok
        else -> Graphite.muted
    }
    val textColor = if (restoreIssue) Graphite.danger else Graphite.muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BracketStatusDot(color = dotColor)
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

// =====================================================================
// 底部操作区
// =====================================================================

@Composable
private fun BracketActions(
    state: BracketUiState,
    phase: BracketPhase,
    onStop: () -> Unit,
    onAgain: () -> Unit,
    onFinish: () -> Unit,
    onRetry: () -> Unit,
    onRetryRestore: () -> Unit,
) {
    val restoreIssue = hasRestoreIssue(state)
    val canStart = state.canStart
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
    ) {
        when (phase) {
            BracketPhase.STARTING,
            BracketPhase.RUNNING,
            -> DangerActionButton(
                text = stringResource(R.string.bracket_run_stop),
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            )

            BracketPhase.STOPPING -> RestoringActionStatus(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            )

            BracketPhase.COMPLETED,
            BracketPhase.STOPPED,
            BracketPhase.IDLE,
            -> {
                if (restoreIssue) {
                    RestoreFailedActions(
                        onExit = onFinish,
                        onRetryRestore = onRetryRestore,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SecondaryActionButton(
                            text = stringResource(R.string.bracket_run_shoot_again),
                            onClick = onAgain,
                            enabled = canStart,
                            modifier = Modifier
                                .width(118.dp)
                                .height(56.dp),
                        )
                        AccentActionButton(
                            text = stringResource(R.string.bracket_run_done),
                            icon = Icons.Filled.Check,
                            onClick = onFinish,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                        )
                    }
                    if (!canStart) {
                        BracketBlockedHint(
                            reason = state.blockReason,
                            exposureModeRaw = state.exposureModeRaw,
                        )
                    }
                }
            }

            BracketPhase.ERROR -> {
                val errorMessage = state.error?.takeIf { it.isNotBlank() }
                val restoreMessage = when {
                    restoreIssue && state.restoreFailed ->
                        stringResource(R.string.bracket_run_error_restore_failed)
                    restoreIssue -> state.restoreError?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.bracket_run_error_restore_failed)
                    else -> null
                }
                val messages = listOfNotNull(errorMessage, restoreMessage)
                    .distinct()
                    .ifEmpty { listOf(stringResource(R.string.bracket_run_error_fallback)) }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Graphite.dangerSoft)
                        .border(
                            width = 1.dp,
                            color = Graphite.danger.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    messages.forEachIndexed { i, message ->
                        if (i > 0) Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            if (i == 0) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = Graphite.danger,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Spacer(Modifier.width(24.dp))
                            }
                            Text(
                                text = message,
                                color = Graphite.danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 17.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (restoreIssue) {
                    RestoreFailedActions(
                        onExit = onFinish,
                        onRetryRestore = onRetryRestore,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SecondaryActionButton(
                            text = stringResource(R.string.bracket_run_done),
                            onClick = onFinish,
                            modifier = Modifier
                                .width(118.dp)
                                .height(56.dp),
                        )
                        AccentActionButton(
                            text = stringResource(R.string.bracket_run_retry),
                            icon = Icons.Filled.Refresh,
                            onClick = onRetry,
                            enabled = canStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                        )
                    }
                    if (!canStart) {
                        BracketBlockedHint(
                            reason = state.blockReason,
                            exposureModeRaw = state.exposureModeRaw,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreFailedActions(
    onExit: () -> Unit,
    onRetryRestore: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryActionButton(
            text = stringResource(R.string.bracket_run_exit_anyway),
            onClick = onExit,
            modifier = Modifier
                .width(118.dp)
                .height(56.dp),
        )
        AccentActionButton(
            text = stringResource(R.string.bracket_run_retry_restore),
            icon = Icons.Filled.Refresh,
            onClick = onRetryRestore,
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
        )
    }
}

@Composable
private fun BracketBlockedHint(
    reason: BracketBlockReason?,
    exposureModeRaw: Long?,
    modifier: Modifier = Modifier,
) {
    val text = when (reason) {
        BracketBlockReason.DISCONNECTED ->
            stringResource(R.string.bracket_guard_disconnected_title)
        BracketBlockReason.READING ->
            stringResource(R.string.bracket_guard_reading_title)
        BracketBlockReason.MODE -> stringResource(
            R.string.bracket_guard_mode_title,
            BracketPlan.modeBadge(exposureModeRaw),
        )
        BracketBlockReason.HDR ->
            stringResource(R.string.bracket_guard_hdr_title)
        null -> return
    }
    Text(
        text = text,
        color = Graphite.muted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 14.sp,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    )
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
    val danger = Graphite.danger
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Graphite.dangerSoft)
            .border(1.dp, danger.copy(alpha = 0.45f), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Stop,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = danger,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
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
    val container = if (enabled) Graphite.accent else Graphite.surfaceHigh
    val content = if (enabled) Graphite.accentInk else Graphite.muted
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(container)
            .then(
                if (enabled) Modifier else Modifier.border(1.dp, Graphite.line, shape),
            )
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
            tint = content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = content,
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
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    val container = if (enabled) Graphite.surface else Graphite.surfaceHigh
    val content = if (enabled) Graphite.accentText else Graphite.muted
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(container)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = content,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RestoringActionStatus(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                color = Graphite.muted,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.bracket_run_restoring_action),
                color = Graphite.muted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

// =====================================================================
// 辅助
// =====================================================================

private fun hasRestoreIssue(state: BracketUiState): Boolean =
    state.restoreFailed || !state.restoreError.isNullOrBlank()

/** 真实墙钟已用时长；终态优先用 finishedAtWallMs - startedAtWallMs，缺失时退化为 nowMs。 */
private fun elapsedMillis(state: BracketUiState, phase: BracketPhase, nowMs: Long): Long {
    val started = state.startedAtWallMs
    if (started <= 0L) return 0L
    return when (phase) {
        BracketPhase.STARTING, BracketPhase.RUNNING, BracketPhase.STOPPING ->
            (nowMs - started).coerceAtLeast(0L)
        BracketPhase.COMPLETED, BracketPhase.STOPPED, BracketPhase.ERROR, BracketPhase.IDLE -> {
            val finished = state.finishedAtWallMs
            if (finished >= started) {
                finished - started
            } else {
                (nowMs - started).coerceAtLeast(0L)
            }
        }
    }
}

private fun formatClockTime(wallMs: Long): String =
    if (wallMs <= 0L) {
        "--:--:--"
    } else {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(wallMs))
    }

private fun formatMmSs(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%02d:%02d", totalSeconds / 60L, totalSeconds % 60L)
}
