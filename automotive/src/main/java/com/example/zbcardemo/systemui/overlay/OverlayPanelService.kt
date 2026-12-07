package com.example.zbcardemo.systemui.overlay

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.systemui.EnergyText
import com.example.zbcardemo.utils.time.TimeUtils

/**
 * Lesson 3：悬浮面板（仿 SystemUI 的下拉控制中心）。
 *
 * SystemUI 里每个面板/浮层都是 WindowManager 管理的独立窗口，
 * 生命周期 = addView / removeView，位置 = LayoutParams.x/y。
 * 这里用 TYPE_APPLICATION_OVERLAY 复刻同一模型：
 * - 顶部状态行：时间（每秒刷新）+ 电量/续航（CarEnergyMonitor）+ 关闭；
 * - 可拖动：ACTION_MOVE 里改 LayoutParams 并 updateViewLayout；
 * - 快捷开关：空调/座椅图标两态切换（复用 Launcher 图标的 on/off 规则）。
 *
 * 权限：SYSTEM_ALERT_WINDOW（manifest 已声明），
 * AAOS 无法在设置里授权时可用：adb shell appops set <pkg> SYSTEM_ALERT_WINDOW allow
 */
class OverlayPanelService : Service() {

    private val clockHandler = Handler(Looper.getMainLooper())

    private var panelView: View? = null
    private var energyMonitor: CarEnergyMonitor? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0

    private val clockTicker = object : Runnable {
        override fun run() {
            panelView?.findViewById<TextView>(R.id.tvOverlayTime)?.text =
                TimeUtils.formatTime(System.currentTimeMillis())
            clockHandler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> hidePanel()
            else -> showPanel()
        }
        return START_NOT_STICKY
    }

    private fun showPanel() {
        if (panelView != null) return
        // 没授权时 addView 会抛 BadTokenException，先自检并退出
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = LayoutInflater.from(this).inflate(R.layout.view_overlay_panel, null)
        val params = WindowManager.LayoutParams(
            dp(320),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(48)
            y = dp(120)
        }

        // 拖动：按住头部区域移动窗口
        view.findViewById<View>(R.id.llOverlayHeader).setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - downRawX).toInt()
                    params.y = startY + (event.rawY - downRawY).toInt()
                    runCatching { wm.updateViewLayout(view, params) }
                }
            }
            true
        }

        view.findViewById<View>(R.id.ivOverlayClose).setOnClickListener { hidePanel() }
        view.findViewById<View>(R.id.ivOverlayAc).setOnClickListener {
            toggleIcon(it as ImageView, R.drawable.ic_air_conditioning, R.drawable.ic_air_conditioning_white)
        }
        view.findViewById<View>(R.id.ivOverlaySeat).setOnClickListener {
            toggleIcon(it as ImageView, R.drawable.ic_seat, R.drawable.ic_seat_white)
        }

        val added = runCatching { wm.addView(view, params) }.isSuccess
        if (!added) {
            stopSelf()
            return
        }

        panelView = view
        isVisible = true
        clockTicker.run()
        startEnergy(view)
    }

    private fun hidePanel() {
        clockHandler.removeCallbacks(clockTicker)
        energyMonitor?.stop()
        energyMonitor = null
        panelView?.let { view ->
            runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(view) }
        }
        panelView = null
        isVisible = false
        stopSelf()
    }

    private fun startEnergy(view: View) {
        if (energyMonitor != null) return
        val monitor = CarEnergyMonitor(AutomotiveEnergySource(this))
        energyMonitor = monitor
        monitor.start(ContextCompat.getMainExecutor(this)) { snapshot ->
            view.findViewById<TextView>(R.id.tvOverlayEnergy)?.text =
                EnergyText.format(this, snapshot)
        }
    }

    /** 图标两态切换：选中显示高亮图标（不带 _white），未选中显示白色图标 */
    private fun toggleIcon(icon: ImageView, onRes: Int, offRes: Int) {
        val on = !icon.isSelected
        icon.isSelected = on
        icon.setImageResource(if (on) onRes else offRes)
    }

    override fun onDestroy() {
        hidePanel()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val ACTION_SHOW = "com.example.zbcardemo.action.OVERLAY_SHOW"
        const val ACTION_HIDE = "com.example.zbcardemo.action.OVERLAY_HIDE"

        @Volatile
        var isVisible = false
            private set
    }
}
