package com.niconn.tools

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.niconn.app.ConnectionViewModel
import com.niconn.app.Graphite
import com.niconn.app.Motion
import com.niconn.app.R
import com.niconn.app.rememberPressScale
import com.niconn.service.AppSettingsStore
import com.niconn.service.CameraDetails
import com.niconn.service.ConnectionState
import com.niconn.interval.AppIntervalRunningScreen
import com.niconn.interval.IntervalMode
import com.niconn.interval.IntervalShootingHeroArt
import com.niconn.interval.IntervalShootingRunningScreen
import com.niconn.interval.IntervalShootingSetupScreen
import com.niconn.interval.IntervalShootingViewModel
import com.niconn.tools.dof.DepthOfFieldScreen
import com.niconn.tools.fov.FieldOfViewScreen
import com.niconn.tools.nd.NdLongExposureScreen
import com.niconn.tools.storage.StorageEstimatorScreen

private enum class ToolsRoute {
    HUB,
    INTERVAL_SETUP,
    INTERVAL_RUNNING,
    ND,
    DOF,
    FOV,
    STORAGE,
}

/**
 * 底部「工具」Tab：实用功能首页 → 间隔拍摄设置页 → 拍摄进行中页。
 * 子页面通过 [onImmersiveChanged] 隐藏底部导航栏，形成独立的拍摄流程。
 */
@Composable
fun ToolsScreen(
    connectionViewModel: ConnectionViewModel,
    settings: AppSettingsStore,
    onImmersiveChanged: (Boolean) -> Unit = {},
    onGoConnect: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val shootingViewModel: IntervalShootingViewModel = viewModel {
        IntervalShootingViewModel(
            appContext = appContext,
            getSession = { connectionViewModel.liveSession },
            getDetails = { (connectionViewModel.state.value as? ConnectionState.Session)?.details },
        )
    }
    val connectionState by connectionViewModel.state.collectAsState()
    val connected = connectionState is ConnectionState.Session
    val details = (connectionState as? ConnectionState.Session)?.details
    val intervalMode by shootingViewModel.mode.collectAsState()
    var route by rememberSaveable { mutableStateOf(ToolsRoute.HUB) }
    val routeStates = rememberSaveableStateHolder()

    // 路由与底部导航显隐在同一帧触发，避免先换页、下一帧才收起/展开导航栏造成跳动
    val navigate: (ToolsRoute) -> Unit = { target ->
        if (target != route) {
            onImmersiveChanged(target != ToolsRoute.HUB)
            route = target
        }
    }
    // 从工具子页面去连接页：同一帧恢复底部导航并切 Tab，让两者一起做过渡
    val goConnect: () -> Unit = {
        onImmersiveChanged(false)
        onGoConnect()
    }

    // 进程被杀后恢复：ViewModel 里没有正在进行的拍摄时，不直接停在运行页
    LaunchedEffect(Unit) {
        if (route == ToolsRoute.INTERVAL_RUNNING && !shootingViewModel.hasRun()) {
            onImmersiveChanged(true)
            route = ToolsRoute.INTERVAL_SETUP
        }
    }

    // 初始 / 状态恢复时同步底部导航显隐（正常跳转已在 navigate 中同步触发）
    LaunchedEffect(route) { onImmersiveChanged(route != ToolsRoute.HUB) }
    DisposableEffect(Unit) {
        onDispose { onImmersiveChanged(false) }
    }

    // 运行中相机连接断开：
    // - 相机内置模式可能仍在相机内继续拍摄：保留运行页提示「相机可能仍在拍摄」；
    // - App 控制模式由 App 逐张触发，断开即停止并回到设置页提示。
    val wasConnected = remember { mutableStateOf(connected) }
    LaunchedEffect(connected, route, intervalMode) {
        if (wasConnected.value && !connected && route == ToolsRoute.INTERVAL_RUNNING) {
            if (intervalMode == IntervalMode.CAMERA_BUILT_IN) {
                shootingViewModel.onCameraDisconnected()
                Toast.makeText(
                    context,
                    context.getString(R.string.intv_disconnected_toast),
                    Toast.LENGTH_LONG,
                ).show()
            } else {
                val shots = shootingViewModel.appProgress.value.shotsTaken
                shootingViewModel.abortAppForDisconnect()
                navigate(ToolsRoute.INTERVAL_SETUP)
                Toast.makeText(
                    context,
                    context.getString(R.string.tools_app_disconnected_toast, shots),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
        wasConnected.value = connected
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            // iOS 式不透明推入 / 推出：前进时新页从右侧整屏推入，旧页向左让出 1/3 屏；
            // 返回时旧页向右整屏退出，上一页从左侧 1/3 屏归位。全程不叠透明层，不会闪。
            if (forward) {
                slideInHorizontally(
                    animationSpec = tween(320, easing = Motion.easeOut),
                ) { it }.togetherWith(
                    slideOutHorizontally(
                        animationSpec = tween(320, easing = Motion.easeOut),
                    ) { -it / 3 },
                )
            } else {
                slideInHorizontally(
                    animationSpec = tween(320, easing = Motion.easeOut),
                ) { -it / 3 }.togetherWith(
                    slideOutHorizontally(
                        animationSpec = tween(320, easing = Motion.easeOut),
                    ) { it },
                )
            }
        },
        label = "toolsRoute",
        modifier = Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .clipToBounds(),
    ) { current ->
        // 按路由保存滚动位置等状态：从设置页返回时实用功能页停在原位，不再重建闪一下
        routeStates.SaveableStateProvider(current.name) {
            when (current) {
                ToolsRoute.HUB -> ToolsHubScreen(
                    connected = connected,
                    details = details,
                    onOpenIntervalShooting = { navigate(ToolsRoute.INTERVAL_SETUP) },
                    onOpenTool = { target -> navigate(target) },
                    onGoConnect = goConnect,
                )
                ToolsRoute.INTERVAL_SETUP -> IntervalShootingSetupScreen(
                    viewModel = shootingViewModel,
                    connected = connected,
                    details = details,
                    onBack = { navigate(ToolsRoute.HUB) },
                    onGoConnect = goConnect,
                    onStarted = { navigate(ToolsRoute.INTERVAL_RUNNING) },
                )
                ToolsRoute.INTERVAL_RUNNING -> if (intervalMode == IntervalMode.APP_CONTROLLED) {
                    AppIntervalRunningScreen(
                        viewModel = shootingViewModel,
                        cameraName = shortCameraName(details?.model),
                        onExitToSetup = { navigate(ToolsRoute.INTERVAL_SETUP) },
                    )
                } else {
                    IntervalShootingRunningScreen(
                        viewModel = shootingViewModel,
                        cameraName = shortCameraName(details?.model),
                        onExitToSetup = { navigate(ToolsRoute.INTERVAL_SETUP) },
                    )
                }
                ToolsRoute.ND -> NdLongExposureScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.DOF -> DepthOfFieldScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.FOV -> FieldOfViewScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.STORAGE -> StorageEstimatorScreen(
                    cameraDetails = if (connected) details else null,
                    onBack = { navigate(ToolsRoute.HUB) },
                )
            }
        }
    }
}

/** 相机型号去掉品牌前缀，用于状态胶囊（Nikon Z50II → Z50II）。 */
internal fun shortCameraName(model: String?): String? =
    model?.trim()?.takeIf { it.isNotEmpty() }?.removePrefix("Nikon ")?.trim()?.takeIf { it.isNotEmpty() }

@Composable
internal fun CameraStatusPill(
    connected: Boolean,
    details: CameraDetails?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val cameraName = shortCameraName(details?.model) ?: stringResource(R.string.tools_camera_fallback)
    val text = if (connected) {
        stringResource(R.string.tools_connected_pill, cameraName)
    } else {
        stringResource(R.string.tools_disconnected_pill)
    }
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = onClick != null,
                onClick = { onClick?.invoke() },
            )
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
            text = text,
            color = Graphite.textDim,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ToolsHubScreen(
    connected: Boolean,
    details: CameraDetails?,
    onOpenIntervalShooting: () -> Unit,
    onOpenTool: (ToolsRoute) -> Unit,
    onGoConnect: () -> Unit,
) {
    val context = LocalContext.current
    val cameraName = shortCameraName(details?.model)
    val eyebrow = "TOOLBOX  /  ${cameraName?.uppercase() ?: "NIKON"}"
    val plannedLabel = stringResource(R.string.tools_planned)
    val plannedToast = { title: String ->
        Toast.makeText(context, context.getString(R.string.tools_planned_toast, title), Toast.LENGTH_SHORT).show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Graphite.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)) {
            Text(
                text = eyebrow,
                color = Graphite.accentText,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.8.sp,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.tools_title),
                    color = Graphite.text,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.weight(1f))
                CameraStatusPill(
                    connected = connected,
                    details = details,
                    onClick = if (connected) null else onGoConnect,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.tools_subtitle),
                color = Graphite.muted,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(14.dp))

        // 主推：间隔拍摄
        Box(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF0A1529))
                .border(1.dp, Graphite.line, RoundedCornerShape(26.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenIntervalShooting,
                ),
        ) {
            IntervalShootingHeroArt(Modifier.matchParentSize())
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Graphite.accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.tools_featured_badge),
                    color = Graphite.accentInk,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, end = 64.dp, bottom = 14.dp),
            ) {
                Text(
                    text = stringResource(R.string.tools_interval_title),
                    color = Color.White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp,
                )
                Text(
                    text = stringResource(R.string.tools_interval_sub),
                    color = Color.White.copy(alpha = 0.74f),
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = Color(0xFFF2B64C),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.tools_interval_summary),
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 14.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Graphite.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = Graphite.accentInk,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        ToolsSectionHeader(stringResource(R.string.tools_section_calc), trailing = null)
        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolGridCard(
                    title = stringResource(R.string.tool_nd_title),
                    desc = stringResource(R.string.tool_nd_sub),
                    planned = false,
                    plannedLabel = plannedLabel,
                    onClick = { onOpenTool(ToolsRoute.ND) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "ND",
                        color = Graphite.accentText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                ToolGridCard(
                    title = stringResource(R.string.tool_dof_title),
                    desc = stringResource(R.string.tool_dof_sub),
                    planned = false,
                    plannedLabel = plannedLabel,
                    onClick = { onOpenTool(ToolsRoute.DOF) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.CenterFocusStrong,
                        contentDescription = null,
                        tint = Graphite.accentText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolGridCard(
                    title = stringResource(R.string.tool_fov_title),
                    desc = stringResource(R.string.tool_fov_sub),
                    planned = false,
                    plannedLabel = plannedLabel,
                    onClick = { onOpenTool(ToolsRoute.FOV) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "1.5×",
                        color = Graphite.accentText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                ToolGridCard(
                    title = stringResource(R.string.tool_storage_title),
                    desc = stringResource(R.string.tool_storage_sub),
                    planned = false,
                    plannedLabel = plannedLabel,
                    onClick = { onOpenTool(ToolsRoute.STORAGE) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Outlined.SdCard,
                        contentDescription = null,
                        tint = Graphite.accentText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        ToolsSectionHeader(stringResource(R.string.tools_section_aid), plannedLabel)
        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlannedToolRow(
                title = stringResource(R.string.tool_bulb_title),
                desc = stringResource(R.string.tool_bulb_sub),
                plannedLabel = plannedLabel,
                onClick = { plannedToast(context.getString(R.string.tool_bulb_title)) },
            ) {
                Icon(
                    Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = Graphite.accentText,
                    modifier = Modifier.size(20.dp),
                )
            }
            PlannedToolRow(
                title = stringResource(R.string.tool_level_title),
                desc = stringResource(R.string.tool_level_sub),
                plannedLabel = plannedLabel,
                onClick = { plannedToast(context.getString(R.string.tool_level_title)) },
            ) {
                LevelGlyph(color = Graphite.accentText, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ToolsSectionHeader(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Graphite.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        if (trailing != null) {
            Text(
                text = trailing,
                color = Graphite.muted,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
            )
        }
    }
}

@Composable
private fun ToolGridCard(
    title: String,
    desc: String,
    planned: Boolean,
    plannedLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.97f)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(112.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Graphite.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { icon() }
                Spacer(Modifier.weight(1f))
                if (planned) {
                    PlannedBadge(plannedLabel)
                } else {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Graphite.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = Graphite.accentText,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = desc,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlannedToolRow(
    title: String,
    desc: String,
    plannedLabel: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(shape)
            .background(Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Graphite.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Graphite.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = desc,
                color = Graphite.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        PlannedBadge(plannedLabel)
    }
}

@Composable
private fun PlannedBadge(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Graphite.surfaceHigh)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = Graphite.muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun LevelGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.30f),
            size = Size(w * 0.84f, h * 0.40f),
            cornerRadius = CornerRadius(h * 0.16f, h * 0.16f),
            style = Stroke(stroke),
        )
        drawLine(
            color = color.copy(alpha = 0.55f),
            start = Offset(w * 0.22f, h * 0.50f),
            end = Offset(w * 0.78f, h * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(color = color, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.50f))
    }
}
