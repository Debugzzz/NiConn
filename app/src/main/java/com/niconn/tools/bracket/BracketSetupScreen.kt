package com.niconn.tools.bracket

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.niconn.app.BreathingDot
import com.niconn.app.Graphite
import com.niconn.app.GraphiteCard
import com.niconn.app.GraphiteIconButton
import com.niconn.app.GraphiteSwitch
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import kotlin.math.abs
import kotlin.math.pow

// 预览画面的示意色（晚霞 / 山景），不随主题变化。
private val SceneSkyTop = Color(0xFF1B2B4D)
private val SceneSkyMid = Color(0xFF3E4F78)
private val SceneSkyDusk = Color(0xFFB77A71)
private val SceneSunGlow = Color(0xFFF0A45F)
private val SceneHorizon = Color(0xFF2A2430)
private val SceneGround = Color(0xFF12141B)
private val SceneSunCore = Color(0xFFFFE0AD)
private val SceneSunHalo = Color(0xFFFFB36B)
private val SceneMountainTop = Color(0xFF333A50)
private val SceneMountainBottom = Color(0xFF0B0D15)
private val SceneFrameBase = Color(0xFF0B0E16)
private val SceneWarmBlown = Color(0xFFFFF5E4)
private val SceneDim = Color(0xFF05070C)
private val SceneWbCool = Color(0xFF4680FF)
private val SceneWbWarm = Color(0xFFFFA640)

private enum class BracketParamKey {
    AE_COUNT,
    AE_STEP,
    AE_ORDER,
    AE_FACTOR,
    WB_COUNT,
    WB_STEP,
    ADL_SHOTS,
    ADL_STEP,
}

private sealed interface BracketOptionValue {
    data class IntValue(val value: Int) : BracketOptionValue
    data class DoubleValue(val value: Double) : BracketOptionValue
}

private data class BracketPickerOption(
    val value: BracketOptionValue,
    val label: String,
    val selected: Boolean,
    val enabled: Boolean = true,
)

private data class BracketParamSpec(
    val key: BracketParamKey,
    val label: String,
    val value: String,
    val valueFontSize: TextUnit,
    val locked: Boolean,
    val hint: String,
    val options: List<BracketPickerOption> = emptyList(),
)

/**
 * 实用功能 · 自动包围设置页。
 *
 * 相机原生曝光 / 白平衡 / 动态 D-Lighting 包围；所有相机状态来自 [BracketViewModel]。
 * 运行页由外层路由切换，本页只负责类型、参数与序列预览。
 */
@Composable
fun BracketSetupScreen(
    viewModel: BracketViewModel,
    onBack: () -> Unit,
    onGoConnect: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    var pickerKey by remember { mutableStateOf<BracketParamKey?>(null) }

    BackHandler(onBack = onBack)

    val params = buildBracketParams(state)
    val sheetSpec = pickerKey
        ?.let { key -> params.firstOrNull { it.key == key } }
        ?.takeIf { !it.locked }
    val sheetKey = sheetSpec?.key

    // 相机状态变化导致当前参数被锁定时，自动收起选择面板
    LaunchedEffect(pickerKey, sheetKey) {
        if (pickerKey != null && sheetKey == null) pickerKey = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg),
    ) {
        // ===== 可滚动内容 =====
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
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
                contentDescription = stringResource(R.string.bracket_back),
                onClick = onBack,
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bracket_breadcrumb),
                    color = Graphite.accentText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.bracket_title),
                    color = Graphite.text,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            GraphiteIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.bracket_refresh),
                onClick = { viewModel.refresh() },
                background = Graphite.surface,
                tint = Graphite.text,
                size = 36,
            )
        }

        // ===== 错误 / 警示条 =====
        val errorText = state.error ?: state.restoreError
        if (errorText != null) {
            ErrorBanner(
                message = errorText,
                onDismiss = { viewModel.clearError() },
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp),
            )
        }
        val blockReason = state.blockReason
        if (blockReason != null) {
            GuardBanner(
                reason = blockReason,
                modeLabel = bracketGuardModeLabel(state),
                onGoConnect = onGoConnect,
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp),
            )
        }

        // ===== 相机状态卡 =====
        CameraStatusCard(
            state = state,
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 包围类型 =====
        BracketTypeSection(
            draftType = state.draft.type,
            blockReason = blockReason,
            onSelect = { type -> viewModel.selectType(type) },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 序列预览（阻断时隐藏）=====
        if (blockReason == null) {
            BracketPreviewCard(
                draft = state.draft,
                blocked = false,
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 12.dp),
            )
        }

        // ===== 包围参数 =====
        BracketParamsSection(
            blockReason = blockReason,
            params = params,
            onOpen = { key -> pickerKey = key },
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp),
        )

        // ===== 拍摄选项 =====
        BracketOptionsSection(
            electronicShutter = state.draft.electronicShutter,
            enabled = blockReason == null,
            onElectronicShutterChange = { viewModel.setElectronicShutter(it) },
            modifier = Modifier.padding(top = 12.dp),
        )

        // ===== 提示卡（仅 WB / ADL，未阻断时显示）=====
        if (blockReason == null && state.draft.type != BracketType.AE) {
            TipCard(
                text = stringResource(
                    if (state.draft.type == BracketType.WB) {
                        R.string.bracket_tip_wb
                    } else {
                        R.string.bracket_tip_adl
                    },
                ),
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp),
            )
        }

        // ===== 脚注 =====
        val footnote = when (blockReason) {
            BracketBlockReason.MODE -> stringResource(R.string.bracket_foot_mode)
            BracketBlockReason.HDR -> stringResource(R.string.bracket_foot_hdr)
            BracketBlockReason.DISCONNECTED -> stringResource(R.string.bracket_foot_disconnected)
            BracketBlockReason.READING -> stringResource(R.string.bracket_foot_reading)
            null -> when (state.draft.type) {
                BracketType.AE -> stringResource(R.string.bracket_foot_ae)
                BracketType.WB -> stringResource(R.string.bracket_foot_wb)
                BracketType.ADL -> stringResource(R.string.bracket_foot_adl)
            }
        }
        Footnote(
            text = footnote,
            warning = blockReason != null,
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp),
        )
        }

        // ===== 底部 CTA（固定 Dock）=====
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 9.dp, bottom = 24.dp),
        ) {
            BracketCta(
                state = state,
                onStart = { viewModel.startBracket() },
            )
        }
    }

    if (sheetSpec != null) {
        BracketPickerSheet(
            spec = sheetSpec,
            onSelect = { value -> dispatchBracketSelection(viewModel, sheetSpec.key, value) },
            onDismiss = { pickerKey = null },
        )
    }
}

@Composable
private fun bracketGuardModeLabel(state: BracketUiState): String? {
    val raw = state.exposureModeRaw
    val badge = raw
        ?.let { BracketPlan.modeBadge(it) }
        ?.takeIf { it.isNotBlank() && it != "--" }
        ?: return null
    val effective = BracketPlan.resolveEffectiveMode(raw, state.userModeRaw)
    val effectiveBadge = effective
        ?.let { BracketPlan.modeBadge(it) }
        ?.takeIf { it.isNotBlank() && it != "--" }
    return if (effectiveBadge != null && effectiveBadge != badge) {
        "$badge · $effectiveBadge"
    } else {
        badge
    }
}

private fun dispatchBracketSelection(
    viewModel: BracketViewModel,
    key: BracketParamKey,
    value: BracketOptionValue,
) {
    when (key) {
        BracketParamKey.AE_COUNT -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectAeCount(it.value)
        }
        BracketParamKey.AE_STEP -> (value as? BracketOptionValue.DoubleValue)?.let {
            viewModel.selectAeStep(it.value)
        }
        BracketParamKey.AE_ORDER -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectAeOrder(it.value)
        }
        BracketParamKey.AE_FACTOR -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectAeFactor(it.value)
        }
        BracketParamKey.WB_COUNT -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectWbCount(it.value)
        }
        BracketParamKey.WB_STEP -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectWbStep(it.value)
        }
        BracketParamKey.ADL_SHOTS -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectAdlShots(it.value)
        }
        BracketParamKey.ADL_STEP -> (value as? BracketOptionValue.IntValue)?.let {
            viewModel.selectAdlStep(it.value)
        }
    }
}

// =====================================================================
// 错误 / 警示条
// =====================================================================

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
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
                contentDescription = stringResource(R.string.bracket_error_dismiss),
                tint = Graphite.danger,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun GuardBanner(
    reason: BracketBlockReason,
    modeLabel: String?,
    onGoConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: String
    val desc: String
    when (reason) {
        BracketBlockReason.DISCONNECTED -> {
            title = stringResource(R.string.bracket_guard_disconnected_title)
            desc = stringResource(R.string.bracket_guard_disconnected_desc)
        }
        BracketBlockReason.READING -> {
            title = stringResource(R.string.bracket_guard_reading_title)
            desc = stringResource(R.string.bracket_guard_reading_desc)
        }
        BracketBlockReason.MODE -> {
            title = if (modeLabel != null) {
                stringResource(R.string.bracket_guard_mode_title, modeLabel)
            } else {
                stringResource(R.string.bracket_guard_mode_generic_title)
            }
            desc = stringResource(R.string.bracket_guard_mode_desc)
        }
        BracketBlockReason.HDR -> {
            title = stringResource(R.string.bracket_guard_hdr_title)
            desc = stringResource(R.string.bracket_guard_hdr_desc)
        }
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.dangerSoft)
            .border(1.dp, Graphite.danger.copy(alpha = 0.34f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            tint = Graphite.danger,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(18.dp),
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.05.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = desc,
                color = Graphite.textDim,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.05.sp,
            )
            if (reason == BracketBlockReason.DISCONNECTED) {
                Spacer(Modifier.height(9.dp))
                val connectInteraction = remember { MutableInteractionSource() }
                val connectScale = rememberPressScale(connectInteraction, 0.94f)
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .graphicsLayer {
                            scaleX = connectScale
                            scaleY = connectScale
                        }
                        .clip(RoundedCornerShape(12.dp))
                        .background(Graphite.accent)
                        .clickable(
                            interactionSource = connectInteraction,
                            indication = null,
                            onClick = onGoConnect,
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.bracket_go_connect),
                        color = Graphite.accentInk,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// =====================================================================
// 相机状态卡
// =====================================================================

@Composable
private fun CameraStatusCard(
    state: BracketUiState,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val unknown = stringResource(R.string.bracket_value_unknown)
    val loaded = state.connected && state.cameraLoaded
    val blockReason = state.blockReason
    val modeRaw = state.exposureModeRaw
    val badge = modeRaw
        ?.let { BracketPlan.modeBadge(it) }
        ?.takeIf { it.isNotBlank() }
        ?: unknown
    val fallbackModeName = stringResource(R.string.bracket_mode_unknown)
    val fallbackModeDesc = stringResource(R.string.bracket_mode_unknown_desc)
    val modeName = BracketPlan.modeName(modeRaw, state.userModeRaw)
        .takeIf { it.isNotBlank() } ?: fallbackModeName
    val modeDesc = BracketPlan.modeDesc(modeRaw, state.userModeRaw)
        .takeIf { it.isNotBlank() } ?: fallbackModeDesc
    val modeBlocked = blockReason == BracketBlockReason.MODE
    val badgeColor = if (modeBlocked) Graphite.surfaceHigher else Graphite.accent
    val badgeTextColor = if (modeBlocked) Graphite.textDim else Graphite.accentInk
    val badgeFontSize = when {
        badge.length <= 1 -> 26.sp
        badge.length == 2 -> 15.sp
        else -> 12.5.sp
    }
    val badgeLetterSpacing = if (badge.length <= 1) (-0.5).sp else 0.3.sp

    val syncOk = loaded && blockReason != BracketBlockReason.MODE
    val syncLabel = stringResource(
        when (blockReason) {
            BracketBlockReason.DISCONNECTED -> R.string.bracket_sync_disconnected
            BracketBlockReason.READING -> R.string.bracket_sync_reading
            BracketBlockReason.MODE -> R.string.bracket_sync_blocked
            else -> R.string.bracket_sync_live
        },
    )

    val originalValue = if (!loaded) unknown else BracketPlan.onOffLabel(state.originalEnabled)
    val originalColor = if (loaded && state.originalEnabled) Graphite.accentText else Graphite.muted
    val hdrValue = if (!loaded) unknown else BracketPlan.onOffLabel(state.hdrOn)
    val hdrColor = if (loaded && state.hdrOn) Graphite.accentText else Graphite.muted
    val evStepValue = if (!loaded) {
        unknown
    } else {
        state.exposureEvStepRaw
            ?.let { BracketPlan.evStepLabel(it) }
            ?.takeIf { it.isNotBlank() }
            ?: unknown
    }
    val evStepColor = if (evStepValue == unknown) Graphite.muted else Graphite.textDim

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    color = badgeTextColor,
                    fontSize = badgeFontSize,
                    lineHeight = badgeFontSize * 1.15f,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = badgeLetterSpacing,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 11.dp, end = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.bracket_mode_eyebrow),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = modeName,
                    color = Graphite.text,
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = modeDesc,
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val syncShape = RoundedCornerShape(13.dp)
            val syncModifier = Modifier
                .clip(syncShape)
                .background(Graphite.surfaceHigh)
                .border(1.dp, Graphite.line, syncShape)
                .padding(horizontal = 9.dp, vertical = 6.dp)
            if (state.connected) {
                Row(
                    modifier = syncModifier,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (syncOk) {
                        BreathingDot(Graphite.ok, 6.dp)
                    } else {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.muted),
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = syncLabel,
                        color = if (syncOk) Graphite.text else Graphite.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            } else {
                Box(modifier = syncModifier) {
                    Text(
                        text = stringResource(R.string.bracket_sync_disconnected),
                        color = Graphite.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Graphite.line),
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusMetaChip(
                label = stringResource(R.string.bracket_meta_original),
                value = originalValue,
                valueColor = originalColor,
                modifier = Modifier.weight(1.15f),
            )
            StatusMetaChip(
                label = stringResource(R.string.bracket_meta_hdr),
                value = hdrValue,
                valueColor = hdrColor,
                modifier = Modifier.weight(0.85f),
            )
            StatusMetaChip(
                label = stringResource(R.string.bracket_meta_ev_step),
                value = evStepValue,
                valueColor = evStepColor,
                valueMono = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatusMetaChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    valueMono: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .height(24.dp)
            .clip(shape)
            .background(Graphite.surfaceHigh.copy(alpha = 0.82f))
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Graphite.muted,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            fontFamily = if (valueMono) FontFamily.Monospace else null,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// =====================================================================
// 包围类型
// =====================================================================

@Composable
private fun BracketTypeSection(
    draftType: BracketType,
    blockReason: BracketBlockReason?,
    onSelect: (BracketType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocked = blockReason != null
    val meta = when (blockReason) {
        BracketBlockReason.MODE -> stringResource(R.string.bracket_type_meta_mode_unavailable)
        BracketBlockReason.HDR -> stringResource(R.string.bracket_type_meta_hdr_unavailable)
        BracketBlockReason.DISCONNECTED,
        BracketBlockReason.READING -> stringResource(R.string.bracket_type_meta_state_unavailable)
        null -> stringResource(R.string.bracket_type_meta_native, BracketPlan.typeToken(draftType))
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.bracket_section_type),
                color = Graphite.text,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = meta,
                color = Graphite.accentText,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.1.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val segShape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(segShape)
                .background(Graphite.track)
                .border(1.dp, Graphite.line, segShape)
                .padding(3.dp),
        ) {
            BracketTypeSegment(
                label = stringResource(R.string.bracket_type_ae),
                selected = draftType == BracketType.AE,
                blocked = blocked,
                onClick = { onSelect(BracketType.AE) },
                modifier = Modifier.weight(0.9f),
            )
            BracketTypeSegment(
                label = stringResource(R.string.bracket_type_wb),
                selected = draftType == BracketType.WB,
                blocked = blocked,
                onClick = { onSelect(BracketType.WB) },
                modifier = Modifier.weight(1f),
            )
            BracketTypeSegment(
                label = stringResource(R.string.bracket_type_adl),
                selected = draftType == BracketType.ADL,
                blocked = blocked,
                onClick = { onSelect(BracketType.ADL) },
                modifier = Modifier.weight(1.35f),
            )
        }
    }
}

@Composable
private fun BracketTypeSegment(
    label: String,
    selected: Boolean,
    blocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(9.dp)
    val background = when {
        selected && !blocked -> Graphite.accent
        selected && blocked -> Graphite.surfaceHigher
        else -> Color.Transparent
    }
    val textColor = when {
        selected && !blocked -> Graphite.accentInk
        selected && blocked -> Graphite.muted
        blocked -> Graphite.muted.copy(alpha = 0.65f)
        else -> Graphite.muted
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !blocked,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

// =====================================================================
// 序列预览
// =====================================================================

@Composable
private fun BracketPreviewCard(
    draft: BracketDraft,
    blocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val glow = Graphite.accent.copy(alpha = 0.16f)
    val items = BracketPlan.previewSequence(draft)
    val compact = items.size >= 7
    val title = stringResource(
        when (draft.type) {
            BracketType.AE -> R.string.bracket_preview_title_ae
            BracketType.WB -> R.string.bracket_preview_title_wb
            BracketType.ADL -> R.string.bracket_preview_title_adl
        },
    )
    val summary = BracketPlan.summaryText(draft)
    val leftLabel = stringResource(
        when (draft.type) {
            BracketType.AE -> R.string.bracket_preview_ae_left
            BracketType.WB -> R.string.bracket_preview_wb_left
            BracketType.ADL -> R.string.bracket_preview_adl_left
        },
    )
    val rightLabel = stringResource(
        when (draft.type) {
            BracketType.AE -> R.string.bracket_preview_ae_right
            BracketType.WB -> R.string.bracket_preview_wb_right
            BracketType.ADL -> R.string.bracket_preview_adl_right
        },
    )
    val modeLabel = when (draft.type) {
        BracketType.AE -> stringResource(
            R.string.bracket_preview_ae_mode,
            BracketPlan.aeOrderLabel(draft.aeOrder),
        )
        BracketType.WB -> stringResource(R.string.bracket_preview_wb_mode, draft.wbStep)
        BracketType.ADL -> stringResource(R.string.bracket_preview_adl_mode)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (blocked) 0.6f else 1f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Graphite.surface)
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glow, Color.Transparent),
                            center = Offset.Zero,
                            radius = size.width * 0.62f,
                        ),
                    )
                }
                .border(1.dp, Graphite.line, shape)
                .padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = Graphite.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = summary,
                    color = Graphite.accentText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp),
            ) {
                items.forEach { item ->
                    BracketPreviewFrame(
                        item = item,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = leftLabel,
                    color = Graphite.muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.1.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = modeLabel,
                    color = Graphite.textDim,
                    fontSize = 9.sp,
                    letterSpacing = 0.1.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )
                Text(
                    text = rightLabel,
                    color = Graphite.muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.1.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun BracketPreviewFrame(
    item: BracketSequenceItem,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (item.isBase) Graphite.accent else Graphite.line
    val borderWidth = if (item.isBase) 1.5.dp else 1.dp
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .clip(shape)
                .background(SceneFrameBase)
                .border(borderWidth, borderColor, shape),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawBracketScene(item)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.shortLabel,
            color = if (item.isBase) Graphite.accentText else Graphite.muted,
            fontSize = 9.sp,
            fontWeight = if (item.isBase) FontWeight.Bold else FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun DrawScope.drawBracketScene(item: BracketSequenceItem) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // 天空渐变
    drawRect(
        brush = Brush.verticalGradient(
            0f to SceneSkyTop,
            0.36f to SceneSkyMid,
            0.54f to SceneSkyDusk,
            0.63f to SceneSunGlow,
            0.70f to SceneHorizon,
            1f to SceneGround,
        ),
    )
    // 落日
    val sun = Offset(w * 0.66f, h * 0.42f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SceneSunHalo.copy(alpha = 0.82f), Color.Transparent),
            center = sun,
            radius = w * 0.30f,
        ),
        radius = w * 0.30f,
        center = sun,
    )
    drawCircle(
        color = SceneSunCore,
        radius = w * 0.085f,
        center = sun,
    )
    // 山体剪影
    val top = h * 0.52f
    val mh = h * 0.48f
    fun point(px: Float, py: Float): Offset = Offset(w * (px / 100f), top + mh * (py / 100f))
    val path = Path().apply {
        val p0 = point(0f, 62f)
        moveTo(p0.x, p0.y)
        val p1 = point(18f, 34f); lineTo(p1.x, p1.y)
        val p2 = point(34f, 56f); lineTo(p2.x, p2.y)
        val p3 = point(52f, 22f); lineTo(p3.x, p3.y)
        val p4 = point(68f, 52f); lineTo(p4.x, p4.y)
        val p5 = point(84f, 32f); lineTo(p5.x, p5.y)
        val p6 = point(100f, 58f); lineTo(p6.x, p6.y)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(SceneMountainTop, SceneMountainBottom),
            startY = top,
            endY = h,
        ),
    )
    // 按包围类型叠加明暗 / 冷暖 / 对比效果
    when (item.kind) {
        BracketType.AE -> {
            val ev = item.evOffset ?: 0.0
            val factor = 2f.pow((ev * 0.45).toFloat())
            if (ev < 0.0) {
                val dim = (1f - factor).coerceIn(0f, 0.78f)
                if (dim > 0f) drawRect(color = SceneDim.copy(alpha = dim))
            } else if (ev > 0.0) {
                val glow = (factor - 1f).coerceIn(0f, 1.2f)
                if (glow > 0f) {
                    drawRect(color = SceneWarmBlown.copy(alpha = (glow * 0.42f).coerceIn(0f, 0.5f)))
                }
            }
        }
        BracketType.WB -> {
            val offset = item.wbOffset ?: 0
            if (offset < 0) {
                val a = (0.10f + 0.16f * abs(offset)).coerceAtMost(0.55f)
                drawRect(color = SceneWbCool.copy(alpha = a))
            } else if (offset > 0) {
                val a = (0.12f + 0.17f * offset).coerceAtMost(0.60f)
                drawRect(color = SceneWbWarm.copy(alpha = a))
            }
        }
        BracketType.ADL -> {
            val strength = adlStrength(item).coerceIn(0f, 4f)
            if (strength > 0f) {
                drawRect(color = Color.White.copy(alpha = (0.025f * strength).coerceAtMost(0.2f)))
            }
            val crisp = ((4f - strength) * 0.015f).coerceIn(0f, 0.1f)
            if (crisp > 0f) drawRect(color = Color.Black.copy(alpha = crisp))
        }
    }
}

private fun adlStrength(item: BracketSequenceItem): Float {
    val label = item.shortLabel.ifBlank { item.label }
    val lower = label.lowercase()
    val byLabel = when {
        label.contains("关闭") || lower.contains("off") -> 0f
        label.contains("极高") || lower.contains("extra") -> 4f
        label.contains("标准") || lower.contains("standard") -> 2f
        label.contains("低") || lower.contains("low") -> 1f
        label.contains("高") || lower.contains("high") -> 3f
        label.contains("自动") || lower.contains("auto") -> 2f
        label.contains("用户") || lower.contains("user") -> 2f
        else -> -1f
    }
    if (byLabel >= 0f) return byLabel
    val level = item.adlLevel ?: 0
    return level.coerceIn(0, 4).toFloat()
}

// =====================================================================
// 包围参数
// =====================================================================

@Composable
private fun buildBracketParams(state: BracketUiState): List<BracketParamSpec> {
    val context = LocalContext.current
    val draft = state.draft
    val blockReason = state.blockReason
    val blocked = blockReason != null
    val tapHint = stringResource(R.string.bracket_hint_tap)
    val blockedHint = when (blockReason) {
        BracketBlockReason.MODE -> stringResource(R.string.bracket_hint_mode_unsupported)
        BracketBlockReason.HDR -> stringResource(R.string.bracket_hint_hdr_conflict)
        BracketBlockReason.DISCONNECTED,
        BracketBlockReason.READING -> stringResource(R.string.bracket_hint_state_unavailable)
        null -> tapHint
    }
    val modeOnlyHint = stringResource(R.string.bracket_hint_m_only)
    val twoShotsHint = stringResource(R.string.bracket_hint_two_shots_only)
    val shotsFmt: (Int) -> String = { count ->
        context.getString(R.string.bracket_value_shots, count)
    }
    val shotLabel = stringResource(R.string.bracket_param_shots)
    val aeStepParamLabel = stringResource(R.string.bracket_param_ae_step)
    val aeOrderParamLabel = stringResource(R.string.bracket_param_ae_order)
    val aeFactorParamLabel = stringResource(R.string.bracket_param_ae_factor)
    val wbStepParamLabel = stringResource(R.string.bracket_param_wb_step)
    val adlStepParamLabel = stringResource(R.string.bracket_param_adl_strength)
    val isM = BracketPlan.isMMode(state.exposureModeRaw, state.userModeRaw)
    val sharedHint = if (blocked) blockedHint else tapHint

    val specs = mutableListOf<BracketParamSpec>()
    when (draft.type) {
        BracketType.AE -> {
            val stepEv = draft.aeStepEv
            val countOptions = BracketPlan.aeCountOptions().map { count ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(count),
                    label = shotsFmt(count),
                    selected = count == draft.aeCount,
                    enabled = BracketPlan.isAeCountEnabled(count, stepEv),
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.AE_COUNT,
                label = shotLabel,
                value = shotsFmt(draft.aeCount),
                valueFontSize = 21.sp,
                locked = blocked,
                hint = sharedHint,
                options = countOptions,
            )

            val aeSteps = BracketPlan.aeSteps(state.exposureEvStepRaw)
            val stepOptions = aeSteps.map { option ->
                BracketPickerOption(
                    value = BracketOptionValue.DoubleValue(option.ev),
                    label = BracketPlan.aeStepLabel(option.ev),
                    selected = abs(option.ev - draft.aeStepEv) < 0.001,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.AE_STEP,
                label = aeStepParamLabel,
                value = BracketPlan.aeStepLabel(draft.aeStepEv),
                valueFontSize = 20.sp,
                locked = blocked,
                hint = sharedHint,
                options = stepOptions,
            )

            val orderOptions = listOf(0, 1).map { order ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(order),
                    label = BracketPlan.aeOrderLabel(order),
                    selected = order == draft.aeOrder,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.AE_ORDER,
                label = aeOrderParamLabel,
                value = BracketPlan.aeOrderLabel(draft.aeOrder),
                valueFontSize = 17.sp,
                locked = blocked,
                hint = sharedHint,
                options = orderOptions,
            )

            val factorLockedByMode = !isM
            val factorValue = if (isM) {
                BracketPlan.factorLabel(draft.aeFactor)
            } else {
                state.cameraChangeFactorRaw
                    ?.toInt()
                    ?.takeIf { it in 0..4 }
                    ?.let { BracketPlan.factorLabel(it) }
                    ?: stringResource(R.string.bracket_value_unknown)
            }
            val factorOptions = BracketPlan.factorOptions().map { factor ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(factor),
                    label = BracketPlan.factorLabel(factor),
                    selected = factor == draft.aeFactor,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.AE_FACTOR,
                label = aeFactorParamLabel,
                value = factorValue,
                valueFontSize = 15.sp,
                locked = blocked || factorLockedByMode,
                hint = when {
                    blocked -> blockedHint
                    factorLockedByMode -> modeOnlyHint
                    else -> tapHint
                },
                options = factorOptions,
            )
        }
        BracketType.WB -> {
            val countOptions = BracketPlan.wbCountOptions().map { count ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(count),
                    label = shotsFmt(count),
                    selected = count == draft.wbCount,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.WB_COUNT,
                label = shotLabel,
                value = shotsFmt(draft.wbCount),
                valueFontSize = 21.sp,
                locked = blocked,
                hint = sharedHint,
                options = countOptions,
            )

            val stepOptions = BracketPlan.wbStepOptions().map { step ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(step),
                    label = BracketPlan.wbStepLabel(step),
                    selected = step == draft.wbStep,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.WB_STEP,
                label = wbStepParamLabel,
                value = BracketPlan.wbStepLabel(draft.wbStep),
                valueFontSize = 20.sp,
                locked = blocked,
                hint = sharedHint,
                options = stepOptions,
            )
        }
        BracketType.ADL -> {
            val shotsOptions = BracketPlan.adlShotsOptions().map { shots ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(shots),
                    label = shotsFmt(shots),
                    selected = shots == draft.adlShots,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.ADL_SHOTS,
                label = shotLabel,
                value = shotsFmt(draft.adlShots),
                valueFontSize = 21.sp,
                locked = blocked,
                hint = sharedHint,
                options = shotsOptions,
            )

            val stepLockedByShots = draft.adlShots != 2
            val stepOptions = BracketPlan.adlStepOptions().map { step ->
                BracketPickerOption(
                    value = BracketOptionValue.IntValue(step),
                    label = BracketPlan.adlStepLabel(step),
                    selected = step == draft.adlStep,
                )
            }
            specs += BracketParamSpec(
                key = BracketParamKey.ADL_STEP,
                label = adlStepParamLabel,
                value = BracketPlan.adlStepLabel(draft.adlStep),
                valueFontSize = 20.sp,
                locked = blocked || stepLockedByShots,
                hint = when {
                    blocked -> blockedHint
                    stepLockedByShots -> twoShotsHint
                    else -> tapHint
                },
                options = stepOptions,
            )
        }
    }
    return specs
}

@Composable
private fun BracketParamsSection(
    blockReason: BracketBlockReason?,
    params: List<BracketParamSpec>,
    onOpen: (BracketParamKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = params.size
    val lockedCount = params.count { it.locked }
    val unlockedCount = total - lockedCount
    val meta = when {
        blockReason != null -> stringResource(
            if (blockReason == BracketBlockReason.MODE) {
                R.string.bracket_params_meta_mode_blocked
            } else {
                R.string.bracket_params_meta_state_blocked
            },
        )
        lockedCount > 0 -> stringResource(
            R.string.bracket_params_meta_mixed,
            unlockedCount,
            lockedCount,
        )
        else -> stringResource(R.string.bracket_params_meta_all_available, unlockedCount)
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.bracket_params_title),
                color = Graphite.text,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = meta,
                color = Graphite.muted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.1.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            params.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    rowItems.forEach { spec ->
                        ParamTile(
                            spec = spec,
                            onClick = { onOpen(spec.key) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ParamTile(
    spec: BracketParamSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val locked = spec.locked
    val background = if (locked) Graphite.track else Graphite.surface
    val borderColor = if (locked) Graphite.line else Graphite.lineStrong
    val valueColor = if (locked) Graphite.muted else Graphite.text
    val labelColor = if (locked) Graphite.muted.copy(alpha = 0.85f) else Graphite.muted
    val hintColor = if (locked) Graphite.muted.copy(alpha = 0.85f) else Graphite.muted
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.985f)
    Box(
        modifier = modifier
            .heightIn(min = 86.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !locked,
                onClick = onClick,
            )
            .padding(12.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = spec.label,
                    color = labelColor,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                if (locked) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = Graphite.muted.copy(alpha = 0.85f),
                        modifier = Modifier.size(12.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Graphite.accentSoft),
                        )
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Graphite.accent),
                        )
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                text = spec.value,
                color = valueColor,
                fontSize = spec.valueFontSize,
                lineHeight = when (spec.valueFontSize) {
                    15.sp -> 19.sp
                    17.sp -> 22.sp
                    20.sp -> 24.sp
                    else -> 25.sp
                },
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = spec.hint,
                color = hintColor,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.05.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// =====================================================================
// 选择面板
// =====================================================================

@Composable
private fun BracketPickerSheet(
    spec: BracketParamSpec,
    onSelect: (BracketOptionValue) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Graphite.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            val sheetInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(Graphite.surface)
                    .border(1.dp, Graphite.line, sheetShape)
                    .clickable(
                        interactionSource = sheetInteraction,
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Graphite.muted.copy(alpha = 0.34f)),
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bracket_sheet_eyebrow, spec.label),
                            color = Graphite.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = spec.value,
                                color = Graphite.text,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = (-0.3).sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.bracket_sheet_current),
                                color = Graphite.muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.2.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    val closeInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Graphite.surfaceHigh)
                            .border(1.dp, Graphite.line, CircleShape)
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = onDismiss,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.bracket_sheet_close),
                            tint = Graphite.muted,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    spec.options.forEach { option ->
                        PickerOptionRow(
                            option = option,
                            onClick = { onSelect(option.value) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.bracket_sheet_hint),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                val doneInteraction = remember { MutableInteractionSource() }
                val doneScale = rememberPressScale(doneInteraction)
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
                            onClick = onDismiss,
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Graphite.accentInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.bracket_sheet_done),
                        color = Graphite.accentInk,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerOptionRow(
    option: BracketPickerOption,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val selected = option.selected && option.enabled
    val background = when {
        selected -> Graphite.accent
        option.enabled -> Graphite.track
        else -> Graphite.surfaceHigh.copy(alpha = 0.5f)
    }
    val borderColor = when {
        selected -> Graphite.accent
        option.enabled -> Graphite.line
        else -> Graphite.line.copy(alpha = 0.6f)
    }
    val textColor = when {
        selected -> Graphite.accentInk
        option.enabled -> Graphite.textDim
        else -> Graphite.muted.copy(alpha = 0.55f)
    }
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.985f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .graphicsLayer {
                val s = if (option.enabled) scale else 1f
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = option.enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = option.label,
            color = textColor,
            fontSize = 14.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

// =====================================================================
// 拍摄选项
// =====================================================================

@Composable
private fun BracketOptionsSection(
    electronicShutter: Boolean,
    enabled: Boolean,
    onElectronicShutterChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.bracket_options_title),
            color = Graphite.text,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        GraphiteCard(Modifier.padding(horizontal = 18.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OptionSwitchRow(
                    title = stringResource(R.string.bracket_opt_eshutter_title),
                    subtitle = stringResource(R.string.bracket_opt_eshutter_sub),
                    checked = electronicShutter,
                    enabled = enabled,
                    onCheckedChange = onElectronicShutterChange,
                )
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
            )
        }
        Spacer(Modifier.width(10.dp))
        GraphiteSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

// =====================================================================
// 提示卡 / 脚注 / 底部 CTA
// =====================================================================

@Composable
private fun TipCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = Graphite.accentText,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(17.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            color = Graphite.muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.05.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Footnote(
    text: String,
    warning: Boolean,
    modifier: Modifier = Modifier,
) {
    val dotColor = if (warning) Graphite.danger else Graphite.ok
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (warning) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = 0.16f)),
                )
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            } else {
                BreathingDot(Graphite.ok, 5.dp)
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = Graphite.muted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.1.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BracketCta(
    state: BracketUiState,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = state.draft
    val reason = state.blockReason
    val enabled = state.canStart
    val label = when {
        enabled -> stringResource(R.string.bracket_cta_start)
        reason == BracketBlockReason.DISCONNECTED -> stringResource(R.string.bracket_cta_disconnected)
        reason == BracketBlockReason.READING -> stringResource(R.string.bracket_cta_reading)
        reason == BracketBlockReason.MODE -> stringResource(R.string.bracket_cta_mode)
        reason == BracketBlockReason.HDR -> stringResource(R.string.bracket_cta_hdr)
        else -> stringResource(R.string.bracket_cta_unavailable)
    }
    val shape = Graphite.buttonShape
    val background = if (enabled) Graphite.accent else Graphite.surfaceHigh
    val foreground = if (enabled) Graphite.accentInk else Graphite.muted
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)

    Column(modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(background)
                .then(if (enabled) Modifier else Modifier.border(1.dp, Graphite.line, shape))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onStart,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BracketGlyph(
                    color = foreground,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = foreground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        if (enabled) {
            val count = BracketPlan.activeCount(draft)
            Text(
                text = stringResource(
                    R.string.bracket_cta_meta,
                    count,
                    BracketPlan.estimateSeconds(count),
                ),
                color = Graphite.muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.15.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val promptRes = when (reason) {
                BracketBlockReason.DISCONNECTED -> R.string.bracket_cta_meta_disconnected
                BracketBlockReason.READING -> R.string.bracket_cta_meta_reading
                BracketBlockReason.MODE -> R.string.bracket_cta_meta_mode
                BracketBlockReason.HDR -> R.string.bracket_cta_meta_hdr
                null -> R.string.bracket_cta_meta_reading
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(promptRes),
                    color = Graphite.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    Modifier
                        .size(2.5.dp)
                        .clip(CircleShape)
                        .background(Graphite.muted.copy(alpha = 0.7f)),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.bracket_cta_meta_unavailable),
                    color = Graphite.danger,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BracketGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.20f
        val radius = CornerRadius(barW * 0.35f, barW * 0.35f)
        drawRoundRect(
            color = color.copy(alpha = 0.42f),
            topLeft = Offset(w * 0.12f, h * 0.32f),
            size = Size(barW, h * 0.42f),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.40f, h * 0.18f),
            size = Size(barW, h * 0.64f),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color.copy(alpha = 0.66f),
            topLeft = Offset(w * 0.68f, h * 0.32f),
            size = Size(barW, h * 0.42f),
            cornerRadius = radius,
        )
    }
}
