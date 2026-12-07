package com.example.zbcardemo.systemui.statusbar

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.activity.systemui_lab_activity.SystemUiLabActivity
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.systemui.EnergyText

/**
 * Lesson 2：常驻通知（模拟 SystemUI 状态栏图标）。
 *
 * SystemUI 的状态栏图标本质是"常驻进程里的低打扰实时视图"，
 * 这里用"前台服务 + IMPORTANCE_LOW + setOnlyAlertOnce"复刻同一形态：
 * - 通知随 CarEnergyMonitor 回调实时刷新（对应状态栏电量图标刷新）；
 * - 点击通知打开实验室（对应点击状态栏图标打开面板）；
 * - 通知上的"停止"按钮 = 通知栏上的快捷操作。
 *
 * Android 14+ 注意：前台服务必须声明类型，这里用 specialUse + manifest property。
 */
class EnergyStatusService : Service() {

    private var energyMonitor: CarEnergyMonitor? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopStatus()
            else -> startStatus()
        }
        return START_NOT_STICKY
    }

    private fun startStatus() {
        isRunning = true
        // specialUse 前台服务：显式传类型，避免 Android 14 直接抛 MissingForegroundServiceTypeException
        startForeground(
            NOTIFICATION_ID,
            buildNotification(getString(R.string.sysui_notification_loading)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )

        val monitor = energyMonitor ?: CarEnergyMonitor(AutomotiveEnergySource(this))
            .also { energyMonitor = it }
        val started = monitor.start(ContextCompat.getMainExecutor(this)) { snapshot ->
            updateNotification(EnergyText.format(this, snapshot))
        }
        if (!started) {
            updateNotification(getString(R.string.launcher_energy_placeholder))
        }
    }

    /**
     * 刷新常驻通知。
     * targetSdk 33+ 起 notify() 需要 POST_NOTIFICATIONS 运行时权限：
     * 未授权时静默跳过（前台服务与能量订阅照常运行，只是通知不显示）。
     */
    private fun updateNotification(text: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        // 拆开链式调用：先取 manager 再 notify，Lint 的权限守卫回溯最稳定
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun stopStatus() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        energyMonitor?.stop()
        energyMonitor = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.sysui_notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply { setShowBadge(false) }
        // 创建渠道不需要 POST_NOTIFICATIONS，此调用不受 NotificationPermission 规则约束
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, SystemUiLabActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, EnergyStatusService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_energy_white)
            .setContentTitle(getString(R.string.sysui_notification_title))
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .addAction(0, getString(R.string.sysui_notification_stop), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.zbcardemo.action.ENERGY_STATUS_START"
        const val ACTION_STOP = "com.example.zbcardemo.action.ENERGY_STATUS_STOP"

        @Volatile
        var isRunning = false
            private set

        private const val CHANNEL_ID = "sysui_lab_energy"
        private const val NOTIFICATION_ID = 1001
    }
}
