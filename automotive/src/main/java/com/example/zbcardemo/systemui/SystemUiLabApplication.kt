package com.example.zbcardemo.systemui

import android.app.Application
import com.example.zbcardemo.systemui.overlay.OverlayPanelStartable
import com.example.zbcardemo.systemui.statusbar.EnergyNotifierStartable


/**
 * 迷你版 SystemUIApplication。
 *
 * 真实 SystemUI 在 Application.onCreate 里构建 Dagger 组件并立即 start 所有 CoreStartable；
 * 这里只做"注册"（多绑定），start/stop 交给实验室页面控制，
 * 避免 App 一启动就弹通知/悬浮窗。
 */
class SystemUiLabApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        SystemUiDependency.register(EnergyNotifierStartable.NAME, EnergyNotifierStartable(this))
        SystemUiDependency.register(OverlayPanelStartable.NAME, OverlayPanelStartable(this))
    }
}
