package com.example.zbcardemo.widget

import android.app.Activity
import android.app.Application
import android.app.Presentation
import android.car.Car
import android.car.CarOccupantZoneManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

/**
 * 车机端提示条：优先显示在副驾屏。
 *
 * 系统 Toast 的窗口固定加在 default display（主驾屏），且没有公开 API 指定屏幕；
 * 实测部分 AAOS 车机（含模拟器）的 SystemUI 根本不会绘制系统 Toast（只打
 * "ToastUI: Attempt to hide non-current toast" 日志），因此这里不依赖系统 Toast，
 * 按以下优先级自建浮层：
 * 1. 有副驾屏：优先 [Presentation]（公开 API、无需权限，要求该屏是 presentation display）；
 * 2. 副驾屏上 Presentation 不可用时用 [WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY] 悬浮窗；
 * 3. 没有副驾屏但已授予悬浮窗权限：在主屏用 TYPE_APPLICATION_OVERLAY 悬浮窗（跨页面存活）；
 * 4. 以上都不可用：直接挂到当前 Activity 窗口内（无需权限，保证可见；页面跳转时迁移到新页面）；
 * 5. 无 Activity 上下文时才回落系统 Toast。
 *
 * 浮层属于应用级窗口，不随页面销毁消失，LENGTH_SHORT 时长（2s）后自动移除。
 * 若 OEM 将副驾屏设为 private（对三方应用不可见），则自动降级到主屏浮层。
 *
 * 调试参考：
 * - 模拟副驾屏：adb shell settings put global overlay_display_devices "1280x720/160"
 * - 授权悬浮窗（仅 TYPE_APPLICATION_OVERLAY 回落路径需要）：
 *   adb shell appops set com.example.zbcardemo SYSTEM_ALERT_WINDOW allow
 */
object CarToast {

    private const val TAG = "CarToast"
    private const val DURATION_MS = 2000L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 当前展示中的浮层（同一时刻只保留一个提示） */
    private var currentPresentation: Presentation? = null
    private var currentView: View? = null
    private var currentWindowManager: WindowManager? = null
    /** 兜底：挂在 Activity 窗口内的提示（无悬浮窗权限时使用） */
    private var appWindowView: View? = null
    private var appWindowHost: ViewGroup? = null
    /** 应用内提示的待展示文案：页面跳转（如登录成功进首页）时迁移到新 Activity */
    private var pendingMessage: CharSequence? = null
    private var lifecycleRegistered = false
    /** Car 连接创建成本较高，读到乘员区配置后缓存复用 */
    private var occupantZoneManager: CarOccupantZoneManager? = null
    private val dismissRunnable = Runnable { dismiss() }

    /** 显示提示：优先副驾屏，其次主屏自绘浮层，最后才用系统 Toast */
    fun show(context: Context, message: CharSequence) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(context.applicationContext, message) }
            return
        }
        val appContext = context.applicationContext
        val display = findPassengerDisplay(appContext)
        val shown = when {
            display != null -> {
                Log.d(TAG, "找到副屏 display#${display.displayId}(${display.name})，在副屏显示提示")
                showByPresentation(appContext, display, message) ||
                    showByOverlay(appContext, display, message)
            }
            Settings.canDrawOverlays(appContext) -> {
                Log.d(TAG, "无副驾屏，主屏使用悬浮窗显示提示")
                showByOverlay(appContext, findDefaultDisplay(appContext), message)
            }
            else -> false
        }
        // 副屏/悬浮窗都不可用时，挂在当前页面窗口内（登录成功跨页场景之外均可见）
        val visible = shown || showInAppWindow(context, message).also { added ->
            if (added) Log.d(TAG, "无副屏/无权限，使用应用内浮层显示提示（页面跳转时迁移）")
        }
        if (!visible) {
            Log.w(TAG, "无可用浮层（无副屏/无权限/无 Activity），回落系统 Toast")
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        } else {
            mainHandler.postDelayed(dismissRunnable, DURATION_MS)
        }
    }

    /** 取消当前提示（页面主动清理或下一条提示抢占时调用） */
    fun dismiss() {
        mainHandler.removeCallbacks(dismissRunnable)
        pendingMessage = null
        currentPresentation?.let { presentation ->
            runCatching { presentation.dismiss() }
                .onFailure { Log.w(TAG, "关闭副驾屏提示失败：${it.message}") }
        }
        currentPresentation = null
        val view = currentView
        if (view != null) {
            runCatching { currentWindowManager?.removeView(view) }
                .onFailure { Log.w(TAG, "移除副驾屏提示失败：${it.message}") }
            currentView = null
            currentWindowManager = null
        }
        appWindowView?.let { view ->
            runCatching { appWindowHost?.removeView(view) }
            appWindowView = null
            appWindowHost = null
        }
    }

    /** 找一个可用的副驾屏：优先乘员区配置，其次按屏名识别 */
    private fun findPassengerDisplay(context: Context): Display? =
        findPassengerZoneDisplay(context) ?: getDisplays(context).firstOrNull { display ->
            display.isValid &&
                display.state == Display.STATE_ON &&
                display.displayId != Display.DEFAULT_DISPLAY &&
                // 只认 presentation display：仪表等私有屏三方应用无权使用，不能当副驾屏
                display.flags and Display.FLAG_PRESENTATION != 0 &&
                isPassengerDisplayName(display.name)
        }

    /**
     * 从乘员区配置里找前排/后排乘客的主屏。
     * 这是 AAOS 的标准方式，不依赖 OEM 给屏幕取的名字；
     * 无 android.car 服务（非 AAOS 设备）或未获得权限时返回 null，由调用方降级。
     */
    private fun findPassengerZoneDisplay(context: Context): Display? = runCatching {
        val manager = getOccupantZoneManager(context) ?: return@runCatching null
        manager.allOccupantZones
            .asSequence()
            .filter {
                it.occupantType == CarOccupantZoneManager.OCCUPANT_TYPE_FRONT_PASSENGER ||
                    it.occupantType == CarOccupantZoneManager.OCCUPANT_TYPE_REAR_PASSENGER
            }
            .mapNotNull { manager.getDisplayForOccupant(it, CarOccupantZoneManager.DISPLAY_TYPE_MAIN) }
            .firstOrNull { it.isValid && it.state == Display.STATE_ON }
    }.onFailure {
        Log.w(TAG, "读取乘员区副驾屏失败：${it.message}")
    }.getOrNull()

    private fun getOccupantZoneManager(context: Context): CarOccupantZoneManager? {
        occupantZoneManager?.let { return it }
        return runCatching {
            (Car.createCar(context.applicationContext)
                .getCarManager(Car.CAR_OCCUPANT_ZONE_SERVICE) as? CarOccupantZoneManager)
                ?.also { occupantZoneManager = it }
        }.getOrNull()
    }

    private fun findDefaultDisplay(context: Context): Display? =
        getDisplays(context).firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }

    private fun getDisplays(context: Context): List<Display> = runCatching {
        context.getSystemService(DisplayManager::class.java)?.displays?.toList().orEmpty()
    }.getOrDefault(emptyList())

    /** 副驾屏名称因 OEM 而异，常见为 passenger / co-driver / 副驾 */
    private fun isPassengerDisplayName(name: String?): Boolean {
        val normalized = name?.lowercase() ?: return false
        return normalized.contains("passenger") ||
            normalized.contains("co-driver") ||
            normalized.contains("copilot") ||
            normalized.contains("副驾")
    }

    /** 主路径：Presentation（TYPE_PRESENTATION 窗口，无需权限，要求屏幕带 FLAG_PRESENTATION） */
    private fun showByPresentation(context: Context, display: Display, message: CharSequence): Boolean {
        if (display.flags and Display.FLAG_PRESENTATION == 0) return false
        return try {
            val presentation = Presentation(context, display)
            presentation.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                )
                setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                setLayout(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                val params = attributes
                // 副驾屏 density 可能与主屏不同，用 Presentation 自己的 context 换算
                params.y = dp(presentation.context, 96)
                attributes = params
            }
            presentation.setContentView(buildTextView(presentation.context, message))
            presentation.show()
            currentPresentation = presentation
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Presentation 显示失败 display#${display.displayId}：${e.message}")
            false
        }
    }

    /** 次选：TYPE_APPLICATION_OVERLAY 悬浮窗（需要悬浮窗权限） */
    private fun showByOverlay(context: Context, display: Display?, message: CharSequence): Boolean {
        if (display == null || !Settings.canDrawOverlays(context)) return false
        val displayContext = context.createDisplayContext(display)
        val windowManager = displayContext.getSystemService(WindowManager::class.java)
            ?: return false
        val view = buildTextView(displayContext, message)
        val added = runCatching {
            windowManager.addView(view, buildLayoutParams(displayContext))
        }.isSuccess
        if (added) {
            currentView = view
            currentWindowManager = windowManager
        } else {
            Log.w(TAG, "悬浮窗添加失败 display#${display.displayId}")
        }
        return added
    }

    /** 最后保障：把提示挂到当前 Activity 的 content 布局上（无需权限，主屏可见） */
    private fun showInAppWindow(context: Context, message: CharSequence): Boolean {
        val activity = findActivity(context) ?: return false
        val host = activity.findViewById<ViewGroup>(android.R.id.content) ?: return false
        attachInAppView(activity, host, message)
        // 记录待展示文案：当前页面被跳页销毁后，迁移到新页面继续显示
        pendingMessage = message
        registerLifecycle(context.applicationContext)
        return true
    }

    /** 把提示视图挂到指定页面的 content 上，并替换掉上一页残留的视图 */
    private fun attachInAppView(activity: Activity, host: ViewGroup, message: CharSequence) {
        appWindowView?.let { old -> runCatching { appWindowHost?.removeView(old) } }
        val view = buildTextView(activity, message)
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(activity, 96)
        }
        host.addView(view, params)
        appWindowView = view
        appWindowHost = host
    }

    /**
     * 监听页面切换：应用内提示挂在旧页面上，页面销毁后视图随之消失。
     * "提示 + 立即跳页"（如登录成功）的场景需要把提示迁移到新页面重新计时，
     * 否则用户只能看到提示随页面一起消失的闪烁，等同于没有提示。
     */
    private fun registerLifecycle(appContext: Context) {
        if (lifecycleRegistered) return
        val application = appContext as? Application ?: return
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    val message = pendingMessage ?: return
                    val host = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
                    // 提示已经在这个页面上，无需重复迁移
                    if (host === appWindowHost && appWindowView?.isAttachedToWindow == true) return
                    attachInAppView(activity, host, message)
                    Log.d(TAG, "提示迁移到 ${activity.javaClass.simpleName} 继续显示")
                    // 迁移后重新计时，保证新页面上的提示同样是完整时长
                    mainHandler.removeCallbacks(dismissRunnable)
                    mainHandler.postDelayed(dismissRunnable, DURATION_MS)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )
        lifecycleRegistered = true
    }

    /** 从可能包装过的 Context 中找回 Activity */
    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    /** 深色圆角胶囊文字，视觉与系统 Toast 保持一致 */
    private fun buildTextView(context: Context, message: CharSequence): TextView =
        TextView(context).apply {
            text = message
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            maxWidth = dp(context, 520)
            setPadding(dp(context, 24), dp(context, 12), dp(context, 24), dp(context, 12))
            elevation = dp(context, 6).toFloat()
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 28).toFloat()
                setColor(0xF0323232.toInt())
            }
        }

    /** 底部居中、不抢焦点不拦截触摸，避免影响副驾屏上的其他操作 */
    private fun buildLayoutParams(context: Context): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(context, 96)
        }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
