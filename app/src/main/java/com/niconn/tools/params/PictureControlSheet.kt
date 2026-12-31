package com.niconn.tools.params

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.niconn.app.Graphite
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import kotlin.math.roundToInt

/**
 * 优化校准（Picture Control）微调底部面板：
 * 风格选择 + 字段微调（滑块 / 自动 / 开关 / 枚举）+ 恢复默认 + 完成。
 */
@Composable
fun PictureControlSheet(
    state: ParamsUiState,
    english: Boolean,
    cameraModel: String? = null,
    onDismiss: () -> Unit,
    onSelectStyle: (Int) -> Unit,
    onUpdateField: (PictureControlField, Int) -> Unit,
    onReset: () -> Unit,
    onQueryCatalog: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pc = state.pictureControl
    val specs = PictureControlRules.fieldSpecs(state)
    var draft by remember { mutableStateOf(pc.data) }
    var lastManual by remember { mutableStateOf<Map<PictureControlField, Int>>(emptyMap()) }

    LaunchedEffect(pc.item, pc.data, pc.capability, state.busy) {
        if (!state.busy && pc.data != null) draft = pc.data
    }
    // 切换风格后清空上一风格的 Auto 手动记忆，避免恢复旧值。
    LaunchedEffect(pc.item) {
        lastManual = emptyMap()
    }

    val current = draft ?: pc.data

    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val sheetInteraction = remember { MutableInteractionSource() }
    val styleItems = remember(pc.items, pc.item) {
        if (pc.items.isNotEmpty()) pc.items else listOfNotNull(pc.item)
    }

    Column(
        modifier = modifier
            .clip(sheetShape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, sheetShape)
            .clickable(
                interactionSource = sheetInteraction,
                indication = null,
            ) { /* 消费点击，避免穿透到遮罩 */ },
    ) {
        // ===== grab handle =====
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 10.dp)
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Graphite.surfaceHigher),
        )

        // ===== 标题区 =====
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.params_pc_sheet_title),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = pc.item?.let {
                        PictureControlFormat.itemName(it, english, pc.names[it])
                    } ?: "--",
                    color = Graphite.text,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            if (pc.defaultData != null) {
                val resetEnabled = !state.busy
                val resetInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = resetInteraction,
                            indication = null,
                            enabled = resetEnabled,
                            role = Role.Button,
                            onClick = {
                                lastManual = emptyMap()
                                onReset()
                            },
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.params_pc_reset_default),
                        color = if (resetEnabled) Graphite.accentText else Graphite.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
            val closeInteraction = remember { MutableInteractionSource() }
            val closeScale = rememberPressScale(closeInteraction, 0.9f)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = closeScale
                            scaleY = closeScale
                        }
                        .clip(CircleShape)
                        .background(Graphite.surfaceHigh)
                        .border(1.dp, Graphite.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.params_pc_close),
                        tint = Graphite.muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        // ===== 风格选择 =====
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.params_pc_section_style),
                color = Graphite.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (pc.querying) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        color = Graphite.accent,
                        strokeWidth = 1.5.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.params_pc_querying),
                        color = Graphite.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            } else {
                val retryEnabled = !state.busy
                val retryInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = retryInteraction,
                            indication = null,
                            enabled = retryEnabled,
                            role = Role.Button,
                            onClick = onQueryCatalog,
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.params_pc_query_retry),
                        color = if (retryEnabled) Graphite.accentText else Graphite.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(styleItems, key = { it }) { item ->
                val selected = item == pc.item
                val chipEnabled = !state.busy && !pc.querying && !selected
                val chipShape = RoundedCornerShape(50)
                val chipInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .widthIn(min = 40.dp)
                        .clickable(
                            interactionSource = chipInteraction,
                            indication = null,
                            enabled = chipEnabled,
                            role = Role.Button,
                            onClick = { onSelectStyle(item) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(chipShape)
                            .background(if (selected) Graphite.accent else Graphite.surfaceHigh)
                            .then(
                                if (selected) {
                                    Modifier
                                } else {
                                    Modifier.border(1.dp, Graphite.line, chipShape)
                                },
                            )
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = PictureControlFormat.itemName(item, english, pc.names[item]),
                            color = when {
                                selected -> Graphite.accentInk
                                state.busy || pc.querying -> Graphite.muted
                                else -> Graphite.textDim
                            },
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        if (PictureControlRules.shouldShowCloudUnsupportedHint(styleItems, cameraModel)) {
            Spacer(Modifier.height(8.dp))
            val hintShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(hintShape)
                    .background(Graphite.surfaceHigh.copy(alpha = 0.55f))
                    .border(1.dp, Graphite.line, hintShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    text = stringResource(R.string.params_pc_cloud_not_exposed_hint),
                    color = Graphite.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Graphite.line),
        )
        Spacer(Modifier.height(2.dp))

        if (current != null && specs.isEmpty()) {
            // ===== 无可微调字段（灵活颜色 / 云创自定义或能力 flags 全 0） =====
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val cardShape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(Graphite.surfaceHigh.copy(alpha = 0.55f))
                        .border(1.dp, Graphite.line, cardShape)
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(
                            if (PictureControlRules.isFlexibleColor(current)) {
                                R.string.params_pc_flexible_color_hint
                            } else {
                                R.string.params_pc_not_adjustable
                            },
                        ),
                        color = Graphite.textDim,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.params_pc_switch_style_hint),
                        color = Graphite.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (current != null) {
            // ===== 微调区（可滚动） =====
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                specs.forEach { spec ->
                    key(spec.field) {
                        val value = PictureControlRules.fieldValue(current, spec.field)
                        when {
                            spec.field == PictureControlField.QUICK_SHARP_FLAG -> {
                                QuickSharpFlagRow(
                                    spec = spec,
                                    value = value,
                                    busy = state.busy,
                                    english = english,
                                    onToggle = {
                                        if (!state.busy && spec.enabled && !spec.ignored) {
                                            onUpdateField(
                                                PictureControlField.QUICK_SHARP_FLAG,
                                                if (value == 0) 1 else 0,
                                            )
                                        }
                                    },
                                )
                            }
                            spec.enumValues != null -> {
                                EnumFieldCard(
                                    spec = spec,
                                    value = value,
                                    busy = state.busy,
                                    english = english,
                                    onSelect = { next -> onUpdateField(spec.field, next) },
                                )
                            }
                            else -> {
                                NumericFieldCard(
                                    spec = spec,
                                    value = value,
                                    busy = state.busy,
                                    english = english,
                                    defaultData = pc.defaultData,
                                    lastManual = lastManual,
                                    onDraftField = { field, next ->
                                        val base = draft ?: pc.data
                                        if (base != null) {
                                            draft = PictureControlRules.withField(base, field, next)
                                        }
                                    },
                                    onCommitField = { field ->
                                        val latest = draft ?: pc.data
                                        if (latest != null) {
                                            val nextValue = PictureControlRules.fieldValue(latest, field)
                                            val cameraValue = pc.data?.let {
                                                PictureControlRules.fieldValue(it, field)
                                            }
                                            if (nextValue != PictureControlSpecs.AUTO_VALUE &&
                                                nextValue != cameraValue
                                            ) {
                                                onUpdateField(field, nextValue)
                                            }
                                        }
                                    },
                                    onToggleAuto = {
                                        if (value != PictureControlSpecs.AUTO_VALUE) {
                                            lastManual = lastManual + (spec.field to value)
                                            onUpdateField(spec.field, PictureControlSpecs.AUTO_VALUE)
                                        } else {
                                            val step = spec.step.coerceAtLeast(1)
                                            val restoreRaw = lastManual[spec.field]
                                                ?: pc.defaultData?.let {
                                                    PictureControlRules.fieldValue(it, spec.field)
                                                }
                                                ?: 0
                                            val restore = if (restoreRaw == PictureControlSpecs.AUTO_VALUE) {
                                                if (0 in spec.min..spec.max) 0 else spec.min
                                            } else {
                                                ((restoreRaw.toFloat() / step).roundToInt() * step)
                                                    .coerceIn(spec.min, spec.max)
                                            }
                                            onUpdateField(spec.field, restore)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (pc.querying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Graphite.accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.params_pc_querying),
                        color = Graphite.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.params_pc_loading),
                        color = Graphite.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }

        // ===== 底部固定操作区 =====
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        ) {
            Text(
                text = if (state.busy) {
                    stringResource(R.string.params_pc_writing)
                } else {
                    stringResource(R.string.params_pc_sheet_hint)
                },
                color = if (state.busy) Graphite.accentText else Graphite.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            val doneInteraction = remember { MutableInteractionSource() }
            val doneScale = rememberPressScale(doneInteraction, 0.97f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .graphicsLayer {
                        scaleX = doneScale
                        scaleY = doneScale
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(Graphite.accent)
                    .clickable(
                        interactionSource = doneInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss,
                    ),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Graphite.accentInk,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.params_pc_done),
                    color = Graphite.accentInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun FieldCard(
    spec: PictureControlFieldSpec,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dimmed = spec.ignored || !spec.enabled
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (dimmed) 0.45f else 1f)
            .clip(shape)
            .background(Graphite.surfaceHigh.copy(alpha = 0.55f))
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content,
    )
}

@Composable
private fun IgnoredHint() {
    Spacer(Modifier.height(2.dp))
    Text(
        text = stringResource(R.string.params_pc_ignored),
        color = Graphite.muted,
        fontSize = 9.5.sp,
        lineHeight = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun QuickSharpFlagRow(
    spec: PictureControlFieldSpec,
    value: Int,
    busy: Boolean,
    english: Boolean,
    onToggle: () -> Unit,
) {
    val dimmed = spec.ignored || !spec.enabled
    val enabled = spec.enabled && !spec.ignored && !busy
    val checked = value != 0
    val interaction = remember { MutableInteractionSource() }
    FieldCard(
        spec = spec,
        modifier = Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onClick = onToggle,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = PictureControlFormat.fieldLabel(spec.field, english),
                    color = Graphite.textDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (dimmed) IgnoredHint()
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = PictureControlFormat.valueLabel(spec.field, value, english),
                color = when {
                    dimmed -> Graphite.muted
                    checked -> Graphite.accentText
                    else -> Graphite.text
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(10.dp))
            PcToggle(checked = checked, enabled = enabled)
        }
    }
}

@Composable
private fun PcToggle(checked: Boolean, enabled: Boolean) {
    val capsule = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .size(width = 42.dp, height = 24.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .clip(capsule)
            .background(if (checked) Graphite.accent else Graphite.track)
            .border(
                1.dp,
                if (checked) Graphite.accent else Graphite.lineStrong,
                capsule,
            )
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) Graphite.accentInk else Graphite.muted),
        )
    }
}

@Composable
private fun EnumFieldCard(
    spec: PictureControlFieldSpec,
    value: Int,
    busy: Boolean,
    english: Boolean,
    onSelect: (Int) -> Unit,
) {
    val dimmed = spec.ignored || !spec.enabled
    val enabled = spec.enabled && !spec.ignored && !busy
    val enumValues = spec.enumValues.orEmpty()
    FieldCard(spec = spec) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = PictureControlFormat.fieldLabel(spec.field, english),
                    color = Graphite.textDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (dimmed) IgnoredHint()
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = PictureControlFormat.valueLabel(spec.field, value, english),
                color = if (dimmed) Graphite.muted else Graphite.accentText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            enumValues.forEach { option ->
                val selected = option == value
                val chipShape = RoundedCornerShape(50)
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(chipShape)
                        .background(if (selected) Graphite.accent else Graphite.surfaceHigh)
                        .then(
                            if (selected) {
                                Modifier
                            } else {
                                Modifier.border(1.dp, Graphite.line, chipShape)
                            },
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            enabled = enabled,
                            role = Role.Button,
                        ) { onSelect(option) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = PictureControlFormat.valueLabel(spec.field, option, english),
                        color = if (selected) Graphite.accentInk else Graphite.textDim,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun NumericFieldCard(
    spec: PictureControlFieldSpec,
    value: Int,
    busy: Boolean,
    english: Boolean,
    defaultData: PictureControlData?,
    lastManual: Map<PictureControlField, Int>,
    onDraftField: (PictureControlField, Int) -> Unit,
    onCommitField: (PictureControlField) -> Unit,
    onToggleAuto: () -> Unit,
) {
    val dimmed = spec.ignored || !spec.enabled
    val enabled = spec.enabled && !spec.ignored && !busy
    val isAuto = value == PictureControlSpecs.AUTO_VALUE
    val step = spec.step.coerceAtLeast(1)
    val hasRange = spec.max > spec.min
    val steps = if (hasRange) {
        (((spec.max - spec.min) / step) - 1).coerceAtLeast(0)
    } else {
        0
    }
    val defaultRaw = defaultData?.let { PictureControlRules.fieldValue(it, spec.field) }
    val fallbackRaw = lastManual[spec.field] ?: defaultRaw ?: spec.min
    val sliderValue = (if (isAuto) fallbackRaw else value).coerceIn(spec.min, spec.max)
    val sliderRange = spec.min.toFloat()..
        (if (hasRange) spec.max.toFloat() else (spec.min + 1).toFloat())
    val sliderEnabled = enabled && !isAuto && hasRange
    val valueText = if (isAuto) {
        stringResource(R.string.params_pc_auto)
    } else {
        PictureControlFormat.valueLabel(spec.field, value, english)
    }
    val valueColor = when {
        isAuto -> Graphite.accentText
        dimmed -> Graphite.muted
        else -> Graphite.text
    }

    FieldCard(spec = spec) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = PictureControlFormat.fieldLabel(spec.field, english),
                    color = Graphite.textDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (dimmed) IgnoredHint()
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                color = valueColor,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
            )
            if (spec.autoAllowed) {
                Spacer(Modifier.width(4.dp))
                val autoShape = RoundedCornerShape(50)
                val autoInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clickable(
                            interactionSource = autoInteraction,
                            indication = null,
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onToggleAuto,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(autoShape)
                            .background(if (isAuto) Graphite.accentSoft else Graphite.surfaceHigh)
                            .border(
                                1.dp,
                                if (isAuto) Graphite.accentLine else Graphite.line,
                                autoShape,
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.params_pc_auto),
                            color = if (isAuto) Graphite.accentText else Graphite.textDim,
                            fontSize = 10.5.sp,
                            fontWeight = if (isAuto) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Slider(
            value = sliderValue.toFloat(),
            onValueChange = { raw ->
                if (sliderEnabled) {
                    val snapped = ((raw / step).roundToInt() * step)
                        .coerceIn(spec.min, spec.max)
                    onDraftField(spec.field, snapped)
                }
            },
            onValueChangeFinished = {
                if (sliderEnabled) onCommitField(spec.field)
            },
            enabled = sliderEnabled,
            valueRange = sliderRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Graphite.accent,
                activeTrackColor = Graphite.accent,
                inactiveTrackColor = Graphite.track,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = Graphite.muted,
                disabledActiveTrackColor = Graphite.muted,
                disabledInactiveTrackColor = Graphite.lineStrong,
                disabledActiveTickColor = Color.Transparent,
                disabledInactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
