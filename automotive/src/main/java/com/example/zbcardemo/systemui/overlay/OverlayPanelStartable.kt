package com.example.zbcardemo.systemui.overlay

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.zbcardemo.systemui.CoreStartable
import kotlin.jvm.java

/** ③ 悬浮面板的启动单元：未授权悬浮窗时直接忽略 */
class OverlayPanelStartable(private val context: Context) : CoreStartable {

    override fun start() {
        if (!Settings.canDrawOverlays(context)) return
        context.startService(
            Intent(context, OverlayPanelService::class.java)
                .setAction(OverlayPanelService.ACTION_SHOW)
        )
    }

    override fun stop() {
        context.startService(
            Intent(context, OverlayPanelService::class.java)
                .setAction(OverlayPanelService.ACTION_HIDE)
        )
    }

    override fun dump(): String = "visible=${OverlayPanelService.isVisible}"

    companion object {
        const val NAME = "OverlayPanel"
    }
}
