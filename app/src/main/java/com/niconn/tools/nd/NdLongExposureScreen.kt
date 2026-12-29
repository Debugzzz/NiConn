package com.niconn.tools.nd

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.niconn.app.rememberPressScale

private const val ND_GRID_COLUMNS = 3

/**
 * 实用功能 · ND 长曝光计算器（纯离线）。
 *
 * 新快门 = 原始快门 × ND 倍率；结果超过 30 秒时提示使用 B 门。
 * 页面自带顶部栏与返回处理，底部导航栏由外层路由负责隐藏。
 */
@Composable
fun NdLongExposureScreen(onBack: () -> Unit) {
    val defaultRawIndex = remember {
        NdCalculator.shutterPresets.indexOf(NdCalculator.defaultRawShutter).coerceAtLeast(0)
    }
    val defaultNdIndex = remember {
        NdCalculator.ndPresets.indexOf(NdCalculator.defaultNdPreset).coerceAtLeast(0)
    }
    var rawIndex by rememberSaveable { mutableStateOf(defaultRawIndex) }
    var ndIndex by rememberSaveable { mutableStateOf(defaultNdIndex) }
    var customText by rememberSaveable { mutableStateOf("") }
    val rawListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (defaultRawIndex - 1).coerceAtLeast(0),
    )

    BackHandler(onBack = onBack)

    // 首次进入 / 恢复时把当前原始快门滚到可见区域（放在选中项前一位，避免选中项贴边或落在屏外）
    LaunchedEffect(Unit) {
        if (rawIndex > 0) {
            rawListState.scrollToItem((rawIndex - 1).coerceAtLeast(0))
        }
    }

    val rawShutter = NdCalculator.shutterPresets.getOrElse(rawIndex) { NdCalculator.defaultRawShutter }
    val selectedPreset = NdCalculator.ndPresets.getOrElse(ndIndex) { NdCalculator.defaultNdPreset }
    val customActive = customText.isNotEmpty()
    val customMultiplier = customText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val customStopsNumber = customMultiplier?.let {
        NdCalculator.formatStopsNumber(NdCalculator.stopsForMultiplier(it))
    }
    val activeMultiplier: Double? = if (customActive) customMultiplier else selectedPreset.multiplier
    val activeNdLabel = if (customActive) {
        "ND${customText.trimEnd('.')}"
    } else {
        selectedPreset.label
    }
    val calcResult = activeMultiplier
        ?.let { NdCalculator.calculate(rawShutter, it) }
        ?: NdCalcResult.Invalid(NdInputError.INVALID_MULTIPLIER)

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
                contentDescription = stringResource(R.string.tools_back),
                onClick = onBack,
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nd_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.tool_nd_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            NdMonogramBadge()
        }

        // ===== 结果大卡片 =====
        GraphiteCard(
            Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                when (val result = calcResult) {
                    is NdCalcResult.Success -> NdResultSuccess(
                        exposure = result.exposure,
                        rawLabel = rawShutter.label,
                        ndLabel = activeNdLabel,
                    )
                    is NdCalcResult.Invalid -> NdResultInvalid(error = result.error)
                }
            }
        }

        // ===== 原始快门 =====
        GraphiteCard(
            Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionBadge("01")
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nd_raw_title),
                            color = Graphite.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = stringResource(R.string.nd_raw_subtitle),
                            color = Graphite.muted,
                            fontSize = 10.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = rawShutter.label,
                        color = Graphite.accentText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(11.dp))
                LazyRow(
                    state = rawListState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = NdCalculator.shutterPresets,
                        key = { _, item -> "${item.numerator}/${item.denominator}" },
                    ) { index, shutter ->
                        NdChip(
                            label = shutter.label,
                            selected = index == rawIndex,
                            onClick = { rawIndex = index },
                        )
                    }
                }
            }
        }

        // ===== ND 减光镜 =====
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionBadge("02")
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nd_nd_title),
                            color = Graphite.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = stringResource(R.string.nd_nd_subtitle),
                            color = Graphite.muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = activeNdLabel,
                        color = if (customActive && customMultiplier == null) Graphite.danger else Graphite.accentText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(11.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NdCalculator.ndPresets.chunked(ND_GRID_COLUMNS).forEachIndexed { rowIndex, rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowPresets.forEachIndexed { columnIndex, preset ->
                                val index = rowIndex * ND_GRID_COLUMNS + columnIndex
                                NdPresetCell(
                                    preset = preset,
                                    selected = !customActive && index == ndIndex,
                                    onClick = {
                                        customText = ""
                                        ndIndex = index
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(ND_GRID_COLUMNS - rowPresets.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                GraphiteDivider(Modifier.padding(top = 12.dp))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.nd_custom_title),
                            color = Graphite.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        val customInvalid = customActive && customMultiplier == null
                        val customHint = when {
                            customInvalid -> stringResource(R.string.nd_custom_error)
                            customActive && customStopsNumber != null -> stringResource(
                                R.string.nd_custom_stops,
                                ndStopsLabel(customStopsNumber),
                            )
                            else -> stringResource(R.string.nd_custom_hint)
                        }
                        Text(
                            text = customHint,
                            color = when {
                                customInvalid -> Graphite.danger
                                customActive -> Graphite.accentText
                                else -> Graphite.muted
                            },
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Graphite.track)
                            .border(
                                1.dp,
                                if (customActive) Graphite.accentLine else Graphite.line,
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (customText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.nd_custom_placeholder),
                                color = Graphite.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = customText,
                            onValueChange = { input ->
                                val filtered = input.filter { it.isDigit() || it == '.' }.take(10)
                                if (filtered.count { it == '.' } <= 1) customText = filtered
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Graphite.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            cursorBrush = SolidColor(Graphite.accentText),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.nd_footer_note),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 12.dp),
        )
    }
}

@Composable
private fun NdMonogramBadge() {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "ND",
            color = Graphite.accentText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.4.sp,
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

/** 档数文案（带「档 / stops」单位与单复数）。 */
@Composable
private fun ndStopsLabel(stopsNumber: String): String = stringResource(
    if (stopsNumber == "1") R.string.nd_stops_value_one else R.string.nd_stops_value,
    stopsNumber,
)

@Composable
private fun NdResultSuccess(
    exposure: NdExposure,
    rawLabel: String,
    ndLabel: String,
) {
    val display = NdCalculator.formatExposure(exposure.exposureSeconds)
    val mainText = when (display) {
        is NdTimeDisplay.Fraction -> display.text
        is NdTimeDisplay.Seconds -> display.text
        is NdTimeDisplay.MinutesSeconds -> stringResource(
            R.string.nd_time_min_sec,
            display.minutes,
            display.seconds,
        )
    }
    val stopsNumber = NdCalculator.formatStopsNumber(exposure.stops)
    val stopsLabel = ndStopsLabel(stopsNumber)
    val formula = stringResource(R.string.nd_formula, rawLabel, ndLabel, stopsLabel, mainText)

    Row(
        Modifier.fillMaxWidth(),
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
            text = stringResource(R.string.nd_result_label),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.weight(1f),
        )
        StatusPill(
            text = stringResource(
                if (exposure.bulbRequired) R.string.nd_badge_bulb else R.string.nd_badge_direct,
            ),
            highlighted = exposure.bulbRequired,
        )
    }

    Spacer(Modifier.height(6.dp))

    AnimatedContent(
        targetState = mainText,
        transitionSpec = {
            fadeIn(tween(Motion.MEDIUM, easing = Motion.easeOut)) togetherWith
                fadeOut(tween(Motion.FAST, easing = Motion.easeIn))
        },
        label = "ndResultValue",
    ) { value ->
        val valueSize = when {
            value.length <= 7 -> 44.sp
            value.length <= 10 -> 36.sp
            else -> 30.sp
        }
        Text(
            text = value,
            color = Graphite.accentText,
            fontSize = valueSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
            lineHeight = (valueSize.value * 1.08f).sp,
            maxLines = 2,
        )
    }

    Spacer(Modifier.height(10.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Graphite.track)
            .border(1.dp, Graphite.line, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
    ) {
        Text(
            text = formula,
            color = Graphite.textDim,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.1.sp,
        )
    }

    Spacer(Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NdStatTile(
            label = stringResource(R.string.nd_nearest_standard),
            value = exposure.nearestStandard.label,
            valueColor = Graphite.accentText,
            modifier = Modifier.weight(1f),
        )
        NdStatTile(
            label = stringResource(R.string.nd_stops_label),
            value = stopsLabel,
            valueColor = Graphite.text,
            modifier = Modifier.weight(1f),
        )
    }

    AnimatedVisibility(
        visible = exposure.bulbRequired,
        enter = fadeIn(tween(Motion.MEDIUM)) +
            expandVertically(tween(Motion.MEDIUM, easing = Motion.easeOut)),
        exit = fadeOut(tween(Motion.FAST)) +
            shrinkVertically(tween(Motion.FAST, easing = Motion.easeIn)),
    ) {
        Row(
            modifier = Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Graphite.accent.copy(alpha = 0.14f))
                .border(1.dp, Graphite.accentLine, RoundedCornerShape(14.dp))
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = Graphite.accentText,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.nd_bulb_warning),
                color = Graphite.accentText,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun NdResultInvalid(error: NdInputError) {
    val message = when (error) {
        NdInputError.INVALID_MULTIPLIER -> stringResource(R.string.nd_error_multiplier)
        NdInputError.INVALID_SHUTTER -> stringResource(R.string.nd_error_shutter)
        NdInputError.OUT_OF_RANGE -> stringResource(R.string.nd_error_overflow)
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(Graphite.muted),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = stringResource(R.string.nd_result_label),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
        )
    }

    Spacer(Modifier.height(6.dp))

    Text(
        text = "—",
        color = Graphite.muted,
        fontSize = 40.sp,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 44.sp,
    )

    Spacer(Modifier.height(10.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Graphite.dangerSoft)
            .border(1.dp, Graphite.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Text(
            text = message,
            color = Graphite.danger,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun StatusPill(text: String, highlighted: Boolean) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (highlighted) Graphite.accent else Graphite.surfaceHigh)
            .border(1.dp, if (highlighted) Graphite.accent else Graphite.line, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = if (highlighted) Graphite.accentInk else Graphite.textDim,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun NdStatTile(
    label: String,
    value: String,
    valueColor: Color,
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
            color = valueColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun NdChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    val bg = if (selected) Graphite.accent else Graphite.track
    val border = if (selected) Graphite.accent else Graphite.line
    val textColor = if (selected) Graphite.accentInk else Graphite.textDim
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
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
private fun NdPresetCell(
    preset: NdPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.95f)
    val bg = if (selected) Graphite.accent else Graphite.track
    val borderColor = if (selected) Graphite.accent else Graphite.line
    val labelColor = if (selected) Graphite.accentInk else Graphite.text
    val subColor = if (selected) Graphite.accentInk.copy(alpha = 0.72f) else Graphite.muted
    val stopsText = ndStopsLabel(NdCalculator.formatStopsNumber(preset.stops))
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(54.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = preset.label,
            color = labelColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = stopsText,
            color = subColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}
