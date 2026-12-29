package com.niconn.tools.bracket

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.R
import com.niconn.app.rememberPressScale

/**
 * 工具页「自动包围」摘要板块：标题行实时同步状态 + 可点击参数摘要卡。
 * 未连接 / 未读取完成时卡片仍可点击，读数回退为 "--"。
 */
@Composable
fun BracketHubSummary(
    state: BracketUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loaded = state.connected && state.cameraLoaded
    val accent = Graphite.accent
    val accentInk = Graphite.accentInk
    val accentSoft = Graphite.accentSoft
    val accentLine = Graphite.accentLine
    val accentText = Graphite.accentText
    val surface = Graphite.surface
    val surfaceHigh = Graphite.surfaceHigh
    val line = Graphite.line
    val text = Graphite.text
    val textDim = Graphite.textDim
    val muted = Graphite.muted
    val ok = Graphite.ok
    val danger = Graphite.danger

    Column(modifier = modifier.fillMaxWidth()) {
        // 分组标题行 + 右侧同步状态
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.tool_bracket_title),
                color = text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            if (loaded) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ok.copy(alpha = 0.92f)),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.bracket_hub_sync_live),
                    color = muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = stringResource(
                        if (state.connected) R.string.bracket_hub_loading else R.string.bracket_hub_disconnected,
                    ),
                    color = muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                )
            }
        }

        val shape = RoundedCornerShape(26.dp)
        val interaction = remember { MutableInteractionSource() }
        val scale = rememberPressScale(interaction, 0.985f)
        Box(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(surface)
                .border(1.dp, line, shape)
                .semantics(mergeDescendants = true) {}
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            // 右上角极淡 accent 光晕，提升主次层次（对齐 param-card）
            Canvas(Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentSoft.copy(alpha = accentSoft.alpha * 0.9f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width, 0f),
                        radius = size.width * 0.58f,
                    ),
                )
            }
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        BracketBarsGlyph(
                            color = accentInk,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bracket_hub_card_label),
                            color = muted,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.4.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.tool_bracket_title),
                            color = text,
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.tool_bracket_sub),
                            color = muted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accentSoft)
                            .border(1.dp, accentLine.copy(alpha = 0.46f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = accentText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(line),
                )
                Spacer(Modifier.height(10.dp))

                val modeValue = if (loaded) {
                    state.exposureModeRaw?.let { BracketPlan.modeBadge(it) } ?: "--"
                } else {
                    "--"
                }
                val originalValue = if (loaded) BracketPlan.onOffLabel(state.originalEnabled) else "--"
                val hdrValue = if (loaded) BracketPlan.onOffLabel(state.hdrOn) else "--"
                val evStepValue = if (loaded) {
                    state.exposureEvStepRaw?.let { BracketPlan.evStepLabel(it) } ?: "--"
                } else {
                    "--"
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    ReadoutCell(
                        label = stringResource(R.string.bracket_hub_mode),
                        value = modeValue,
                        valueColor = text,
                        modifier = Modifier.weight(1f),
                    )
                    ReadoutDivider(line)
                    ReadoutCell(
                        label = stringResource(R.string.bracket_hub_original),
                        value = originalValue,
                        valueColor = if (loaded && state.originalEnabled) accentText else text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                    ReadoutDivider(line)
                    ReadoutCell(
                        label = stringResource(R.string.bracket_hub_hdr),
                        value = hdrValue,
                        valueColor = if (loaded && state.hdrOn) danger else text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                    ReadoutDivider(line)
                    ReadoutCell(
                        label = stringResource(R.string.bracket_hub_ev_step),
                        value = evStepValue,
                        valueColor = text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TypePill(
                        key = "AE",
                        value = stringResource(R.string.bracket_hub_type_ae),
                        surfaceHigh = surfaceHigh,
                        muted = muted,
                        textDim = textDim,
                        modifier = Modifier.weight(1f),
                    )
                    TypePill(
                        key = "WB",
                        value = stringResource(R.string.bracket_hub_type_wb),
                        surfaceHigh = surfaceHigh,
                        muted = muted,
                        textDim = textDim,
                        modifier = Modifier.weight(1f),
                    )
                    TypePill(
                        key = "ADL",
                        value = stringResource(R.string.bracket_hub_type_adl),
                        surfaceHigh = surfaceHigh,
                        muted = muted,
                        textDim = textDim,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadoutCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 9.5.sp,
            lineHeight = 13.sp,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReadoutDivider(color: Color) {
    Box(
        Modifier
            .width(1.dp)
            .height(33.dp)
            .background(color),
    )
}

@Composable
private fun TypePill(
    key: String,
    value: String,
    surfaceHigh: Color,
    muted: Color,
    textDim: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(surfaceHigh.copy(alpha = 0.82f))
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = key,
            color = muted,
            fontSize = 9.5.sp,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = value,
            color = textDim,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 44dp 圆角图标块内的三根曝光柱：中间高、两侧低，透明度递增。 */
@Composable
private fun BracketBarsGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val barWidth = w * 0.2f
        val gap = w * 0.1f
        val totalWidth = barWidth * 3 + gap * 2
        val startX = (w - totalWidth) / 2f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        val leftHeight = h * 0.46f
        drawRoundRect(
            color = color.copy(alpha = 0.38f),
            topLeft = Offset(startX, (h - leftHeight) / 2f),
            size = Size(barWidth, leftHeight),
            cornerRadius = radius,
        )
        val centerHeight = h * 0.9f
        drawRoundRect(
            color = color,
            topLeft = Offset(startX + barWidth + gap, (h - centerHeight) / 2f),
            size = Size(barWidth, centerHeight),
            cornerRadius = radius,
        )
        val rightHeight = h * 0.64f
        drawRoundRect(
            color = color.copy(alpha = 0.62f),
            topLeft = Offset(startX + (barWidth + gap) * 2f, (h - rightHeight) / 2f),
            size = Size(barWidth, rightHeight),
            cornerRadius = radius,
        )
    }
}
