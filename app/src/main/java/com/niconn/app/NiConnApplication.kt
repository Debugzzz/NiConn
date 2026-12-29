package com.niconn.app

import android.app.Application
import com.niconn.discovery.NsdCameraDiscovery
import com.niconn.protocol.PtpIpSession
import com.niconn.service.AppSettingsStore
import com.niconn.service.CameraService
import com.niconn.service.ClientIdentityStore
import com.niconn.service.ConnectionKeepAliveService
import com.niconn.service.ConnectionState
import com.niconn.service.SavedCameraStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 进程级持有相机服务与设置：
 * Activity 因后台回收 / 配置变化重建时，PTP/IP 会话与已连接状态不会随之丢失，
 * 配合 ConnectionKeepAliveService 可在后台保持连接。
 */
class NiConnApplication : Application() {
    val settings: AppSettingsStore by lazy { AppSettingsStore(this) }
    val savedCameraStore: SavedCameraStore by lazy { SavedCameraStore(this) }
    val cameraService: CameraService by lazy {
        CameraService(
            discovery = NsdCameraDiscovery(this),
            sessionFactory = { PtpIpSession() },
            identity = ClientIdentityStore(this).getOrCreate(),
        )
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        // 连接状态 / 保活设置变化时统一管理前台保活服务；
        // 放在 Application 层，Activity 被回收时也能在断线后停止服务。
        appScope.launch {
            combine(cameraService.state, settings.backgroundKeepAlive) { state, enabled ->
                (state as? ConnectionState.Session) to enabled
            }.collect { (session, enabled) ->
                if (session != null && enabled) {
                    val name = session.details.model ?: session.camera.instanceName
                    ConnectionKeepAliveService.start(this@NiConnApplication, name)
                } else {
                    ConnectionKeepAliveService.stop(this@NiConnApplication)
                }
            }
        }
    }
}
