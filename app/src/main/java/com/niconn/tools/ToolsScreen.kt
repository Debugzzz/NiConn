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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.niconn.app.BreathingDot
import com.niconn.app.ConnectionViewModel
import com.niconn.app.Graphite
import com.niconn.app.LocalGraphite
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
import com.niconn.tools.bracket.BracketHubSummary
import com.niconn.tools.bracket.BracketScreen
import com.niconn.tools.bracket.BracketUiState
import com.niconn.tools.bracket.BracketViewModel
import com.niconn.tools.bulb.BulbTimerScreen
import com.niconn.tools.bulb.BulbTimerViewModel
import com.niconn.tools.dof.DepthOfFieldScreen
import com.niconn.tools.fov.FieldOfViewScreen
import com.niconn.tools.level.LevelScreen
import com.niconn.tools.level.LevelViewModel
import com.niconn.tools.nd.NdLongExposureScreen
import com.niconn.tools.params.CameraParamsScreen
import com.niconn.tools.params.CameraParamsViewModel
import com.niconn.tools.params.ParamsHubSummary
import com.niconn.tools.params.ParamsUiState
import com.niconn.tools.storage.StorageEstimatorScreen

private enum class ToolsRoute {
    HUB,
    PARAMS,
    INTERVAL_SETUP,
    INTERVAL_RUNNING,
    BRACKET,
    ND,
    DOF,
    FOV,
    STORAGE,
    BULB,
    LEVEL,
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
    val bulbTimerViewModel: BulbTimerViewModel = viewModel {
        BulbTimerViewModel(
            appContext = appContext,
            getSession = { connectionViewModel.liveSession },
        )
    }
    val levelViewModel: LevelViewModel = viewModel {
        LevelViewModel(getSession = { connectionViewModel.liveSession })
    }
    val bracketViewModel: BracketViewModel = viewModel {
        BracketViewModel(getSession = { connectionViewModel.liveSession })
    }
    val paramsViewModel: CameraParamsViewModel = viewModel {
        CameraParamsViewModel(getSession = { connectionViewModel.liveSession })
    }
    val connectionState by connectionViewModel.state.collectAsState()
    val bracketState by bracketViewModel.state.collectAsState()
    val paramsState by paramsViewModel.state.collectAsState()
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
    // 工具页存活期间驱动自动包围状态轮询；离开工具页仅停止轮询，不中断进行中的拍摄（配置变化 / 旋转可继续）
    DisposableEffect(Unit) {
        bracketViewModel.start()
        onDispose { bracketViewModel.stopPolling() }
    }
    // 仅在工具首页 / 自动包围页且已连接时轮询，避免与其他工具抢 PTP 会话
    LaunchedEffect(route, connected) {
        if (connected && (route == ToolsRoute.HUB || route == ToolsRoute.BRACKET)) {
            bracketViewModel.start()
        } else {
            bracketViewModel.stopPolling()
        }
    }
    // 参数设置：仅在工具首页 / 参数页且已连接时同步，避免与其他相机工具抢 PTP 会话
    LaunchedEffect(route, connected) {
        if (connected && (route == ToolsRoute.HUB || route == ToolsRoute.PARAMS)) {
            paramsViewModel.start()
        } else {
            paramsViewModel.stop()
            if (!connected) paramsViewModel.markDisconnected()
        }
    }
    DisposableEffect(Unit) {
        onDispose { paramsViewModel.stop() }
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
                    paramsState = paramsState,
                    bracketState = bracketState,
                    onOpenParams = { navigate(ToolsRoute.PARAMS) },
                    onOpenIntervalShooting = { navigate(ToolsRoute.INTERVAL_SETUP) },
                    onOpenBracket = { navigate(ToolsRoute.BRACKET) },
                    onOpenTool = { target -> navigate(target) },
                    onGoConnect = goConnect,
                )
                ToolsRoute.PARAMS -> CameraParamsScreen(
                    viewModel = paramsViewModel,
                    onBack = { navigate(ToolsRoute.HUB) },
                    cameraModel = details?.model,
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
                ToolsRoute.BRACKET -> BracketScreen(
                    viewModel = bracketViewModel,
                    onBack = { navigate(ToolsRoute.HUB) },
                    onGoConnect = goConnect,
                    cameraName = shortCameraName(details?.model),
                )
                ToolsRoute.ND -> NdLongExposureScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.DOF -> DepthOfFieldScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.FOV -> FieldOfViewScreen(onBack = { navigate(ToolsRoute.HUB) })
                ToolsRoute.STORAGE -> StorageEstimatorScreen(
                    cameraDetails = if (connected) details else null,
                    onBack = { navigate(ToolsRoute.HUB) },
                )
                ToolsRoute.BULB -> BulbTimerScreen(
                    viewModel = bulbTimerViewModel,
                    onBack = { navigate(ToolsRoute.HUB) },
                )
                ToolsRoute.LEVEL -> LevelScreen(
                    viewModel = levelViewModel,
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
        if (connected) {
            BreathingDot(Graphite.ok, 6.dp)
        } else {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Graphite.muted),
            )
        }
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
    paramsState: ParamsUiState,
    bracketState: BracketUiState,
    onOpenParams: () -> Unit,
    onOpenIntervalShooting: () -> Unit,
    onOpenBracket: () -> Unit,
    onOpenTool: (ToolsRoute) -> Unit,
    onGoConnect: () -> Unit,
) {
    val cameraName = shortCameraName(details?.model)
    val eyebrow = "TOOLBOX  /  ${cameraName?.uppercase() ?: "NIKON"}"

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

        ParamsHubSummary(
            state = paramsState,
            onClick = onOpenParams,
        )

        Spacer(Modifier.height(12.dp))

        // 主推：间隔拍摄
        IntervalShootingHubCard(
            dark = LocalGraphite.current.isDark,
            onClick = onOpenIntervalShooting,
        )

        Spacer(Modifier.height(12.dp))

        BracketHubSummary(
            state = bracketState,
            onClick = onOpenBracket,
        )

        ToolsSectionHeader(stringResource(R.string.tools_section_calc), trailing = null)
        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolGridCard(
                    title = stringResource(R.string.tool_nd_title),
                    desc = stringResource(R.string.tool_nd_sub),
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

        ToolsSectionHeader(stringResource(R.string.tools_section_aid))
        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ToolRow(
                title = stringResource(R.string.tool_bulb_title),
                desc = stringResource(R.string.tool_bulb_sub),
                onClick = { onOpenTool(ToolsRoute.BULB) },
            ) {
                Icon(
                    Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = Graphite.accentText,
                    modifier = Modifier.size(20.dp),
                )
            }
            ToolRow(
                title = stringResource(R.string.tool_level_title),
                desc = stringResource(R.string.tool_level_sub),
                onClick = { onOpenTool(ToolsRoute.LEVEL) },
            ) {
                LevelGlyph(color = Graphite.accentText, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * 工具页「间隔拍摄」主推卡：
 * 沿用参数设置摘要卡的设计语言（44dp 琥珀图标块 / 标题 + 副标题 / 右上角圆箭头 / 分隔线 / 底部摘要），
 * 深色模式保留原深蓝主视觉背景，浅色模式切换为暖白浅色背景。
 */
@Composable
private fun IntervalShootingHubCard(
    dark: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.985f)
    val titleColor = if (dark) Color.White else Graphite.text
    val eyebrowColor = if (dark) Color.White.copy(alpha = 0.60f) else Graphite.muted
    val descColor = if (dark) Color.White.copy(alpha = 0.74f) else Graphite.muted
    val summaryColor = if (dark) Color.White.copy(alpha = 0.88f) else Graphite.textDim
    val summaryIconColor = if (dark) Color(0xFFF2B64C) else Graphite.accentText
    val dividerColor = if (dark) Color.White.copy(alpha = 0.12f) else Graphite.line

    Box(
        modifier = Modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (dark) Color(0xFF0A1529) else Graphite.surface)
            .border(1.dp, Graphite.line, shape)
            .semantics(mergeDescendants = true) {}
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        IntervalShootingHeroArt(Modifier.matchParentSize(), light = !dark)
        Column(
            Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Graphite.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = Graphite.accentInk,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tools_interval_eyebrow),
                        color = eyebrowColor,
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
                        text = stringResource(R.string.tools_interval_title),
                        color = titleColor,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.tools_interval_sub),
                        color = descColor,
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
                        .background(Graphite.accentSoft)
                        .border(1.dp, Graphite.accentLine.copy(alpha = 0.46f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = Graphite.accentText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(dividerColor),
            )
            Spacer(Modifier.height(10.dp))

            // 与参数设置 / 自动包围摘要卡的读数区同高，保证三张卡片尺寸一致
            Row(
                modifier = Modifier.height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = summaryIconColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.tools_interval_summary),
                    color = summaryColor,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IntervalPill(
                    text = stringResource(R.string.tools_interval_pill_app),
                    modifier = Modifier.weight(1f),
                )
                IntervalPill(
                    text = stringResource(R.string.tools_interval_pill_camera),
                    modifier = Modifier.weight(1f),
                )
                IntervalPill(
                    text = stringResource(R.string.tools_interval_pill_mode),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun IntervalPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(Graphite.surfaceHigh.copy(alpha = 0.82f))
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = Graphite.textDim,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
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
private fun ToolRow(
    title: String,
    desc: String,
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
