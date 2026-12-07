package com.example.zbcardemo.systemui

/**
 * 迷你版 com.android.systemui.CoreStartable。
 *
 * 真实 SystemUI 里所有功能模块（StatusBar / QS / Keyguard…）都实现该接口，
 * 由 SystemUIApplication 通过 Dependency（Dagger @IntoMap @ClassKey 多绑定）统一启动。
 * 这里用同样的契约组织实验室模块，体会"注册 -> 启动 -> dump"的骨架。
 */
interface CoreStartable {

    /** 启动模块（真实 SystemUI 中由 SystemUIApplication 遍历调用 start()） */
    fun start()

    /** 停止模块（真实 SystemUI 无此方法，这里为了演示可控生命周期） */
    fun stop()

    /** 诊断信息（对应 adb shell dumpsys ... SystemUIService 的输出） */
    fun dump(): String = javaClass.simpleName
}