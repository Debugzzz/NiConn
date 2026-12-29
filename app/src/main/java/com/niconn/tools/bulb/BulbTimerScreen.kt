package com.niconn.tools.bulb

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteEmptyHint
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphitePrimaryButton
import com.niconn.app.GraphiteSecondaryButton
import com.niconn.app.GraphiteSwitch
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 实用功能 · B 门 / 长曝光计时页。
 *
 * - 纯计时：无需相机即可倒计时，完成播放提示音并记录；
 * - 相机 B 门控制：开启后由 App 切换 M 档 + Bulb、触发曝光并在结束时 Terminate + 恢复原设置；
 * - 进入页面启动相机属性轮询，离开时停止轮询并在后台安全收尾任何进行中的 B 门曝光；
 * - 计时运行期间保持屏幕常亮，结束或退出时恢复原值。
 */
@Composable
fun BulbTimerScreen(
    viewModel: BulbTimerViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val view = LocalView.current
    val active = state.phase.isActive

    BackHandler(onBack = onBack)

    DisposableEffect(viewModel) {
        viewModel.start()
        onDispose { viewModel.stop() }
    }

    // 运行中保持常亮；结束或离开时恢复进入前的原值
    DisposableEffect(active) {
        if (active) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        } else {
            onDispose { }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        // ===== 顶部栏 =====
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GraphiteIconButton(
                icon = Icons.Filled.ChevronLeft,
                contentDescription = stringResource(R.string.bulb_back),
                onClick = onBack,
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bulb_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.bulb_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            CameraStatusPill(connected = state.connected)
        }

        // ===== 相机数据卡 =====
        CameraDataCard(
            state = state,
            onSync = { viewModel.syncFromCamera() },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 主计时圆环 =====
        GraphiteCard(
            Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TimerRing(state = state, diameter = 236.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(
                        if (state.remoteControl && state.phase == BulbTimerPhase.RUNNING) {
                            R.string.bulb_phase_bulb_desc
                        } else {
                            R.string.bulb_timer_hint
                        },
                    ),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // ===== 时长设置卡 =====
        DurationCard(
            state = state,
            onPreset = { seconds -> viewModel.setTargetSeconds(seconds) },
            onAdjust = { delta -> viewModel.addTargetSeconds(delta) },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 主操作按钮 =====
        Column(
            Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp),
        ) {
            when (state.phase) {
                BulbTimerPhase.IDLE -> GraphitePrimaryButton(
                    text = stringResource(R.string.bulb_start),
                    onClick = { viewModel.startTimer() },
                    icon = Icons.Filled.PlayArrow,
                )
                BulbTimerPhase.STARTING -> GraphitePrimaryButton(
                    text = stringResource(R.string.bulb_phase_arming),
                    onClick = {},
                    icon = Icons.Outlined.Timer,
                    enabled = false,
                )
                BulbTimerPhase.RUNNING -> GraphitePrimaryButton(
                    text = stringResource(R.string.bulb_stop),
                    onClick = { viewModel.stopTimer() },
                    icon = Icons.Filled.Stop,
                )
                BulbTimerPhase.STOPPING -> GraphitePrimaryButton(
                    text = stringResource(R.string.bulb_phase_stopping),
                    onClick = {},
                    icon = Icons.Outlined.Timer,
                    enabled = false,
                )
                BulbTimerPhase.COMPLETED,
                BulbTimerPhase.STOPPED,
                BulbTimerPhase.ERROR -> GraphiteSecondaryButton(
                    text = stringResource(R.string.bulb_reset),
                    onClick = { viewModel.resetTimer() },
                    icon = Icons.Filled.Refresh,
                )
            }
        }

        // ===== 错误提示（可关闭） =====
        val error = state.error
        if (error != null) {
            ErrorBanner(
                message = error,
                onDismiss = { viewModel.dismissError() },
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp)
                    .fillMaxWidth(),
            )
        }

        // ===== 相机 B 门控制卡 =====
        RemoteControlCard(
            state = state,
            onToggle = { enabled -> viewModel.setRemoteControl(enabled) },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 曝光记录卡 =====
        RecordsCard(
            records = state.records,
            onClear = { viewModel.clearRecords() },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )
    }
}

@Composable
private fun CameraStatusPill(connected: Boolean) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (connected) Graphite.ok else Graphite.muted),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(
                if (connected) R.string.bulb_camera_connected else R.string.bulb_camera_disconnected,
            ),
            color = Graphite.textDim,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionBadge(text: String) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Graphite.accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Graphite.accentText,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun SectionHeader(
    badge: String,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionBadge(badge)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun CameraDataCard(
    state: BulbTimerUiState,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GraphiteCard(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            SectionHeader(
                badge = "01",
                title = stringResource(R.string.bulb_camera_section_title),
                subtitle = stringResource(R.string.bulb_camera_section_subtitle),
                trailing = {
                    SyncChip(
                        enabled = state.connected && !state.isRunning,
                        onClick = onSync,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            if (!state.connected) {
                HintRow(
                    icon = Icons.Outlined.CameraAlt,
                    text = stringResource(R.string.bulb_camera_disconnected_hint),
                    tint = Graphite.muted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CameraValueTile(
                        label = stringResource(R.string.bulb_camera_mode),
                        value = state.modeLabel,
                        modifier = Modifier.weight(1f),
                    )
                    CameraValueTile(
                        label = stringResource(R.string.bulb_camera_shutter),
                        value = state.shutterLabel,
                        modifier = Modifier.weight(1f),
                    )
                }
                val remainingSec = state.remainingExposureSec
                if (remainingSec != null && remainingSec > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Graphite.accentSoft)
                            .border(1.dp, Graphite.accentLine, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.accent),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = stringResource(
                                R.string.bulb_camera_remaining,
                                remainingSec.toInt(),
                            ),
                            color = Graphite.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                }
                val readError = state.cameraReadError
                if (readError != null) {
                    Spacer(Modifier.height(8.dp))
                    HintRow(
                        icon = Icons.Filled.Info,
                        text = readError,
                        tint = Graphite.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraValueTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Graphite.track)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = Graphite.text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HintRow(
    icon: ImageVector,
    text: String,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Graphite.track)
            .border(1.dp, Graphite.line, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Graphite.textDim,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun SyncChip(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Graphite.surfaceHigh)
            .border(1.dp, Graphite.line, shape)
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
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            tint = if (enabled) Graphite.accentText else Graphite.muted,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.bulb_camera_sync),
            color = if (enabled) Graphite.text else Graphite.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun TimerRing(
    state: BulbTimerUiState,
    diameter: Dp,
) {
    val phase = state.phase
    val active = phase == BulbTimerPhase.STARTING ||
        phase == BulbTimerPhase.RUNNING ||
        phase == BulbTimerPhase.STOPPING
    val target = state.targetMs.coerceAtLeast(1L)
    val progress = when (phase) {
        BulbTimerPhase.IDLE -> 1f
        BulbTimerPhase.STARTING -> 1f
        BulbTimerPhase.RUNNING,
        BulbTimerPhase.STOPPING,
        BulbTimerPhase.STOPPED -> (state.remainingMs.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        BulbTimerPhase.COMPLETED -> 1f
        BulbTimerPhase.ERROR -> 0f
    }
    val ringColor = when (phase) {
        BulbTimerPhase.COMPLETED -> Graphite.ok
        BulbTimerPhase.ERROR -> Graphite.danger
        BulbTimerPhase.STOPPED -> Graphite.muted
        BulbTimerPhase.IDLE -> Graphite.accent.copy(alpha = 0.55f)
        else -> Graphite.accent
    }

    val transition = rememberInfiniteTransition(label = "bulbRingPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = Motion.easeOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bulbRingPulseValue",
    )
    val pulseFactor = if (active) pulse else 1f
    val trackColor = Graphite.track

    Box(
        modifier = Modifier.size(diameter),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(diameter)) {
            val canvasSize = this.size
            val strokeWidth = 10.dp.toPx()
            val glowWidth = 16.dp.toPx()
            val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
            val radius = (canvasSize.minDimension - strokeWidth) / 2f - 2.dp.toPx()
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            drawCircle(
                color = trackColor,
                radius = radius,
                center = center,
                style = Stroke(width = strokeWidth),
            )
            val sweep = 360f * progress
            if (active) {
                drawArc(
                    color = ringColor.copy(alpha = 0.22f * pulseFactor),
                    startAngle = -90f,
                    sweepAngle = if (sweep <= 0f) 360f else sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = glowWidth, cap = StrokeCap.Round),
                )
            }
            if (sweep > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = phaseLabel(state),
                color = when (phase) {
                    BulbTimerPhase.COMPLETED -> Graphite.ok
                    BulbTimerPhase.ERROR -> Graphite.danger
                    BulbTimerPhase.RUNNING -> Graphite.accentText
                    else -> Graphite.muted
                },
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            val bigText = when (phase) {
                BulbTimerPhase.IDLE,
                BulbTimerPhase.STARTING -> BulbFormat.formatClock(state.targetMs)
                BulbTimerPhase.RUNNING -> BulbFormat.formatClock(state.remainingMs)
                BulbTimerPhase.STOPPING -> BulbFormat.formatClock(state.elapsedMs)
                BulbTimerPhase.COMPLETED,
                BulbTimerPhase.STOPPED,
                BulbTimerPhase.ERROR -> BulbFormat.formatClock(state.elapsedMs)
            }
            Text(
                text = bigText,
                color = when (phase) {
                    BulbTimerPhase.COMPLETED -> Graphite.ok
                    BulbTimerPhase.ERROR -> Graphite.danger
                    BulbTimerPhase.STOPPED -> Graphite.textDim
                    else -> Graphite.text
                },
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-1).sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(5.dp))
            val subText = when (phase) {
                BulbTimerPhase.IDLE -> stringResource(R.string.bulb_target_caption)
                BulbTimerPhase.STARTING -> stringResource(R.string.bulb_phase_arming)
                BulbTimerPhase.RUNNING -> stringResource(
                    R.string.bulb_elapsed_prefix,
                    BulbFormat.formatClock(state.elapsedMs),
                )
                BulbTimerPhase.STOPPING -> stringResource(R.string.bulb_phase_stopping)
                BulbTimerPhase.COMPLETED,
                BulbTimerPhase.STOPPED -> stringResource(
                    R.string.bulb_exposed_prefix,
                    BulbFormat.formatClock(state.elapsedMs),
                )
                BulbTimerPhase.ERROR -> if (state.elapsedMs > 0L) {
                    stringResource(
                        R.string.bulb_exposed_prefix,
                        BulbFormat.formatClock(state.elapsedMs),
                    )
                } else {
                    stringResource(R.string.bulb_phase_error)
                }
            }
            Text(
                text = subText,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun phaseLabel(state: BulbTimerUiState): String = when (state.phase) {
    BulbTimerPhase.IDLE -> stringResource(R.string.bulb_phase_idle)
    BulbTimerPhase.STARTING -> stringResource(R.string.bulb_phase_arming)
    BulbTimerPhase.RUNNING -> stringResource(
        if (state.remoteControl) R.string.bulb_phase_bulb else R.string.bulb_phase_timing,
    )
    BulbTimerPhase.STOPPING -> stringResource(R.string.bulb_phase_stopping)
    BulbTimerPhase.COMPLETED -> stringResource(R.string.bulb_phase_completed)
    BulbTimerPhase.STOPPED -> stringResource(R.string.bulb_phase_stopped)
    BulbTimerPhase.ERROR -> stringResource(R.string.bulb_phase_error)
}

@Composable
private fun DurationCard(
    state: BulbTimerUiState,
    onPreset: (Long) -> Unit,
    onAdjust: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editable = !state.isRunning
    val targetSec = (state.targetMs / 1000L).coerceAtLeast(BulbFormat.MIN_TARGET_SECONDS)
    GraphiteCard(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            SectionHeader(
                badge = "02",
                title = stringResource(R.string.bulb_target_section_title),
                subtitle = stringResource(R.string.bulb_target_section_subtitle),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BulbFormat.PRESET_SECONDS.forEach { seconds ->
                    PresetChip(
                        label = BulbFormat.presetLabel(seconds),
                        selected = targetSec == seconds,
                        enabled = editable,
                        onClick = { onPreset(seconds) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdjustButton(
                    label = stringResource(R.string.bulb_adjust_minus_5),
                    enabled = editable && targetSec > BulbFormat.MIN_TARGET_SECONDS,
                    onClick = { onAdjust(-5L) },
                    modifier = Modifier.weight(1f),
                )
                AdjustButton(
                    label = stringResource(R.string.bulb_adjust_minus_1),
                    enabled = editable && targetSec > BulbFormat.MIN_TARGET_SECONDS,
                    onClick = { onAdjust(-1L) },
                    modifier = Modifier.weight(1f),
                )
                Column(
                    modifier = Modifier.weight(1.1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.bulb_target_caption),
                        color = Graphite.muted,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = BulbFormat.presetLabel(targetSec),
                        color = Graphite.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                AdjustButton(
                    label = stringResource(R.string.bulb_adjust_plus_1),
                    enabled = editable && targetSec < BulbFormat.MAX_TARGET_SECONDS,
                    onClick = { onAdjust(1L) },
                    modifier = Modifier.weight(1f),
                )
                AdjustButton(
                    label = stringResource(R.string.bulb_adjust_plus_5),
                    enabled = editable && targetSec < BulbFormat.MAX_TARGET_SECONDS,
                    onClick = { onAdjust(5L) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    val background = when {
        !enabled -> Graphite.surfaceHigh
        selected -> Graphite.accent
        else -> Graphite.track
    }
    val borderColor = if (selected) Graphite.accent else Graphite.line
    val textColor = when {
        !enabled -> Graphite.muted
        selected -> Graphite.accentInk
        else -> Graphite.textDim
    }
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(36.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun AdjustButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(40.dp)
            .clip(shape)
            .background(Graphite.track)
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
            text = label,
            color = if (enabled) Graphite.textDim else Graphite.muted.copy(alpha = 0.55f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Graphite.dangerSoft)
            .border(1.dp, Graphite.danger.copy(alpha = 0.35f), shape)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = Graphite.danger,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = message,
            color = Graphite.danger,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(interactionSource = interaction, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.bulb_error_dismiss),
                tint = Graphite.danger,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun RemoteControlCard(
    state: BulbTimerUiState,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    GraphiteCard(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            SectionHeader(
                badge = "03",
                title = stringResource(R.string.bulb_remote_section_title),
                subtitle = stringResource(R.string.bulb_remote_section_subtitle),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bulb_remote_desc),
                        color = Graphite.textDim,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    if (!state.connected) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = stringResource(R.string.bulb_remote_disabled_hint),
                            color = Graphite.muted,
                            fontSize = 10.sp,
                        )
                    }
                }
                GraphiteSwitch(
                    checked = state.remoteControl,
                    onCheckedChange = onToggle,
                    enabled = state.connected && !state.isRunning,
                )
            }
            if (state.remoteControl && state.isRunning) {
                val statusText = when (state.phase) {
                    BulbTimerPhase.STARTING -> stringResource(R.string.bulb_remote_status_arming)
                    BulbTimerPhase.RUNNING -> stringResource(R.string.bulb_remote_status_exposing)
                    BulbTimerPhase.STOPPING -> stringResource(R.string.bulb_remote_status_stopping)
                    else -> ""
                }
                if (statusText.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Graphite.accentSoft)
                            .border(1.dp, Graphite.accentLine, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.accent),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = statusText,
                            color = Graphite.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordsCard(
    records: List<BulbRecord>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GraphiteCard(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            SectionHeader(
                badge = "04",
                title = stringResource(R.string.bulb_records_section_title),
                subtitle = stringResource(R.string.bulb_records_section_subtitle),
                trailing = if (records.isNotEmpty()) {
                    { ClearRecordsChip(onClick = onClear) }
                } else {
                    null
                },
            )
            Spacer(Modifier.height(6.dp))
            if (records.isEmpty()) {
                GraphiteEmptyHint(text = stringResource(R.string.bulb_records_empty))
            } else {
                val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
                records.take(8).forEachIndexed { index, record ->
                    if (index > 0) {
                        GraphiteDivider(Modifier.padding(vertical = 2.dp))
                    }
                    RecordRow(record = record, dateFormat = dateFormat)
                }
            }
        }
    }
}

@Composable
private fun ClearRecordsChip(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Graphite.surfaceHigh)
            .border(1.dp, Graphite.line, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.bulb_records_clear),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecordRow(
    record: BulbRecord,
    dateFormat: SimpleDateFormat,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = BulbFormat.formatExposure(record.exposureMs),
                    color = Graphite.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                RecordBadge(remote = record.remoteBulb)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${BulbFormat.modeLabel(record.modeRaw)} · ${BulbFormat.shutterLabel(record.shutterRaw)}",
                color = Graphite.textDim,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = dateFormat.format(Date(record.timestampMs)),
            color = Graphite.muted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecordBadge(remote: Boolean) {
    val shape = RoundedCornerShape(50)
    val background = if (remote) Graphite.accentSoft else Graphite.surfaceHigh
    val border = if (remote) Graphite.accentLine else Graphite.line
    val textColor = if (remote) Graphite.accentText else Graphite.muted
    Box(
        modifier = Modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(
                if (remote) R.string.bulb_record_remote else R.string.bulb_record_local,
            ),
            color = textColor,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
