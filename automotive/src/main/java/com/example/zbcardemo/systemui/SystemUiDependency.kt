package com.example.zbcardemo.systemui

import java.util.LinkedHashMap

/**
 * 迷你版 com.android.systemui.Dependency。
 *
 * 真实实现是 Dagger 生成的 Map<Class, Provider<CoreStartable>>，
 * 这里用 LinkedHashMap 手写等价物：
 * - register 对应 @Binds @IntoMap @ClassKey(...) 多绑定；
 * - startAll 对应 Dependency.start() 遍历启动。
 */
object SystemUiDependency {

    private val startables = LinkedHashMap<String, CoreStartable>()

    fun register(name: String, startable: CoreStartable) {
        startables[name] = startable
    }

    fun start(name: String) {
        runCatching { startables[name]?.start() }
    }

    fun stop(name: String) {
        runCatching { startables[name]?.stop() }
    }

    fun startAll() {
        startables.values.forEach { runCatching { it.start() } }
    }

    /** 逆序停止，模拟依赖按注册的倒序释放 */
    fun stopAll() {
        startables.values.reversed().forEach { runCatching { it.stop() } }
    }

    /** 对应 dumpsys：每个模块一行诊断输出 */
    fun dump(): String = buildString {
        appendLine("SystemUiDependency: ${startables.size} startables（Dagger 多绑定表的等价物）")
        startables.forEach { (name, startable) ->
            appendLine("  [$name] ${startable.dump()}")
        }
        appendLine("  [QsTile] 由系统 QS 面板绑定，不进入本表（系统驱动型组件）")
    }
}
