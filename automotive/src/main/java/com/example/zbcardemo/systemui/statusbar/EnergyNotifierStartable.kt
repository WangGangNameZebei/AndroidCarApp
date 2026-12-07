package com.example.zbcardemo.systemui.statusbar

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.zbcardemo.systemui.CoreStartable
import kotlin.jvm.java

/** ② 常驻通知的启动单元：包装前台服务的启停，状态进 dump */
class EnergyNotifierStartable(private val context: Context) : CoreStartable {

    override fun start() {
        ContextCompat.startForegroundService(
            context,
            Intent(context, EnergyStatusService::class.java)
                .setAction(EnergyStatusService.ACTION_START)
        )
    }

    override fun stop() {
        context.stopService(Intent(context, EnergyStatusService::class.java))
    }

    override fun dump(): String = "running=${EnergyStatusService.isRunning}"

    companion object {
        const val NAME = "StatusBarNotifier"
    }
}
