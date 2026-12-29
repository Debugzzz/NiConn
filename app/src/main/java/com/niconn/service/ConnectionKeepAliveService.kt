package com.niconn.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.niconn.AppLog
import com.niconn.app.AppLanguage
import com.niconn.app.MainActivity
import com.niconn.app.R

/**
 * 连接相机期间的后台保活前台服务：
 * - 常驻通知 + 前台服务优先级：避免切到后台后进程被系统冻结 / 回收；
 * - PARTIAL_WAKE_LOCK：保持 CPU 运行，PTP/IP 心跳协程按时发送；
 * - WifiLock（WIFI_MODE_FULL_HIGH_PERF）：避免锁屏 / 后台时 Wi-Fi 进入省电休眠导致断连。
 *
 * 仅在已连接相机且设置「后台保活」开启时由界面启动；断开连接或关闭设置后停止。
 */
class ConnectionKeepAliveService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var cameraName: String? = null
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                cameraName = intent.getStringExtra(EXTRA_CAMERA_NAME)?.takeIf { it.isNotBlank() }
                acquireLocks()
                val notification = buildNotification(cameraName)
                if (Build.VERSION.SDK_INT >= 34) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                AppLog.d(TAG, "keep-alive started camera=$cameraName")
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        releaseLocks()
        AppLog.d(TAG, "keep-alive stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLanguage.tr("后台保活", "Background keep-alive"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = AppLanguage.tr(
                "连接相机时保持 Wi-Fi 与相机会话的后台服务",
                "Background service that keeps the Wi-Fi camera connection alive",
            )
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(cameraName: String?): Notification {
        val title = AppLanguage.tr("NiConn 正在后台保持连接", "NiConn keeping camera connection")
        val text = if (cameraName != null) {
            String.format(
                AppLanguage.tr("与 %s 的相机连接保持中", "Camera connection to %s is kept alive"),
                cameraName,
            )
        } else {
            AppLanguage.tr(
                "相机连接保持中，锁屏或切到后台不会断开",
                "Camera connection is kept alive in background",
            )
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        if (wakeLock?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NiConn:ConnectionKeepAlive")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
                    .onFailure { AppLog.d(TAG, "wake lock acquire failed: ${it.message}") }
            }
        }
        if (wifiLock?.isHeld != true) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val lock = wm.createWifiLock(
                        WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                        "NiConn:ConnectionKeepAlive",
                    )
                    lock.setReferenceCounted(false)
                    lock.acquire()
                    wifiLock = lock
                }.onFailure {
                    AppLog.d(TAG, "wifi lock acquire failed: ${it.message}")
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { wifiLock?.let { if (it.isHeld) it.release() } }
        wifiLock = null
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseLocks()
    }

    companion object {
        private const val TAG = "KEEPALIVE"
        private const val CHANNEL_ID = "niconn_connection_keep_alive"
        private const val NOTIFICATION_ID = 4210
        private const val ACTION_START = "com.niconn.app.keepalive.START"
        private const val ACTION_STOP = "com.niconn.app.keepalive.STOP"
        private const val EXTRA_CAMERA_NAME = "camera_name"

        @Volatile
        private var instance: ConnectionKeepAliveService? = null

        fun start(context: Context, cameraName: String? = null) {
            val intent = Intent(context, ConnectionKeepAliveService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CAMERA_NAME, cameraName)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { AppLog.d(TAG, "start failed: ${it.message}") }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ConnectionKeepAliveService::class.java)) }
        }
    }
}
