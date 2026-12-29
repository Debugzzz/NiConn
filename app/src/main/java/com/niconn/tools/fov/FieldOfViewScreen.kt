package com.niconn.tools.fov

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphiteSegmented
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 实用功能 · 等效焦距 / 视角计算（纯离线）。
 *
 * 输入画幅（FX / DX）与物理焦距，输出 35mm 等效焦距以及水平 / 垂直 / 对角线视场角。
 * 所有计算在 [FovCalculator] 中完成，页面只负责状态与展示。
 */
@Composable
fun FieldOfViewScreen(onBack: () -> Unit) {
    var formatName by rememberSaveable { mutableStateOf(SensorFormat.DX.name) }
    var focalMm by rememberSaveable { mutableStateOf(FovCalculator.DEFAULT_FOCAL_MM) }
    val format = remember(formatName) { SensorFormat.valueOf(formatName) }
    val result = remember(formatName, focalMm) {
        FovCalculator.calculate(format, focalMm.toDouble())
    }
    val setFocal: (Int) -> Unit = { focalMm = FovCalculator.clampFocalMm(it) }

    BackHandler(onBack = onBack)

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
                    text = stringResource(R.string.fov_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = stringResource(R.string.fov_title),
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
        val current = result
        if (current != null) {
            FovResultCard(current)
        } else {
            GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
                Text(
                    text = stringResource(R.string.fov_error_invalid),
                    color = Graphite.danger,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        // ===== 画幅选择 =====
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.fov_format_section),
                color = Graphite.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = sensorSpec(format),
                color = Graphite.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.height(8.dp))
        val fxLabel = stringResource(R.string.fov_format_fx)
        val dxLabel = stringResource(R.string.fov_format_dx)
        GraphiteSegmented(
            options = SensorFormat.entries,
            selected = format,
            modifier = Modifier.padding(horizontal = 18.dp),
            height = 42.dp,
            fontSize = 13,
            label = { option -> if (option == SensorFormat.FX) fxLabel else dxLabel },
            onSelect = { option -> formatName = option.name },
        )

        // ===== 焦距参数卡片 =====
        Spacer(Modifier.height(12.dp))
        FocalControlCard(
            format = format,
            focalMm = focalMm,
            onFocalChange = setFocal,
        )

        // ===== 说明卡片 =====
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.fov_info_title),
            color = Graphite.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        FovInfoCard(format = format)
    }
}

@Composable
private fun FovResultCard(result: FovResult) {
    val category = FovCalculator.categoryFor(result.equivalentFocalLengthMm)
    val categoryLabel = stringResource(focalCategoryLabelRes(category))
    val focalText = FovCalculator.formatFocal(result.focalLengthMm)
    val eqText = FovCalculator.formatFocal(result.equivalentFocalLengthMm)
    val hint = if (result.format == SensorFormat.DX) {
        stringResource(R.string.fov_hint_dx, focalText, eqText, categoryLabel)
    } else {
        stringResource(R.string.fov_hint_fx, focalText, categoryLabel)
    }

    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.fov_equiv_label),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                )
                Spacer(Modifier.weight(1f))
                FormatPill(
                    text = stringResource(
                        if (result.format == SensorFormat.DX) {
                            R.string.fov_format_crop_dx
                        } else {
                            R.string.fov_format_crop_fx
                        },
                    ),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = eqText,
                    color = Graphite.accentText,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.2).sp,
                    lineHeight = 50.sp,
                    maxLines = 1,
                )
                Text(
                    text = "mm",
                    color = Graphite.accentText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
                )
                Text(
                    text = stringResource(R.string.fov_equiv_suffix),
                    color = Graphite.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 9.dp),
                    maxLines = 1,
                )
            }
            Text(
                text = hint,
                color = Graphite.textDim,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.fov_diagram_title),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = sensorSpec(result.format),
                    color = Graphite.muted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(Modifier.height(6.dp))
            FovDiagram(horizontalFovDeg = result.horizontalFovDeg.toFloat())
            Spacer(Modifier.height(10.dp))
            FovStatsRow(
                horizontalDeg = result.horizontalFovDeg.toFloat(),
                verticalDeg = result.verticalFovDeg.toFloat(),
                diagonalDeg = result.diagonalFovDeg.toFloat(),
            )
        }
    }
}

/** 当前画幅胶囊，如「DX · 1.5×」。 */
@Composable
private fun FormatPill(text: String) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Graphite.accentSoft)
            .border(1.dp, Graphite.accentLine, shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = Graphite.accentText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** 俯视视角示意：机位在底部中央，扇形张角与水平视场角一致，远端为画幅平面。 */
@Composable
private fun FovDiagram(
    horizontalFovDeg: Float,
    modifier: Modifier = Modifier,
) {
    val accent = Graphite.accentText
    val accentFill = Graphite.accent
    val axisColor = Graphite.muted
    val animatedFov by animateFloatAsState(
        targetValue = horizontalFovDeg,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.easeOut),
        label = "fovDiagram",
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Graphite.surfaceHigh.copy(alpha = 0.45f))
            .border(1.dp, Graphite.line, RoundedCornerShape(16.dp)),
    ) {
        val fovDeg = animatedFov.coerceIn(1f, 170f)
        val halfRad = Math.toRadians(fovDeg / 2.0)
        val sinHalf = sin(halfRad).toFloat()
        val cosHalf = cos(halfRad).toFloat()
        val apex = Offset(size.width / 2f, size.height - 8.dp.toPx())
        val maxHeight = (size.height - 16.dp.toPx()).coerceAtLeast(1f)
        val maxHalfWidth = (size.width / 2f - 12.dp.toPx()).coerceAtLeast(1f)
        // 自适应半径：保证扇形在面板内，同时保持真实张角
        val radius = minOf(
            maxHeight / cosHalf.coerceAtLeast(0.0001f),
            if (sinHalf > 0.0001f) maxHalfWidth / sinHalf else Float.MAX_VALUE,
        )
        val left = Offset(apex.x - radius * sinHalf, apex.y - radius * cosHalf)
        val right = Offset(apex.x + radius * sinHalf, apex.y - radius * cosHalf)

        val fan = Path().apply {
            moveTo(apex.x, apex.y)
            lineTo(left.x, left.y)
            arcTo(
                rect = Rect(center = apex, radius = radius),
                startAngleDegrees = -90f - fovDeg / 2f,
                sweepAngleDegrees = fovDeg,
                forceMoveTo = false,
            )
            close()
        }
        drawPath(
            path = fan,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentFill.copy(alpha = 0.30f),
                    accentFill.copy(alpha = 0.05f),
                ),
                startY = apex.y - maxHeight,
                endY = apex.y,
            ),
        )
        // 中轴线
        drawLine(
            color = axisColor.copy(alpha = 0.5f),
            start = apex,
            end = Offset(apex.x, apex.y - radius),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
        )
        // 扇形两条边
        drawLine(color = accent, start = apex, end = left, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color = accent, start = apex, end = right, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        // 画幅平面
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = left,
            end = right,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        // 张角弧线
        val arcRadius = radius * 0.46f
        drawArc(
            color = accent,
            startAngle = -90f - fovDeg / 2f,
            sweepAngle = fovDeg,
            useCenter = false,
            topLeft = Offset(apex.x - arcRadius, apex.y - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
        // 机位点
        drawCircle(color = accentFill.copy(alpha = 0.22f), radius = 7.dp.toPx(), center = apex)
        drawCircle(color = accent, radius = 3.dp.toPx(), center = apex)
    }
}

@Composable
private fun FovStatsRow(
    horizontalDeg: Float,
    verticalDeg: Float,
    diagonalDeg: Float,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.track.copy(alpha = 0.6f))
            .border(1.dp, Graphite.line, shape)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FovStatColumn(stringResource(R.string.fov_fov_horizontal), horizontalDeg, Modifier.weight(1f))
        FovStatDivider()
        FovStatColumn(stringResource(R.string.fov_fov_vertical), verticalDeg, Modifier.weight(1f))
        FovStatDivider()
        FovStatColumn(stringResource(R.string.fov_fov_diagonal), diagonalDeg, Modifier.weight(1f))
    }
}

@Composable
private fun FovStatColumn(
    label: String,
    targetDeg: Float,
    modifier: Modifier = Modifier,
) {
    val animated by animateFloatAsState(
        targetValue = targetDeg,
        animationSpec = tween(Motion.FAST, easing = Motion.easeOut),
        label = "fovStat",
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 10.5.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = FovCalculator.formatDegrees(animated.toDouble()),
            color = Graphite.text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun FovStatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(32.dp)
            .background(Graphite.line),
    )
}

@Composable
private fun FocalControlCard(
    format: SensorFormat,
    focalMm: Int,
    onFocalChange: (Int) -> Unit,
) {
    val sliderColors = SliderDefaults.colors(
        thumbColor = Graphite.accent,
        activeTrackColor = Graphite.accent,
        inactiveTrackColor = Graphite.surfaceHigh,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent,
    )
    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.fov_focal_title),
                        color = Graphite.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.fov_focal_sub),
                        color = Graphite.muted,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = focalMm.toString(),
                        color = Graphite.accentText,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                    )
                    Text(
                        text = "mm",
                        color = Graphite.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 3.dp, bottom = 5.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GraphiteIconButton(
                    icon = Icons.Filled.Remove,
                    contentDescription = stringResource(R.string.fov_focal_decrease),
                    onClick = { onFocalChange(focalMm - 1) },
                    background = Graphite.surfaceHigh,
                    tint = Graphite.text,
                    size = 34,
                )
                Slider(
                    value = focalMm.toFloat(),
                    onValueChange = { onFocalChange(it.roundToInt()) },
                    valueRange = FovCalculator.MIN_FOCAL_MM.toFloat()..FovCalculator.MAX_FOCAL_MM.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    colors = sliderColors,
                )
                GraphiteIconButton(
                    icon = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.fov_focal_increase),
                    onClick = { onFocalChange(focalMm + 1) },
                    background = Graphite.surfaceHigh,
                    tint = Graphite.text,
                    size = 34,
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp, end = 42.dp),
            ) {
                Text(
                    text = "${FovCalculator.MIN_FOCAL_MM}mm",
                    color = Graphite.muted.copy(alpha = 0.8f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${FovCalculator.MAX_FOCAL_MM}mm",
                    color = Graphite.muted.copy(alpha = 0.8f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.fov_focal_chips),
                color = Graphite.muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
            )
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FovCalculator.focalPresets(format).forEach { preset ->
                    FocalPresetChip(
                        label = "${preset}mm",
                        selected = preset == focalMm,
                        onClick = { onFocalChange(preset) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FocalPresetChip(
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
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun FovInfoCard(format: SensorFormat) {
    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Column(Modifier.padding(16.dp)) {
            SensorSpecRow(
                label = stringResource(R.string.fov_format_fx),
                value = stringResource(
                    R.string.fov_info_format_spec,
                    FovCalculator.formatCompact(SensorFormat.FX.widthMm),
                    FovCalculator.formatCompact(SensorFormat.FX.heightMm),
                    FovCalculator.formatOneDecimal(SensorFormat.FX.diagonalMm),
                ),
                active = format == SensorFormat.FX,
            )
            Spacer(Modifier.height(8.dp))
            SensorSpecRow(
                label = stringResource(R.string.fov_format_dx),
                value = stringResource(
                    R.string.fov_info_format_spec,
                    FovCalculator.formatCompact(SensorFormat.DX.widthMm),
                    FovCalculator.formatCompact(SensorFormat.DX.heightMm),
                    FovCalculator.formatOneDecimal(SensorFormat.DX.diagonalMm),
                ),
                active = format == SensorFormat.DX,
            )
            Spacer(Modifier.height(12.dp))
            GraphiteDivider()
            Spacer(Modifier.height(12.dp))
            FormulaLine(stringResource(R.string.fov_formula_equiv))
            Spacer(Modifier.height(8.dp))
            FormulaLine(stringResource(R.string.fov_formula_fov))
            Spacer(Modifier.height(8.dp))
            FormulaLine(stringResource(R.string.fov_info_note), dim = true)
        }
    }
}

@Composable
private fun SensorSpecRow(label: String, value: String, active: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (active) Graphite.accent else Graphite.muted.copy(alpha = 0.35f)),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            color = if (active) Graphite.text else Graphite.muted,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = if (active) Graphite.textDim else Graphite.muted,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FormulaLine(text: String, dim: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(if (dim) Graphite.muted else Graphite.accentText),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = if (dim) Graphite.muted else Graphite.textDim,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 例如「DX 23.5 × 15.7 mm」「FX 36 × 24 mm」，仅含画幅代号、数字与单位。 */
private fun sensorSpec(format: SensorFormat): String =
    "${format.name} ${FovCalculator.formatCompact(format.widthMm)} × " +
        "${FovCalculator.formatCompact(format.heightMm)} mm"

private fun focalCategoryLabelRes(category: FocalCategory): Int = when (category) {
    FocalCategory.ULTRA_WIDE -> R.string.fov_class_ultra_wide
    FocalCategory.WIDE -> R.string.fov_class_wide
    FocalCategory.STANDARD -> R.string.fov_class_standard
    FocalCategory.SHORT_TELE -> R.string.fov_class_short_tele
    FocalCategory.TELE -> R.string.fov_class_tele
    FocalCategory.SUPER_TELE -> R.string.fov_class_super_tele
}
