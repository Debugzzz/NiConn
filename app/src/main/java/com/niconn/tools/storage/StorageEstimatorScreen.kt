package com.niconn.tools.storage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteDivider
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphiteSegmented
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import com.niconn.service.CameraDetails
import com.niconn.tools.storage.StorageEstimator.CaptureFormat
import com.niconn.tools.storage.StorageEstimator.DurationParts
import com.niconn.tools.storage.StorageEstimator.StorageEstimate
import kotlin.math.abs
import kotlin.math.roundToInt

/** 相机存储卡的可用状态（仅用于页面展示提示）。 */
private enum class CameraStorageState { NO_CAMERA, LOADING, READY, NO_CARD, LOCKED, FULL, FAILED }

/**
 * 实用功能 · 存储 / 续航估算页。
 *
 * - [cameraDetails] 为 null 表示未连接相机：默认 32 GB 手动估算；
 * - 有相机数据且存储卡已读取：自动填入所有可用卡（未锁定且剩余 > 0）剩余空间之和，
 *   电池电量来自 [CameraDetails.batteryPercent]，同时仍允许手动修改容量推演；
 * - 若相机有卡但全部锁定或可用空间为 0，会在状态卡中明确提示并退回手动容量。
 */
@Composable
fun StorageEstimatorScreen(
    cameraDetails: CameraDetails?,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val cameraFreeBytes = remember(cameraDetails) { usableCameraBytes(cameraDetails) }
    val cameraCapacityText = remember(cameraFreeBytes) {
        cameraFreeBytes?.let { StorageEstimator.formatGbInput(it) }
    }
    val storageState = remember(cameraDetails, cameraFreeBytes) {
        cameraStorageState(cameraDetails, cameraFreeBytes)
    }
    val cameraName = remember(cameraDetails) { cameraDisplayName(cameraDetails?.model) }
    val batteryPercent = StorageEstimator.normalizeBatteryPercent(cameraDetails?.batteryPercent)
    val batteryShots = StorageEstimator.batteryShots(cameraDetails?.batteryPercent)

    var formatName by rememberSaveable { mutableStateOf(CaptureFormat.RAW_PLUS_JPG.name) }
    val format = remember(formatName) { CaptureFormat.valueOf(formatName) }
    var shotMb by rememberSaveable { mutableStateOf(CaptureFormat.RAW_PLUS_JPG.defaultShotMb) }
    var intervalSec by rememberSaveable { mutableStateOf(StorageEstimator.DEFAULT_INTERVAL_SEC) }
    var capacityText by rememberSaveable {
        mutableStateOf(cameraCapacityText ?: StorageEstimator.DEFAULT_CAPACITY_GB.toString())
    }
    var capacityEdited by rememberSaveable { mutableStateOf(false) }

    // 相机数据异步到达 / 刷新时：只要用户没手动改过容量，就自动填入相机可用空间
    LaunchedEffect(cameraCapacityText) {
        if (!capacityEdited) {
            capacityText = cameraCapacityText ?: StorageEstimator.DEFAULT_CAPACITY_GB.toString()
        }
    }

    val fromCamera = cameraCapacityText != null && capacityText == cameraCapacityText
    val capacityGb = StorageEstimator.parseCapacityGb(capacityText)
    val capacityBytes = StorageEstimator.gbToBytes(capacityGb ?: 0.0)
    val bytesPerShot = StorageEstimator.mbToBytes(shotMb)
    val estimate = remember(format, bytesPerShot, capacityBytes, intervalSec) {
        StorageEstimator.estimate(format, bytesPerShot, capacityBytes, intervalSec)
    }
    val durationText = formatDuration(StorageEstimator.durationParts(estimate.durationSec))
    val formatLabels = mapOf(
        CaptureFormat.RAW_PLUS_JPG to stringResource(R.string.est_format_raw_jpg),
        CaptureFormat.RAW to stringResource(R.string.est_format_raw),
        CaptureFormat.JPG to stringResource(R.string.est_format_jpg),
    )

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
                    text = stringResource(R.string.est_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = stringResource(R.string.est_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ===== 结果主卡片 =====
        EstimateHeroCard(
            estimate = estimate,
            shotMb = shotMb,
            formatLabel = formatLabels.getValue(format),
            durationText = durationText,
            batteryPercent = batteryPercent,
            batteryShots = batteryShots,
        )

        Spacer(Modifier.height(10.dp))

        // ===== 相机数据状态卡 =====
        CameraDataCard(
            state = storageState,
            cameraName = cameraName,
            freeBytes = cameraFreeBytes,
            batteryPercent = batteryPercent,
        )

        // ===== 图像格式 =====
        SectionTitle(
            text = stringResource(R.string.est_format_title),
            top = 16.dp,
        )
        GraphiteSegmented(
            options = CaptureFormat.entries.toList(),
            selected = format,
            modifier = Modifier.padding(horizontal = 18.dp),
            height = 40.dp,
            fontSize = 12,
            label = { formatLabels[it] ?: it.label },
            onSelect = { next ->
                formatName = next.name
                shotMb = next.defaultShotMb
            },
        )
        Text(
            text = stringResource(R.string.est_format_hint, format.defaultShotMb),
            color = Graphite.muted,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp),
        )

        // ===== 拍摄参数卡 =====
        SectionTitle(
            text = stringResource(R.string.est_params_title),
            top = 16.dp,
        )
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                // 单张大小
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.est_shot_size_label),
                        color = Graphite.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.est_mb_value, shotMb),
                        color = Graphite.accentText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepButton(
                        icon = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.est_shot_decrease),
                        enabled = shotMb > StorageEstimator.MIN_SHOT_MB,
                        onClick = {
                            shotMb = (shotMb - 1).coerceAtLeast(StorageEstimator.MIN_SHOT_MB)
                        },
                    )
                    Slider(
                        value = shotMb.toFloat(),
                        onValueChange = {
                            shotMb = it.roundToInt()
                                .coerceIn(StorageEstimator.MIN_SHOT_MB, StorageEstimator.MAX_SHOT_MB)
                        },
                        valueRange = StorageEstimator.MIN_SHOT_MB.toFloat()..StorageEstimator.MAX_SHOT_MB.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Graphite.accent,
                            activeTrackColor = Graphite.accent,
                            inactiveTrackColor = Graphite.surfaceHigher,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                    )
                    StepButton(
                        icon = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.est_shot_increase),
                        enabled = shotMb < StorageEstimator.MAX_SHOT_MB,
                        onClick = {
                            shotMb = (shotMb + 1).coerceAtMost(StorageEstimator.MAX_SHOT_MB)
                        },
                    )
                }

                GraphiteDivider(Modifier.padding(vertical = 12.dp))

                // 可用容量
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.est_capacity_label),
                        color = Graphite.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    when {
                        fromCamera -> SourcePill(
                            text = stringResource(R.string.est_camera_source_camera),
                            accent = true,
                            dotColor = Graphite.ok,
                        )
                        cameraCapacityText != null -> SourcePill(
                            text = stringResource(R.string.est_camera_use_camera_data),
                            accent = true,
                            onClick = {
                                capacityText = cameraCapacityText
                                capacityEdited = false
                            },
                        )
                        else -> SourcePill(
                            text = stringResource(R.string.est_camera_source_manual),
                            accent = false,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                CapacityField(
                    value = capacityText,
                    onValueChange = { raw ->
                        capacityText = StorageEstimator.sanitizeCapacityInput(raw)
                        capacityEdited = true
                    },
                )
                if (capacityGb == null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.est_capacity_invalid),
                        color = if (capacityText.isBlank()) Graphite.muted else Graphite.danger,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CAPACITY_PRESETS_GB.forEach { preset ->
                        val selected = capacityGb != null && abs(capacityGb - preset.toDouble()) < 0.0001
                        PresetChip(
                            label = stringResource(R.string.est_gb_value, preset),
                            selected = selected,
                            onClick = {
                                capacityText = preset.toString()
                                capacityEdited = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                GraphiteDivider(Modifier.padding(vertical = 12.dp))

                // 拍摄间隔
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.est_interval_label),
                        color = Graphite.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            R.string.est_interval_every,
                            intervalChipLabel(intervalSec),
                        ),
                        color = Graphite.accentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StorageEstimator.INTERVAL_OPTIONS_SEC.chunked(3).forEach { rowOptions ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowOptions.forEach { sec ->
                                IntervalChip(
                                    label = intervalChipLabel(sec),
                                    selected = intervalSec == sec,
                                    onClick = { intervalSec = sec },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // ===== 估算说明 =====
        SectionTitle(
            text = stringResource(R.string.est_notes_title),
            top = 16.dp,
        )
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                NoteRow(stringResource(R.string.est_note_storage))
                NoteRow(stringResource(R.string.est_note_size))
                NoteRow(stringResource(R.string.est_note_duration))
                NoteRow(
                    stringResource(
                        R.string.est_note_battery,
                        StorageEstimator.SHOTS_PER_BATTERY_PERCENT,
                        StorageEstimator.FULL_BATTERY_SHOTS,
                    ),
                )
                NoteRow(stringResource(R.string.est_note_offline))
            }
        }
    }
}

@Composable
private fun EstimateHeroCard(
    estimate: StorageEstimate,
    shotMb: Int,
    formatLabel: String,
    durationText: String,
    batteryPercent: Int?,
    batteryShots: Int?,
) {
    val shape = RoundedCornerShape(26.dp)
    val accent = Graphite.accent
    val batteryBadge = batteryPercent?.let { "$it%" } ?: stringResource(R.string.est_dash)
    val usedText = StorageEstimator.formatBytes(estimate.usedBytes)
    val capacityText = StorageEstimator.formatBytes(estimate.capacityBytes)
    val remainingText = StorageEstimator.formatBytes(estimate.remainingBytes)
    val percent = (estimate.usedFraction * 100f).roundToInt().coerceIn(0, 100)
    val fraction = estimate.usedFraction.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.94f, size.height * 0.04f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.94f, size.height * 0.04f),
                )
            }
            .border(1.dp, Graphite.line, shape),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.est_hero_eyebrow),
                    color = Graphite.muted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Graphite.surfaceHigh)
                        .border(1.dp, Graphite.line, RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BatteryFull,
                        contentDescription = null,
                        tint = if (batteryPercent != null) Graphite.accentText else Graphite.muted,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.est_battery_badge, batteryBadge),
                        color = if (batteryPercent != null) Graphite.textDim else Graphite.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = StorageEstimator.formatShots(estimate.shots),
                    color = Graphite.text,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = shotsUnit(estimate.shots),
                    color = Graphite.textDim,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 9.dp),
                )
            }
            Text(
                text = stringResource(
                    R.string.est_hero_sub,
                    formatLabel,
                    stringResource(R.string.est_mb_value, shotMb),
                ),
                color = Graphite.accentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            )

            if (!estimate.fitsAtLeastOne) {
                Spacer(Modifier.height(10.dp))
                val emptyText = if (estimate.capacityBytes <= 0L) {
                    stringResource(R.string.est_empty_zero)
                } else {
                    stringResource(R.string.est_empty_too_small)
                }
                Text(
                    text = emptyText,
                    color = Graphite.danger,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Graphite.dangerSoft)
                        .border(1.dp, Graphite.danger.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.est_progress_label, usedText, capacityText),
                    color = Graphite.textDim,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.est_progress_percent, percent),
                    color = Graphite.accentText,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Graphite.track),
            ) {
                if (fraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Graphite.accent, Graphite.accentText),
                                ),
                            ),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = stringResource(R.string.est_progress_remaining, remainingText),
                color = Graphite.muted,
                fontSize = 10.sp,
            )

            Spacer(Modifier.height(12.dp))
            GraphiteDivider()
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.est_duration_label),
                        color = Graphite.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = durationText,
                        color = Graphite.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .width(1.dp)
                        .height(40.dp)
                        .background(Graphite.line),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.est_battery_est_label),
                        color = Graphite.muted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    if (batteryShots != null) {
                        Text(
                            text = stringResource(
                                R.string.est_battery_est_shots,
                                StorageEstimator.formatShots(batteryShots.toLong()),
                                shotsUnit(batteryShots.toLong()),
                            ),
                            color = Graphite.text,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.est_battery_est_note),
                            color = Graphite.muted,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.est_dash),
                            color = Graphite.muted,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.est_battery_connect_hint),
                            color = Graphite.muted,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                        )
                    }
                }
            }
            if (batteryShots != null && estimate.fitsAtLeastOne && batteryShots.toLong() < estimate.shots) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.est_battery_limit_hint),
                    color = Graphite.accentText,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun CameraDataCard(
    state: CameraStorageState,
    cameraName: String?,
    freeBytes: Long?,
    batteryPercent: Int?,
) {
    val batteryText = batteryPercent?.let { "$it%" } ?: stringResource(R.string.est_dash)
    val connectedTitle = stringResource(
        R.string.est_camera_connected_title,
        cameraName ?: stringResource(R.string.tools_camera_fallback),
    )
    val visual = when (state) {
        CameraStorageState.NO_CAMERA -> CameraCardVisual(
            title = stringResource(R.string.est_camera_no_camera_title),
            subtitle = stringResource(R.string.est_camera_no_camera_sub),
            warning = null,
            warningColor = Graphite.muted,
            icon = Icons.Outlined.CameraAlt,
            iconTint = Graphite.muted,
        )
        CameraStorageState.LOADING -> CameraCardVisual(
            title = stringResource(R.string.est_camera_loading_title),
            subtitle = stringResource(R.string.est_camera_loading_sub),
            warning = null,
            warningColor = Graphite.muted,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.muted,
        )
        CameraStorageState.READY -> CameraCardVisual(
            title = connectedTitle,
            subtitle = stringResource(
                R.string.est_camera_ready_sub,
                StorageEstimator.formatBytes(freeBytes ?: 0L),
                batteryText,
            ),
            warning = null,
            warningColor = Graphite.muted,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.accentText,
        )
        CameraStorageState.NO_CARD -> CameraCardVisual(
            title = connectedTitle,
            subtitle = stringResource(R.string.est_camera_battery_only, batteryText),
            warning = stringResource(R.string.est_camera_state_no_card),
            warningColor = Graphite.muted,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.muted,
        )
        CameraStorageState.LOCKED -> CameraCardVisual(
            title = connectedTitle,
            subtitle = stringResource(R.string.est_camera_battery_only, batteryText),
            warning = stringResource(R.string.est_camera_state_locked),
            warningColor = Graphite.danger,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.danger,
        )
        CameraStorageState.FULL -> CameraCardVisual(
            title = connectedTitle,
            subtitle = stringResource(R.string.est_camera_battery_only, batteryText),
            warning = stringResource(R.string.est_camera_state_full),
            warningColor = Graphite.danger,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.danger,
        )
        CameraStorageState.FAILED -> CameraCardVisual(
            title = connectedTitle,
            subtitle = stringResource(R.string.est_camera_battery_only, batteryText),
            warning = stringResource(R.string.est_camera_state_failed),
            warningColor = Graphite.danger,
            icon = Icons.Outlined.SdCard,
            iconTint = Graphite.danger,
        )
    }

    GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (state == CameraStorageState.READY) {
                            Graphite.accent.copy(alpha = 0.14f)
                        } else {
                            Graphite.surfaceHigh
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = visual.title,
                    color = Graphite.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = visual.subtitle,
                    color = Graphite.muted,
                    fontSize = 10.8.sp,
                    lineHeight = 15.sp,
                )
                if (visual.warning != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(visual.warningColor),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = visual.warning,
                            color = visual.warningColor,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

private data class CameraCardVisual(
    val title: String,
    val subtitle: String,
    val warning: String?,
    val warningColor: Color,
    val icon: ImageVector,
    val iconTint: Color,
)

@Composable
private fun SectionTitle(text: String, top: Dp) {
    Text(
        text = text,
        color = Graphite.text,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = top, bottom = 8.dp),
    )
}

@Composable
private fun SourcePill(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    dotColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val bg = if (accent) Graphite.accentSoft else Graphite.surfaceHigh
    val borderColor = if (accent) Graphite.accentLine else Graphite.line
    val contentColor = if (accent) Graphite.accentText else Graphite.muted
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 9.8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun CapacityField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = Graphite.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        ),
        cursorBrush = SolidColor(Graphite.accentText),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done,
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(shape)
                    .background(Graphite.track)
                    .border(1.dp, if (focused) Graphite.accentLine else Graphite.line, shape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "0",
                            color = Graphite.muted.copy(alpha = 0.6f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    innerTextField()
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.est_capacity_unit),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
    )
}

@Composable
private fun StepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.9f)
    Box(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (enabled) Graphite.surfaceHigh else Graphite.track)
            .border(1.dp, Graphite.line, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Graphite.text else Graphite.muted.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.95f)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(32.dp)
            .clip(shape)
            .background(if (selected) Graphite.accent else Graphite.track)
            .border(1.dp, if (selected) Graphite.accent else Graphite.line, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Graphite.accentInk else Graphite.textDim,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun IntervalChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(36.dp)
            .clip(shape)
            .background(if (selected) Graphite.accent else Graphite.surfaceHigh)
            .border(1.dp, if (selected) Graphite.accent else Graphite.line, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Graphite.accentInk else Graphite.textDim,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun NoteRow(text: String) {
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(Graphite.accent),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = Graphite.muted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun formatDuration(parts: DurationParts): String = when {
    parts.hours > 0L && parts.minutes > 0 -> stringResource(
        R.string.est_duration_hm,
        parts.hours,
        parts.minutes,
    )
    parts.hours > 0L -> stringResource(R.string.est_duration_h, parts.hours)
    parts.minutes > 0 && parts.seconds > 0 -> stringResource(
        R.string.est_duration_ms,
        parts.minutes,
        parts.seconds,
    )
    parts.minutes > 0 -> stringResource(R.string.est_duration_m, parts.minutes)
    else -> stringResource(R.string.est_duration_s, parts.seconds)
}

@Composable
private fun shotsUnit(count: Long): String =
    stringResource(if (count == 1L) R.string.est_unit_shot_singular else R.string.est_unit_shots)

@Composable
private fun intervalChipLabel(sec: Int): String =
    if (sec >= 60 && sec % 60 == 0) {
        stringResource(R.string.est_interval_min, sec / 60)
    } else {
        stringResource(R.string.est_interval_sec, sec)
    }

/** 所有未锁定且剩余空间 > 0 的卡之和；无可用卡或存储读取失败时返回 null。 */
private fun usableCameraBytes(details: CameraDetails?): Long? {
    if (details == null || details.storageFailed) return null
    val sum = details.storageCards
        .filter { !it.locked && it.freeSpaceBytes > 0L }
        .sumOf { it.freeSpaceBytes }
    return sum.takeIf { it > 0L }
}

private fun cameraStorageState(details: CameraDetails?, usableBytes: Long?): CameraStorageState {
    if (details == null) return CameraStorageState.NO_CAMERA
    if (details.storageFailed) return CameraStorageState.FAILED
    if (usableBytes != null) return CameraStorageState.READY
    if (!details.storageLoaded) return CameraStorageState.LOADING
    val cards = details.storageCards
    if (cards.isEmpty()) return CameraStorageState.NO_CARD
    return if (cards.all { it.locked }) CameraStorageState.LOCKED else CameraStorageState.FULL
}

private fun cameraDisplayName(model: String?): String? =
    model?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.removePrefix("Nikon ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

private val CAPACITY_PRESETS_GB = listOf(16, 32, 64, 128)
