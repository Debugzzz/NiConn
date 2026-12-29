package com.niconn.interval

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.niconn.app.AppLanguage
import com.niconn.app.MainActivity
import com.niconn.app.R
import com.niconn.service.AppIntervalPlan

/**
 * 间隔拍摄前台监控服务：
 * - 保活 + 常驻通知 + PARTIAL_WAKE_LOCK，保证锁屏 / 切后台后仍能接收相机状态与完成事件；
 * - 拍摄本身由相机内置间隔拍摄执行，手机断连不影响相机；
 * - 不设置 START_STICKY，进程被杀后不自动重启。
 */
class IntervalShootingService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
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
            ACTION_START, ACTION_UPDATE -> {
                val shots = intent.getIntExtra(EXTRA_SHOTS, 0)
                val total = intent.getIntExtra(EXTRA_TOTAL, 0)
                val phaseName = intent.getStringExtra(EXTRA_PHASE) ?: "SHOOTING"
                val nextMs = intent.getLongExtra(EXTRA_NEXT_MS, 0L)
                acquireWakeLock()
                val notification = buildNotification(shots, total, phaseName, nextMs)
                if (Build.VERSION.SDK_INT >= 34) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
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
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateNotification(shots: Int, total: Int, phaseName: String, nextMs: Long) {
        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, buildNotification(shots, total, phaseName, nextMs))
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLanguage.tr("间隔拍摄", "Interval Shooting"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = AppLanguage.tr(
                "间隔拍摄进行中的常驻通知",
                "Ongoing notification while interval shooting is running",
            )
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(shots: Int, total: Int, phaseName: String, nextMs: Long): Notification {
        val stopping = phaseName == "STOPPING"
        val paused = phaseName == "PAUSED"
        val title = when {
            stopping -> AppLanguage.tr("正在停止间隔拍摄", "Stopping interval shooting")
            paused -> AppLanguage.tr("间隔拍摄已暂停", "Interval shooting paused")
            else -> AppLanguage.tr("间隔拍摄进行中", "Interval shooting running")
        }
        val showNext = phaseName == "WAITING" && nextMs > 0L
        val text = when {
            stopping -> AppLanguage.tr("正在向相机发送停止指令", "Sending stop command to the camera")
            paused && total > 0 -> String.format(
                AppLanguage.tr(
                    "已拍摄 %d / %d 张 · 点击继续",
                    "%d / %d shots captured · tap to resume",
                ),
                shots.coerceAtLeast(0),
                total,
            )
            showNext -> String.format(
                AppLanguage.tr(
                    "已拍摄 %d / %d 张 · 下一张 %s 秒",
                    "%d / %d shots captured · next in %s s",
                ),
                shots.coerceAtLeast(0),
                total,
                AppIntervalPlan.formatCountdown(nextMs),
            )
            total > 0 -> String.format(
                AppLanguage.tr("已拍摄 %d / %d 张", "%d / %d shots captured"),
                shots.coerceAtLeast(0),
                total,
            )
            shots > 0 -> String.format(
                AppLanguage.tr("已拍摄 %d 张", "%d shots captured"),
                shots,
            )
            else -> AppLanguage.tr(
                "相机正在执行间隔拍摄，进度可在 App 中查看",
                "Camera is interval shooting; view progress in the app",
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
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NiConn:IntervalShooting").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        wakeLock = null
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        releaseWakeLock()
    }

    companion object {
        private const val CHANNEL_ID = "niconn_interval_shooting"
        private const val NOTIFICATION_ID = 4208
        private const val ACTION_START = "com.niconn.app.interval.START"
        private const val ACTION_UPDATE = "com.niconn.app.interval.UPDATE"
        private const val ACTION_STOP = "com.niconn.app.interval.STOP"
        private const val EXTRA_SHOTS = "shots"
        private const val EXTRA_TOTAL = "total"
        private const val EXTRA_PHASE = "phase"
        private const val EXTRA_NEXT_MS = "next_ms"

        @Volatile
        private var instance: IntervalShootingService? = null

        fun start(context: Context, shots: Int, total: Int, phaseName: String, nextMs: Long = 0L) {
            send(context, ACTION_START, shots, total, phaseName, nextMs)
        }

        fun update(context: Context, shots: Int, total: Int, phaseName: String, nextMs: Long = 0L) {
            val service = instance
            if (service != null) {
                service.updateNotification(shots, total, phaseName, nextMs)
            } else {
                send(context, ACTION_START, shots, total, phaseName, nextMs)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, IntervalShootingService::class.java)) }
        }

        private fun send(context: Context, action: String, shots: Int, total: Int, phaseName: String, nextMs: Long) {
            val intent = Intent(context, IntervalShootingService::class.java)
                .setAction(action)
                .putExtra(EXTRA_SHOTS, shots)
                .putExtra(EXTRA_TOTAL, total)
                .putExtra(EXTRA_PHASE, phaseName)
                .putExtra(EXTRA_NEXT_MS, nextMs)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { com.niconn.AppLog.d("INTERVAL", "service $action failed: ${it.message}") }
        }
    }
}
