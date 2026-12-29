package com.niconn.tools.bracket

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * 自动包围工具页包装：按 VM phase 在设置页与运行页之间切换。
 * 轮询与清理生命周期由 ToolsScreen 管理，这里不重复 stop。
 */
@Composable
fun BracketScreen(
    viewModel: BracketViewModel,
    onBack: () -> Unit,
    onGoConnect: () -> Unit = {},
    cameraName: String? = null,
) {
    val state by viewModel.state.collectAsState()
    if (state.phase == BracketPhase.IDLE) {
        BracketSetupScreen(viewModel = viewModel, onBack = onBack, onGoConnect = onGoConnect)
    } else {
        BracketRunningScreen(viewModel = viewModel, cameraName = cameraName)
    }
}
