package com.niconn.tools.dof

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphiteMonoText
import com.niconn.app.GraphiteSegmented
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * 景深 / 超焦距计算页（纯离线）。
 * 由主代理在实用功能路由中接入；返回通过 [onBack] 交给上层处理。
 */
@Composable
fun DepthOfFieldScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    var format by rememberSaveable { mutableStateOf(DofFormat.FX) }
    var focalMm by rememberSaveable { mutableStateOf(DofCalculator.DEFAULT_FOCAL_MM) }
    var aperture by rememberSaveable { mutableStateOf(DofCalculator.DEFAULT_APERTURE) }
    var focusM by rememberSaveable { mutableStateOf(DofCalculator.DEFAULT_FOCUS_M) }

    val result = remember(format, focalMm, aperture, focusM) {
        DofCalculator.calculate(focalMm, aperture, focusM, format)
    }
    val summary = stringResource(
        R.string.dof_summary,
        format.name,
        DofCalculator.formatFocalMm(focalMm),
        DofCalculator.formatAperture(aperture),
        DofCalculator.formatFocusMeters(focusM),
    )
    val formatOptions = DofFormat.entries.toList()
    val formatLabels = formatOptions.map { option ->
        stringResource(if (option == DofFormat.FX) R.string.dof_format_fx else R.string.dof_format_dx)
    }
    val sliderColors = dofSliderColors()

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
                    text = stringResource(R.string.dof_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.dof_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ===== 结果大卡片 =====
        DofResultCard(result = result, summary = summary, focusM = focusM)

        Spacer(Modifier.height(12.dp))

        // ===== 画幅选择 =====
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.dof_format_section),
                        color = Graphite.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stringResource(
                            R.string.dof_coc_note,
                            DofCalculator.formatCocMm(format.cocMm),
                        ),
                        color = Graphite.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(10.dp))
                GraphiteSegmented(
                    options = formatOptions,
                    selected = format,
                    height = 40.dp,
                    fontSize = 12,
                    label = { option -> formatLabels[formatOptions.indexOf(option)] },
                    onSelect = { format = it },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ===== 参数卡片 =====
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = stringResource(R.string.dof_params_title),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(10.dp))

                // 焦距
                ParamHeader(
                    title = stringResource(R.string.dof_focal_label),
                    value = DofCalculator.formatFocalMm(focalMm),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(DofCalculator.focalPresetsMm, key = { it }) { option ->
                        SelectChip(
                            label = DofCalculator.formatFocalMm(option),
                            selected = focalMm == option,
                            onClick = { focalMm = option },
                            modifier = Modifier.height(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = focalMm.toFloat(),
                    onValueChange = { raw ->
                        focalMm = raw.roundToInt().toDouble()
                            .coerceIn(DofCalculator.MIN_FOCAL_MM, DofCalculator.MAX_FOCAL_MM)
                    },
                    valueRange = DofCalculator.MIN_FOCAL_MM.toFloat()..DofCalculator.MAX_FOCAL_MM.toFloat(),
                    colors = sliderColors,
                )
                SliderRangeLabels(
                    start = DofCalculator.formatFocalMm(DofCalculator.MIN_FOCAL_MM),
                    end = DofCalculator.formatFocalMm(DofCalculator.MAX_FOCAL_MM),
                )

                Spacer(Modifier.height(8.dp))
                GraphiteDivider()
                Spacer(Modifier.height(12.dp))

                // 光圈
                ParamHeader(
                    title = stringResource(R.string.dof_aperture_label),
                    value = "f/" + DofCalculator.formatAperture(aperture),
                )
                Spacer(Modifier.height(8.dp))
                ApertureChips(selected = aperture, onSelect = { aperture = it })

                Spacer(Modifier.height(12.dp))
                GraphiteDivider()
                Spacer(Modifier.height(12.dp))

                // 对焦距离
                ParamHeader(
                    title = stringResource(R.string.dof_focus_label),
                    value = DofCalculator.formatFocusMeters(focusM),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(DofCalculator.focusPresetsM, key = { it }) { option ->
                        SelectChip(
                            label = DofCalculator.formatFocusMeters(option),
                            selected = focusM == option,
                            onClick = { focusM = option },
                            modifier = Modifier.height(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = DofCalculator.focusToSlider(focusM).toFloat(),
                    onValueChange = { fraction ->
                        focusM = DofCalculator.focusFromSlider(fraction.toDouble())
                    },
                    valueRange = 0f..1f,
                    colors = sliderColors,
                )
                SliderRangeLabels(
                    start = DofCalculator.formatFocusMeters(DofCalculator.MIN_FOCUS_M),
                    end = DofCalculator.formatFocusMeters(DofCalculator.MAX_FOCUS_M),
                )
                if (result == null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.dof_invalid_hint),
                        color = Graphite.danger,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ===== 说明卡片 =====
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = stringResource(R.string.dof_explain_title),
                    color = Graphite.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                ExplainRow(stringResource(R.string.dof_explain_near_far))
                Spacer(Modifier.height(8.dp))
                ExplainRow(stringResource(R.string.dof_explain_hyperfocal))
                Spacer(Modifier.height(8.dp))
                ExplainRow(stringResource(R.string.dof_explain_formula))
                Spacer(Modifier.height(10.dp))
                GraphiteDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.dof_explain_disclaimer),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun dofSliderColors() = SliderDefaults.colors(
    thumbColor = Graphite.accentText,
    activeTrackColor = Graphite.accentText,
    inactiveTrackColor = Graphite.surfaceHigh,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

@Composable
private fun DofResultCard(
    result: DofResult?,
    summary: String,
    focusM: Double,
) {
    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (result != null) Graphite.accent else Graphite.danger),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.dof_result_eyebrow),
                    color = Graphite.accentText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = summary,
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))

            if (result == null) {
                Text(
                    text = stringResource(R.string.dof_invalid_hint),
                    color = Graphite.danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(vertical = 22.dp),
                )
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    HeroLimit(
                        label = stringResource(R.string.dof_near),
                        value = DofCalculator.formatDistance(result.nearLimitM),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .width(1.dp)
                            .height(48.dp)
                            .background(Graphite.line),
                    )
                    HeroLimit(
                        label = stringResource(R.string.dof_far),
                        value = DofCalculator.formatDistance(result.farLimitM),
                        modifier = Modifier.weight(1f).padding(start = 14.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                GraphiteDivider()
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniStat(
                        label = stringResource(R.string.dof_total),
                        value = DofCalculator.formatDistance(result.totalDepthM),
                        valueColor = Graphite.text,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(30.dp)
                            .background(Graphite.line),
                    )
                    MiniStat(
                        label = stringResource(R.string.dof_hyperfocal),
                        value = DofCalculator.formatDistance(result.hyperfocalM),
                        valueColor = Graphite.accentText,
                        modifier = Modifier.weight(1f).padding(start = 14.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                DofRangeBar(result = result, focusM = focusM)

                Spacer(Modifier.height(12.dp))
                val explanationShape = RoundedCornerShape(14.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(explanationShape)
                        .background(Graphite.accentSoft)
                        .border(1.dp, Graphite.accentLine, explanationShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.dof_hyperfocal_explain,
                            DofCalculator.formatDistance(result.hyperfocalM),
                            DofCalculator.formatDistance(result.hyperfocalM / 2.0),
                        ),
                        color = Graphite.textDim,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroLimit(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = Graphite.accentText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.5.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DofRangeBar(
    result: DofResult,
    focusM: Double,
    modifier: Modifier = Modifier,
) {
    val near = result.nearLimitM
    val far = result.farLimitM
    val focus = focusM.coerceAtLeast(0.01)
    val scaleMin = minOf(near * 0.8, focus * 0.7).coerceAtLeast(0.05)
    val scaleMax = if (result.farIsInfinite) {
        maxOf(focus * 2.2, result.hyperfocalM * 1.25, near * 2.0)
    } else {
        maxOf(far * 1.1, focus * 1.35, near * 1.5)
    }
    val logMin = ln(scaleMin)
    val logSpan = (ln(scaleMax) - logMin).coerceAtLeast(1e-6)

    fun fractionOf(distanceM: Double): Float {
        val clamped = distanceM.coerceIn(scaleMin, scaleMax)
        return ((ln(clamped) - logMin) / logSpan).toFloat().coerceIn(0f, 1f)
    }

    val nearFraction = fractionOf(near)
    val farFraction = if (result.farIsInfinite) 1f else fractionOf(far)
    val focusFraction = fractionOf(focus)

    val trackColor = Graphite.surfaceHigh
    val accent = Graphite.accent
    val accentText = Graphite.accentText
    val surface = Graphite.surface
    val marker = Graphite.text
    val description = stringResource(
        R.string.dof_visual_desc,
        DofCalculator.formatDistance(result.nearLimitM),
        DofCalculator.formatDistance(result.farLimitM),
    )

    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .semantics { contentDescription = description },
        ) {
            val trackHeight = 8.dp.toPx()
            val centerY = size.height / 2f
            val trackTop = centerY - trackHeight / 2f
            val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackHeight),
                cornerRadius = radius,
            )

            val xNear = size.width * nearFraction
            val xFar = size.width * farFraction
            if (xFar - xNear > 1f) {
                if (result.farIsInfinite) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.22f)),
                            startX = xNear,
                            endX = size.width,
                        ),
                        topLeft = Offset(xNear, trackTop),
                        size = Size(size.width - xNear, trackHeight),
                        cornerRadius = radius,
                    )
                } else {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(xNear, trackTop),
                        size = Size(xFar - xNear, trackHeight),
                        cornerRadius = radius,
                    )
                }
            }

            val tickHalf = 11.dp.toPx() / 2f
            val tickStroke = 2.dp.toPx()
            drawLine(
                color = accentText,
                start = Offset(xNear, centerY - tickHalf),
                end = Offset(xNear, centerY + tickHalf),
                strokeWidth = tickStroke,
                cap = StrokeCap.Round,
            )
            if (!result.farIsInfinite) {
                drawLine(
                    color = accentText,
                    start = Offset(xFar, centerY - tickHalf),
                    end = Offset(xFar, centerY + tickHalf),
                    strokeWidth = tickStroke,
                    cap = StrokeCap.Round,
                )
            }

            val xFocus = size.width * focusFraction
            drawLine(
                color = marker.copy(alpha = 0.45f),
                start = Offset(xFocus, 0f),
                end = Offset(xFocus, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            drawCircle(
                color = surface,
                radius = 5.5.dp.toPx(),
                center = Offset(xFocus, centerY),
            )
            drawCircle(
                color = marker,
                radius = 3.dp.toPx(),
                center = Offset(xFocus, centerY),
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GraphiteMonoText(
                text = DofCalculator.formatDistance(result.nearLimitM),
                color = Graphite.muted,
                fontSize = 9,
            )
            Spacer(Modifier.weight(1f))
            GraphiteMonoText(
                text = stringResource(
                    R.string.dof_visual_focus,
                    DofCalculator.formatFocusMeters(focusM),
                ),
                color = Graphite.textDim,
                fontSize = 9,
            )
            Spacer(Modifier.weight(1f))
            GraphiteMonoText(
                text = DofCalculator.formatDistance(result.farLimitM),
                color = Graphite.muted,
                fontSize = 9,
            )
        }
    }
}

@Composable
private fun ParamHeader(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Graphite.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = Graphite.accentText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun ApertureChips(
    selected: Double,
    onSelect: (Double) -> Unit,
) {
    val presets = DofCalculator.aperturePresets
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        presets.chunked(5).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEach { value ->
                    SelectChip(
                        label = "f/" + DofCalculator.formatAperture(value),
                        selected = selected == value,
                        onClick = { onSelect(value) },
                        modifier = Modifier.weight(1f).height(34.dp),
                        horizontalPadding = 2.dp,
                        fontSize = 11,
                    )
                }
                repeat(5 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp,
    fontSize: Int = 12,
) {
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    val background = if (selected) Graphite.accent else Graphite.surfaceHigh
    val borderColor = if (selected) Graphite.accent else Graphite.line
    val textColor = if (selected) Graphite.accentInk else Graphite.textDim
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSize.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SliderRangeLabels(start: String, end: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = start,
            color = Graphite.muted,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = end,
            color = Graphite.muted,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ExplainRow(text: String) {
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(top = 5.dp)) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Graphite.accent),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Graphite.textDim,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
