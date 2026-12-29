package com.niconn.tools.level

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteIconButton
import com.niconn.app.Motion
import com.niconn.app.R
import kotlin.math.cos
import kotlin.math.sin

private const val TILT_GAUGE_RANGE = 30f

/**
 * 实用功能 · 水平仪。
 *
 * 数据来自相机水平传感器 0xD067（Roll）/ 0xD07D（Pitch）/ 0xD07E（Yaw），
 * 由 [LevelViewModel] 轮询读取；页面只负责展示，进入时启动轮询、离开时停止。
 */
@Composable
fun LevelScreen(viewModel: LevelViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()

    BackHandler(onBack = onBack)
    DisposableEffect(Unit) {
        viewModel.start()
        onDispose { viewModel.stop() }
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
                contentDescription = stringResource(R.string.level_back),
                onClick = onBack,
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.level_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.level_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            LevelConnectionPill(connected = state.connected)
        }

        when {
            !state.connected -> LevelEmptyCard(
                title = stringResource(R.string.level_disconnected_title),
                message = stringResource(R.string.level_disconnected_hint),
            )
            !state.hasAnyAngle -> LevelEmptyCard(
                title = stringResource(R.string.level_unavailable_title),
                message = stringResource(R.string.level_unavailable_hint),
            )
            else -> {
                RollHeroCard(state = state)
                PitchCard(state = state)
                YawCard(state = state)
                SensorSummaryCard(state = state)
            }
        }

        Text(
            text = stringResource(R.string.level_footer_note),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 14.dp),
        )
    }
}

@Composable
private fun LevelConnectionPill(connected: Boolean) {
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
                if (connected) R.string.level_status_connected else R.string.level_status_disconnected,
            ),
            color = Graphite.textDim,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun LevelEmptyCard(title: String, message: String) {
    val accent = Graphite.accentText
    val muted = Graphite.muted
    GraphiteCard(
        Modifier
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Graphite.track)
                    .border(1.dp, Graphite.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(32.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = minOf(size.width, size.height) / 2f - 1.dp.toPx()
                    drawCircle(
                        color = muted,
                        radius = r,
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawLine(
                        color = muted.copy(alpha = 0.7f),
                        start = Offset(c.x - r * 0.62f, c.y),
                        end = Offset(c.x + r * 0.62f, c.y),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = accent, radius = 3.5.dp.toPx(), center = c)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                color = Graphite.muted,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun RollHeroCard(state: LevelUiState) {
    val roll = state.rollDegrees
    val hasRoll = roll != null
    val badgeText = rollStatusText(state)
    val badgeColor = levelStatusColor(hasRoll, state.rollGreen)
    val placeholder = stringResource(R.string.level_value_placeholder)
    GraphiteCard(
        Modifier
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LevelCardHeader(
                title = stringResource(R.string.level_roll_label),
                subtitle = stringResource(R.string.level_roll_subtitle),
                badgeText = badgeText,
                badgeColor = badgeColor,
                showBadge = false,
            )
            Spacer(Modifier.height(6.dp))
            RollGauge(
                rollDegrees = roll,
                green = state.rollGreen,
                orientation = state.rollOrientation,
                modifier = Modifier.size(216.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = LevelAngles.formatAngle(roll, signed = true, placeholder = placeholder),
                color = badgeColor,
                fontSize = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.0).sp,
                lineHeight = 50.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            LevelStatusPill(text = badgeText, color = badgeColor)
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.level_roll_hint),
                color = Graphite.muted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PitchCard(state: LevelUiState) {
    val pitch = state.pitchDegrees
    val hasPitch = pitch != null
    val badgeText = pitchStatusText(state)
    val badgeColor = levelStatusColor(hasPitch, state.pitchGreen)
    val placeholder = stringResource(R.string.level_value_placeholder)
    GraphiteCard(
        Modifier
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            LevelCardHeader(
                title = stringResource(R.string.level_pitch_label),
                subtitle = stringResource(R.string.level_pitch_subtitle),
                badgeText = badgeText,
                badgeColor = badgeColor,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = LevelAngles.formatAngle(pitch, signed = true, placeholder = placeholder),
                color = badgeColor,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                lineHeight = 34.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            TiltGauge(
                degrees = pitch,
                green = state.pitchGreen,
                description = stringResource(R.string.level_pitch_gauge_description),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
            )
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.level_pitch_scale_down),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.level_pitch_scale_zero),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.level_pitch_scale_up),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun YawCard(state: LevelUiState) {
    val yaw = state.yawDegrees
    val hasYaw = yaw != null
    val badgeText = yawStatusText(state)
    val badgeColor = levelStatusColor(hasYaw, state.yawGreen)
    val placeholder = stringResource(R.string.level_value_placeholder)
    GraphiteCard(
        Modifier
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            LevelCardHeader(
                title = stringResource(R.string.level_yaw_label),
                subtitle = stringResource(R.string.level_yaw_subtitle),
                badgeText = badgeText,
                badgeColor = badgeColor,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = LevelAngles.formatAngle(yaw, signed = true, placeholder = placeholder),
                color = badgeColor,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                lineHeight = 34.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            TiltGauge(
                degrees = yaw,
                green = state.yawGreen,
                description = stringResource(R.string.level_yaw_gauge_description),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
            )
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.level_yaw_scale_left),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.level_yaw_scale_center),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.level_yaw_scale_right),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SensorSummaryCard(state: LevelUiState) {
    val placeholder = stringResource(R.string.level_value_placeholder)
    val rollColor = levelStatusColor(state.rollDegrees != null, state.rollGreen)
    val pitchColor = levelStatusColor(state.pitchDegrees != null, state.pitchGreen)
    val yawColor = levelStatusColor(state.yawDegrees != null, state.yawGreen)
    GraphiteCard(
        Modifier
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.level_summary_title),
                color = Graphite.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            SummaryRow(
                label = stringResource(R.string.level_summary_roll),
                value = LevelAngles.formatAngle(state.rollDegrees, signed = true, placeholder = placeholder),
                valueColor = if (state.rollDegrees != null) Graphite.text else Graphite.muted,
                status = rollSummaryStatus(state),
                statusColor = rollColor,
            )
            GraphiteDivider()
            SummaryRow(
                label = stringResource(R.string.level_summary_pitch),
                value = LevelAngles.formatAngle(state.pitchDegrees, signed = true, placeholder = placeholder),
                valueColor = if (state.pitchDegrees != null) Graphite.text else Graphite.muted,
                status = tiltSummaryStatus(state.pitchDegrees != null, state.pitchGreen),
                statusColor = pitchColor,
            )
            GraphiteDivider()
            SummaryRow(
                label = stringResource(R.string.level_summary_yaw),
                value = LevelAngles.formatAngle(state.yawDegrees, signed = true, placeholder = placeholder),
                valueColor = if (state.yawDegrees != null) Graphite.text else Graphite.muted,
                status = tiltSummaryStatus(state.yawDegrees != null, state.yawGreen),
                statusColor = yawColor,
            )
        }
    }
}

@Composable
private fun LevelCardHeader(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    showBadge: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = Graphite.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showBadge) {
            Spacer(Modifier.width(8.dp))
            LevelStatusPill(text = badgeText, color = badgeColor)
        }
    }
}

@Composable
private fun LevelStatusPill(text: String, color: Color) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: Color,
    status: String,
    statusColor: Color,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(statusColor),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = label,
            color = Graphite.textDim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 62.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = status,
            color = statusColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 56.dp),
        )
    }
}

@Composable
private fun RollGauge(
    rollDegrees: Double?,
    green: Boolean,
    orientation: CameraOrientation,
    modifier: Modifier = Modifier,
) {
    val hasValue = rollDegrees != null
    val mainColor = levelDisplayColor(hasValue, green)
    val muted = Graphite.muted
    val line = Graphite.lineStrong
    val track = Graphite.track
    val animatedRoll by animateFloatAsState(
        targetValue = rollDegrees?.toFloat() ?: 0f,
        // 仅做极短平滑，避免长动画抵消高频轮询带来的实时性。
        animationSpec = tween(40, easing = Motion.easeOut),
        label = "levelRollGauge",
    )
    val description = stringResource(R.string.level_gauge_description)
    Canvas(
        modifier = modifier.semantics { contentDescription = description },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f - 2.dp.toPx()
        // 底盘与外圈
        drawCircle(color = track.copy(alpha = 0.55f), radius = radius, center = center)
        drawCircle(
            color = line,
            radius = radius,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )
        // 360° 刻度：每 5° 一格，每 30° 加长，每 90° 为基准长刻度
        for (index in 0 until 72) {
            val degrees = index * 5f
            val isCardinal = index % 18 == 0
            val isMajor = index % 6 == 0
            val tickLength = when {
                isCardinal -> 10.dp.toPx()
                isMajor -> 7.dp.toPx()
                else -> 4.dp.toPx()
            }
            val radians = Math.toRadians(degrees.toDouble())
            val sinR = sin(radians).toFloat()
            val cosR = cos(radians).toFloat()
            val outer = Offset(center.x + sinR * radius, center.y - cosR * radius)
            val inner = Offset(
                center.x + sinR * (radius - tickLength),
                center.y - cosR * (radius - tickLength),
            )
            val tickColor = when {
                isCardinal -> line
                isMajor -> muted.copy(alpha = 0.65f)
                else -> muted.copy(alpha = 0.32f)
            }
            drawLine(
                color = tickColor,
                start = inner,
                end = outer,
                strokeWidth = if (isCardinal) 1.6.dp.toPx() else 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // 内环
        drawCircle(
            color = line.copy(alpha = 0.55f),
            radius = radius * 0.72f,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )
        // 旋转地平线
        if (hasValue) {
            rotate(degrees = animatedRoll, pivot = center) {
                val half = radius * 0.70f
                val endTick = 5.dp.toPx()
                drawLine(
                    color = mainColor,
                    start = Offset(center.x - half, center.y),
                    end = Offset(center.x + half, center.y),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = mainColor.copy(alpha = 0.75f),
                    start = Offset(center.x - half, center.y - endTick),
                    end = Offset(center.x - half, center.y + endTick),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = mainColor.copy(alpha = 0.75f),
                    start = Offset(center.x + half, center.y - endTick),
                    end = Offset(center.x + half, center.y + endTick),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                val ladder = 9.dp.toPx()
                val ladderOffset = 12.dp.toPx()
                drawLine(
                    color = mainColor.copy(alpha = 0.42f),
                    start = Offset(center.x - ladder, center.y - ladderOffset),
                    end = Offset(center.x + ladder, center.y - ladderOffset),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = mainColor.copy(alpha = 0.42f),
                    start = Offset(center.x - ladder, center.y + ladderOffset),
                    end = Offset(center.x + ladder, center.y + ladderOffset),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        } else {
            drawLine(
                color = muted.copy(alpha = 0.55f),
                start = Offset(center.x - radius * 0.52f, center.y),
                end = Offset(center.x + radius * 0.52f, center.y),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                    0f,
                ),
            )
        }
        // 固定中心准星：横拍高亮水平臂，竖拍高亮垂直臂
        val armInner = 17.dp.toPx()
        val armOuter = 34.dp.toPx()
        val horizontalHighlight = orientation == CameraOrientation.LANDSCAPE
        val horizontalColor = if (horizontalHighlight) {
            mainColor.copy(alpha = 0.85f)
        } else {
            muted.copy(alpha = 0.35f)
        }
        val verticalColor = if (!horizontalHighlight) {
            mainColor.copy(alpha = 0.85f)
        } else {
            muted.copy(alpha = 0.35f)
        }
        drawLine(
            color = horizontalColor,
            start = Offset(center.x - armOuter, center.y),
            end = Offset(center.x - armInner, center.y),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = horizontalColor,
            start = Offset(center.x + armInner, center.y),
            end = Offset(center.x + armOuter, center.y),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = verticalColor,
            start = Offset(center.x, center.y - armOuter),
            end = Offset(center.x, center.y - armInner),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = verticalColor,
            start = Offset(center.x, center.y + armInner),
            end = Offset(center.x, center.y + armOuter),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        // 中心气泡
        drawCircle(color = mainColor.copy(alpha = 0.16f), radius = 15.dp.toPx(), center = center)
        drawCircle(
            color = mainColor,
            radius = 11.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(color = mainColor, radius = 4.dp.toPx(), center = center)
    }
}

@Composable
private fun TiltGauge(
    degrees: Double?,
    green: Boolean,
    description: String,
    modifier: Modifier = Modifier,
) {
    val hasValue = degrees != null
    val mainColor = levelDisplayColor(hasValue, green)
    val muted = Graphite.muted
    val line = Graphite.lineStrong
    val ok = Graphite.ok
    val clamped = (degrees ?: 0.0).coerceIn(
        -TILT_GAUGE_RANGE.toDouble(),
        TILT_GAUGE_RANGE.toDouble(),
    ).toFloat()
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(40, easing = Motion.easeOut),
        label = "levelTiltGauge",
    )
    Canvas(
        modifier = modifier.semantics { contentDescription = description },
    ) {
        val pad = 10.dp.toPx()
        val left = pad
        val right = size.width - pad
        val usable = (right - left).coerceAtLeast(1f)
        val centerX = left + usable / 2f
        val baseY = size.height * 0.56f
        // 轨道
        drawLine(
            color = line.copy(alpha = 0.6f),
            start = Offset(left, baseY),
            end = Offset(right, baseY),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        // 中心绿色容差带（约 ±0.5°）
        val bandHalf = ((0.5f / (TILT_GAUGE_RANGE * 2f)) * usable)
            .coerceAtLeast(3.dp.toPx())
        drawRoundRect(
            color = ok.copy(alpha = if (green) 0.38f else 0.14f),
            topLeft = Offset(centerX - bandHalf, baseY - 3.dp.toPx()),
            size = Size(bandHalf * 2f, 6.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        // 刻度：每 5° 一格，每 15° 加长，0° 以主色强调
        val range = TILT_GAUGE_RANGE.toInt()
        for (deg in -range..range step 5) {
            val x = left + ((deg.toFloat() + TILT_GAUGE_RANGE) / (TILT_GAUGE_RANGE * 2f)) * usable
            val isMajor = deg % 15 == 0
            val isCenter = deg == 0
            val half = when {
                isCenter -> 9.dp.toPx()
                isMajor -> 6.dp.toPx()
                else -> 3.dp.toPx()
            }
            val tickColor = when {
                isCenter -> mainColor.copy(alpha = if (hasValue) 0.9f else 0.45f)
                isMajor -> muted.copy(alpha = 0.75f)
                else -> muted.copy(alpha = 0.4f)
            }
            drawLine(
                color = tickColor,
                start = Offset(x, baseY - half),
                end = Offset(x, baseY + half),
                strokeWidth = if (isCenter) 1.8.dp.toPx() else 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        if (hasValue) {
            val x = left + ((animated + TILT_GAUGE_RANGE) / (TILT_GAUGE_RANGE * 2f)) * usable
            // 中心到当前角度的指示条
            drawLine(
                color = mainColor.copy(alpha = 0.8f),
                start = Offset(centerX, baseY),
                end = Offset(x, baseY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // 指针竖线 + 圆环旋钮
            drawLine(
                color = mainColor,
                start = Offset(x, baseY - 10.dp.toPx()),
                end = Offset(x, baseY + 10.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = mainColor.copy(alpha = 0.18f),
                radius = 10.dp.toPx(),
                center = Offset(x, baseY),
            )
            drawCircle(
                color = mainColor,
                radius = 6.dp.toPx(),
                center = Offset(x, baseY),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(color = mainColor, radius = 2.5.dp.toPx(), center = Offset(x, baseY))
        } else {
            // 无数据：中心占位点
            drawCircle(
                color = muted.copy(alpha = 0.4f),
                radius = 4.dp.toPx(),
                center = Offset(centerX, baseY),
            )
        }
    }
}

@Composable
private fun levelStatusColor(hasValue: Boolean, green: Boolean): Color = when {
    !hasValue -> Graphite.muted
    green -> Graphite.ok
    else -> Graphite.accentText
}

@Composable
private fun levelDisplayColor(hasValue: Boolean, green: Boolean): Color = when {
    !hasValue -> Graphite.muted
    green -> Graphite.ok
    else -> Graphite.accent
}

@Composable
private fun rollStatusText(state: LevelUiState): String {
    val roll = state.rollDegrees
    return when {
        roll == null -> stringResource(R.string.level_status_no_data)
        state.rollGreen && state.rollOrientation == CameraOrientation.PORTRAIT ->
            stringResource(R.string.level_status_vertical)
        state.rollGreen -> stringResource(R.string.level_status_level)
        roll > 0.0 -> stringResource(R.string.level_status_tilt_left)
        else -> stringResource(R.string.level_status_tilt_right)
    }
}

@Composable
private fun rollSummaryStatus(state: LevelUiState): String {
    val roll = state.rollDegrees
    return when {
        roll == null -> stringResource(R.string.level_status_no_data)
        !state.rollGreen -> stringResource(R.string.level_status_offset)
        state.rollOrientation == CameraOrientation.PORTRAIT ->
            stringResource(R.string.level_status_vertical)
        else -> stringResource(R.string.level_status_level)
    }
}

@Composable
private fun pitchStatusText(state: LevelUiState): String {
    val pitch = state.pitchDegrees
    val direction = pitch?.let { LevelAngles.tiltDirection(it) }
    return when {
        pitch == null -> stringResource(R.string.level_status_no_data)
        state.pitchGreen -> stringResource(R.string.level_status_level)
        direction == TiltDirection.UP -> stringResource(R.string.level_status_pitch_up)
        direction == TiltDirection.DOWN -> stringResource(R.string.level_status_pitch_down)
        else -> stringResource(R.string.level_status_level)
    }
}

@Composable
private fun yawStatusText(state: LevelUiState): String {
    val yaw = state.yawDegrees
    return when {
        yaw == null -> stringResource(R.string.level_status_no_data)
        state.yawGreen -> stringResource(R.string.level_status_level)
        else -> stringResource(R.string.level_status_offset)
    }
}

@Composable
private fun tiltSummaryStatus(hasValue: Boolean, green: Boolean): String = when {
    !hasValue -> stringResource(R.string.level_status_no_data)
    green -> stringResource(R.string.level_status_level)
    else -> stringResource(R.string.level_status_offset)
}
