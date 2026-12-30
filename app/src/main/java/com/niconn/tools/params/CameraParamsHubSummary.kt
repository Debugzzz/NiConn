package com.niconn.tools.params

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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.niconn.app.AppLanguage
import com.niconn.app.Graphite
import com.niconn.app.R
import com.niconn.app.rememberPressScale

/**
 * 工具页「参数设置」摘要板块：标题行同步状态 + 可点击的模式/读数摘要卡。
 * 未连接或未读取完成时读数回退为 "--"，卡片仍可点击进入。
 */
@Composable
fun ParamsHubSummary(
    state: ParamsUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val english = AppLanguage.isEnglish.collectAsState().value
    val loaded = state.connected && state.loaded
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

    fun readoutValue(key: ParamKey): String {
        val raw = if (loaded) state.items[key]?.rawValue else null
        return ParamsFormat.valueLabel(key, raw, state, english)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // 分组标题行 + 右侧同步状态
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.params_hub_title),
                color = text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            when {
                loaded -> {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ok.copy(alpha = 0.92f)),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.params_hub_status_auto),
                        color = muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                    )
                }
                state.connected -> Text(
                    text = stringResource(R.string.params_hub_status_reading),
                    color = muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                )
                else -> Text(
                    text = stringResource(R.string.params_hub_status_disconnected),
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

            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp),
            ) {
                // 模式行
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val glyph = if (state.connected) state.modeCode ?: "--" else "--"
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = glyph,
                            color = accentInk,
                            fontSize = when {
                                glyph.length <= 1 -> 24.sp
                                glyph.length <= 3 -> 13.sp
                                else -> 12.sp
                            },
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.params_hub_mode_label),
                            color = muted,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.2.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = hubModeTitle(state),
                                color = text,
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.1.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = hubModeDesc(state),
                                color = muted,
                                fontSize = 10.5.sp,
                                lineHeight = 21.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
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

                // 四列读数
                val baseValueColor = if (loaded) text else muted
                val shutterLock = loaded && ParamsRules.lockReason(state, ParamKey.SHUTTER) != null
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    HubReadout(
                        label = stringResource(R.string.params_param_aperture),
                        value = readoutValue(ParamKey.APERTURE),
                        valueColor = baseValueColor,
                        locked = false,
                        modifier = Modifier.weight(1f),
                    )
                    HubReadoutDivider(line)
                    HubReadout(
                        label = stringResource(R.string.params_param_shutter),
                        value = readoutValue(ParamKey.SHUTTER),
                        valueColor = when {
                            !loaded -> muted
                            shutterLock -> textDim
                            else -> text
                        },
                        locked = shutterLock,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                    HubReadoutDivider(line)
                    HubReadout(
                        label = stringResource(R.string.params_param_iso),
                        value = readoutValue(ParamKey.ISO),
                        valueColor = baseValueColor,
                        locked = false,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                    HubReadoutDivider(line)
                    HubReadout(
                        label = stringResource(R.string.params_param_ev),
                        value = readoutValue(ParamKey.EV),
                        valueColor = baseValueColor,
                        locked = false,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))

                // 底部三枚 pill：白平衡 / 对焦 / 测光
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HubPill(
                        label = stringResource(R.string.params_hub_pill_wb_label),
                        value = readoutValue(ParamKey.WB),
                        surfaceHigh = surfaceHigh,
                        muted = muted,
                        textDim = textDim,
                        modifier = Modifier.weight(1f),
                    )
                    HubPill(
                        label = stringResource(R.string.params_hub_pill_focus_label),
                        value = readoutValue(ParamKey.FOCUS_MODE),
                        surfaceHigh = surfaceHigh,
                        muted = muted,
                        textDim = textDim,
                        modifier = Modifier.weight(1f),
                    )
                    HubPill(
                        label = stringResource(R.string.params_hub_pill_metering_label),
                        value = readoutValue(ParamKey.METERING),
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
private fun HubReadout(
    label: String,
    value: String,
    valueColor: Color,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val valueSize = when {
        value.length >= 11 -> 12.5.sp
        value.length >= 9 -> 13.sp
        value.length >= 7 -> 13.5.sp
        else -> 14.5.sp
    }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                color = valueColor,
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (locked) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = Graphite.muted,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
private fun HubReadoutDivider(color: Color) {
    Box(
        Modifier
            .width(1.dp)
            .height(33.dp)
            .background(color),
    )
}

@Composable
private fun HubPill(
    label: String,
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
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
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
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun hubModeTitle(state: ParamsUiState): String {
    val code = state.modeCode
    return when {
        code == "U1" -> stringResource(R.string.params_hub_mode_title_u1)
        code == "U2" -> stringResource(R.string.params_hub_mode_title_u2)
        code == "U3" -> stringResource(R.string.params_hub_mode_title_u3)
        else -> when (state.effectiveMode ?: ShootMode.entries.firstOrNull { it.code == code }) {
            ShootMode.P -> stringResource(R.string.params_hub_mode_title_p)
            ShootMode.A -> stringResource(R.string.params_hub_mode_title_a)
            ShootMode.S -> stringResource(R.string.params_hub_mode_title_s)
            ShootMode.M -> stringResource(R.string.params_hub_mode_title_m)
            ShootMode.AUTO -> stringResource(R.string.params_hub_mode_title_auto)
            ShootMode.SCENE -> stringResource(R.string.params_hub_mode_title_scene)
            null -> stringResource(R.string.params_hub_mode_title_unknown)
        }
    }
}

@Composable
private fun hubModeDesc(state: ParamsUiState): String {
    if (!state.connected) return stringResource(R.string.params_hub_mode_desc_disconnected)
    val code = state.modeCode
    return when {
        code == "U1" || code == "U2" || code == "U3" -> stringResource(R.string.params_hub_mode_desc_user)
        else -> when (state.effectiveMode ?: ShootMode.entries.firstOrNull { it.code == code }) {
            ShootMode.P -> stringResource(R.string.params_hub_mode_desc_p)
            ShootMode.A -> stringResource(R.string.params_hub_mode_desc_a)
            ShootMode.S -> stringResource(R.string.params_hub_mode_desc_s)
            ShootMode.M -> stringResource(R.string.params_hub_mode_desc_m)
            ShootMode.AUTO -> stringResource(R.string.params_hub_mode_desc_auto)
            ShootMode.SCENE -> stringResource(R.string.params_hub_mode_desc_scene)
            null -> stringResource(R.string.params_hub_mode_desc_unknown)
        }
    }
}
