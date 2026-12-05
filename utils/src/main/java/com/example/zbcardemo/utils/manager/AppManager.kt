package com.example.zbcardemo.utils.manager

import android.app.Activity
import java.util.Stack

/**
 * 全局 Activity 栈管理单例，基于静态 [Stack] 实现。
 *
 * 使用方式：页面在 onCreate 入栈、onDestroy 出栈（车机端 [BaseActivity] 已统一处理），
 * 之后任意位置都可以通过 [getAppManager] 管理所有页面：
 * 查找页面、连续关闭多个页面、清栈回首页、退出应用等。
 *
 * 示例：
 * ```
 * AppManager.getAppManager().finishCurrentActivity()      // 关闭当前页
 * AppManager.getAppManager().finishLast(3)                // 连续返回 3 页
 * AppManager.getAppManager().finishMiddle()               // 只留最底层 + 当前页
 * AppManager.getAppManager().finishAllExceptBottom()      // 只留最底层
 * AppManager.getAppManager().finishActivity(clazz)        // 清除指定页面
 * AppManager.getAppManager().exitApp()                    // 退出应用
 * ```
 *
 * 注意：栈内持有 Activity 强引用，必须保证页面销毁时出栈（[removeActivity]）。
 */
class AppManager private constructor() {

    /** 静态 Activity 栈，底层页面在栈底，当前页面在栈顶 */
    private val activityStack = Stack<Activity>()

    // ==================== 查询 ====================

    /** 当前栈大小 */
    val stackSize: Int get() = activityStack.size

    /** 当前栈顶（前台）页面 */
    @Synchronized
    fun currentActivity(): Activity? = activityStack.lastOrNull()

    /** 获取栈内全部页面（栈底 -> 栈顶） */
    @Synchronized
    fun getAllActivity(): List<Activity> = ArrayList(activityStack)

    /** 按类型查找页面，栈顶优先 */
    @Synchronized
    fun <T : Activity> findActivity(clazz: Class<T>): T? {
        for (i in activityStack.indices.reversed()) {
            val activity = activityStack[i]
            if (clazz.isInstance(activity)) {
                return clazz.cast(activity)
            }
        }
        return null
    }

    /** 栈内是否存在指定页面 */
    @Synchronized
    fun hasActivity(clazz: Class<out Activity>): Boolean =
        activityStack.any { clazz.isInstance(it) }

    // ==================== 入栈 / 出栈 ====================

    /**
     * 页面入栈。系统回收重建时同一个实例不会重复入栈。
     * 一般由 BaseActivity 在 onCreate 中调用，业务层无需关心。
     */
    @Synchronized
    fun addActivity(activity: Activity) {
        if (!activityStack.contains(activity)) {
            activityStack.add(activity)
        }
    }

    /**
     * 页面出栈（只移除引用，不结束页面）。
     * 一般由 BaseActivity 在 onDestroy 中调用，防止系统回收重建后重复入栈。
     */
    @Synchronized
    fun removeActivity(activity: Activity) {
        activityStack.remove(activity)
    }

    // ==================== 关闭页面 ====================

    /** 关闭当前（栈顶）页面 */
    @Synchronized
    fun finishCurrentActivity() {
        finishActivity(activityStack.lastOrNull())
    }

    /** 关闭并释放指定页面 */
    @Synchronized
    fun finishActivity(activity: Activity?) {
        if (activity == null) return
        activityStack.remove(activity)
        if (!activity.isFinishing) {
            activity.finish()
        }
    }

    /** 关闭并释放指定类型的页面（存在多个时关闭栈顶那个） */
    @Synchronized
    fun finishActivity(clazz: Class<out Activity>) {
        finishActivity(activityStack.lastOrNull { clazz.isInstance(it) })
    }

    /**
     * 连续返回多个页面：从栈顶开始连续关闭 [count] 个页面。
     * 例如 finishLast(3) 相当于连按 3 次返回。
     */
    @Synchronized
    fun finishLast(count: Int = 1) {
        repeat(count.coerceAtLeast(0)) {
            val top = activityStack.lastOrNull() ?: return
            finishActivity(top)
        }
    }

    /**
     * 保留最底层页面和当前（栈顶）页面，其余页面全部关闭释放。
     * 页面不超过 2 个时不做处理。
     */
    @Synchronized
    fun finishMiddle() {
        if (activityStack.size <= 2) return
        val bottom = activityStack.first()
        val top = activityStack.last()
        activityStack.filter { it !== bottom && it !== top }.forEach { finishActivity(it) }
    }

    /**
     * 只保留最底层页面，其余页面全部关闭释放。
     */
    @Synchronized
    fun finishAllExceptBottom() {
        if (activityStack.size <= 1) return
        val bottom = activityStack.first()
        activityStack.filter { it !== bottom }.forEach { finishActivity(it) }
    }

    /** 清栈回首页：关闭除最底层外的全部页面，首页回到前台 */
    @Synchronized
    fun backToHome() {
        finishAllExceptBottom()
    }

    // ==================== 退出 ====================

    /** 关闭所有页面并清空栈（应用退到桌面） */
    @Synchronized
    fun finishAll() {
        activityStack.toList().forEach { activity ->
            if (!activity.isFinishing) {
                activity.finish()
            }
        }
        activityStack.clear()
    }

    /** 退出应用：结束所有页面并清空栈 */
    @Synchronized
    fun exitApp() {
        finishAll()
    }

    companion object {

        /** 获取单例，保持 `AppManager.getAppManager()` 的调用风格 */
        @JvmStatic
        fun getAppManager(): AppManager = InstanceHolder.INSTANCE

        private object InstanceHolder {
            val INSTANCE = AppManager()
        }
    }
}
