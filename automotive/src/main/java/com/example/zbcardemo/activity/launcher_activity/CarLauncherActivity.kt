package com.example.zbcardemo.activity.launcher_activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.addCallback
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.shared.CarFormat
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.utils.time.TimeUtils
import io.reactivex.Observable
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * 车机 Launcher 练习页：注册了 CATEGORY_HOME，可作为默认桌面运行。
 *
 * 整体结构对应车机桌面视觉：
 * 1. 顶部状态条：时间（TimeUtils 每秒刷新）+ 天气/网络 + 电量/续航（CarEnergyMonitor 原生链路）；
 * 2. 左侧竖排应用快捷入口：导航 / 音乐 / 电话（DPAD 可聚焦）；
 * 3. 右侧车辆大图 + 地图背景（car_launcher_bg）；
 * 4. 底部导航建议卡片：常用目的地（回家）+ 距离/时间 + 开始导航；
 * 5. 底部功能卡片行：空调 / 座椅 / 能耗 / 泊车 / 音乐播放器。
 *
 * 启用方式：adb shell cmd package set-home-activity com.example.zbcardemo/.activity.launcher_activity.CarLauncherActivity
 */
class CarLauncherActivity : BaseActivity() {

    /** 车辆能量：原生页链路（CarPropertyManager 直读 VHAL），无真实数据时自动回落模拟续航 */
    private val energyMonitor by lazy { CarEnergyMonitor(AutomotiveEnergySource(this)) }

    /** 音乐播放状态（演示用） */
    private var musicPlaying = false

    /** 记录每个卡片图标的开关状态（key = ImageView 的 id），点击在「高亮开启 / 白色关闭」间切换 */
    private val iconToggleStates = mutableMapOf<Int, Boolean>()

    override fun layoutId(): Int = R.layout.activity_car_launcher

    override fun initView() {
        // 左侧应用快捷入口
        findViewById<View>(R.id.rlLauncherNavigation).setOnClickListener { openNavigation() }
        findViewById<View>(R.id.rlLauncherMusic).setOnClickListener { openMusic() }
        findViewById<View>(R.id.rlLauncherPhone).setOnClickListener { openPhone() }

        // 导航建议卡片：开始导航
        findViewById<View>(R.id.tvNavStart).setOnClickListener { startNavigation() }

        // 功能卡片行：点击切换图标高亮(开启) / 白色(关闭)
        findViewById<View>(R.id.cardAirConditioning).setOnClickListener {
            toggleIcon(R.id.ivAcIcon, R.drawable.ic_air_conditioning, R.drawable.ic_air_conditioning_white, R.string.launcher_widget_ac_label)
        }
        findViewById<View>(R.id.cardSeat).setOnClickListener {
            toggleIcon(R.id.ivSeatIcon, R.drawable.ic_seat, R.drawable.ic_seat_white, R.string.launcher_widget_seat_label)
        }
        findViewById<View>(R.id.cardEnergy).setOnClickListener {
            toggleIcon(R.id.ivEnergyIcon, R.drawable.ic_energy, R.drawable.ic_energy_white, R.string.launcher_widget_energy_label)
        }
        findViewById<View>(R.id.cardParking).setOnClickListener {
            toggleIcon(R.id.ivParkingIcon, R.drawable.ic_parking, R.drawable.ic_parking_white, R.string.launcher_widget_parking_label)
        }
        findViewById<View>(R.id.ivMusicPlay).setOnClickListener { toggleMusicPlayback() }
    }

    override fun initData() {
        startClock()
        startEnergy()
        updateNavSuggestion()
    }

    /** 时钟：每秒刷新（RxJava interval + 基类 subscribeOnMain，销毁时自动释放） */
    private fun startClock() {
        Observable.interval(0, 1, TimeUnit.SECONDS).subscribeOnMain {
            findViewById<TextView>(R.id.tvLauncherTime).text =
                TimeUtils.formatTime(System.currentTimeMillis())
        }
    }

    /**
     * 电量/续航卡片：复用列表页同一条能量链路。
     * start 返回 false 表示没有可用数据来源，此时补一个占位文案，避免顶部信息留白。
     */
    private fun startEnergy() {
        val started = energyMonitor.start(ContextCompat.getMainExecutor(this)) { snapshot ->
            findViewById<TextView>(R.id.tvLauncherEnergy).text = formatEnergy(snapshot)
        }
        if (!started) {
            findViewById<TextView>(R.id.tvLauncherEnergy).text =
                formatEnergy(CarEnergyMonitor.EvSnapshot.UNKNOWN)
        }
    }

    /**
     * 顶部能量文案：电量与续航分段展示，例如「电量 64% · 续航 4.0 km」。
     * 电量已在数据入口用 CarFormat.normalizeBatteryPercent 统一到 0-100；
     * 任一项缺失时用「--」占位，避免只剩一个看不懂的裸百分数。
     */
    private fun formatEnergy(snapshot: CarEnergyMonitor.EvSnapshot): String {
        val batteryText = snapshot.batteryPercent
            ?.let { getString(R.string.launcher_energy_battery_format, it.roundToInt()) }
            ?: getString(R.string.launcher_energy_battery_unknown)
        val rangeText = if (snapshot.hasRange) {
            getString(
                R.string.launcher_energy_range_format,
                CarFormat.km((snapshot.rangeRemainingMeters ?: 0f) / 1000.0)
            )
        } else {
            getString(R.string.launcher_energy_range_unknown)
        }
        return getString(R.string.launcher_energy_format, batteryText, rangeText)
    }

    /** 更新导航建议卡片信息（演示用固定数据） */
    private fun updateNavSuggestion() {
        findViewById<TextView>(R.id.tvNavInfo).text =
            getString(R.string.launcher_nav_info_format, "12.4", "23")
    }

    /** 左侧入口：导航 */
    private fun openNavigation() {
        startNavigation()
    }

    /** 左侧入口：音乐 */
    private fun openMusic() {
        toggleMusicPlayback()
    }

    /** 左侧入口：电话 */
    private fun openPhone() {
        val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }.onFailure { showMessage(getString(R.string.launcher_app_phone)) }
    }

    /** 开始导航：发送导航 Intent（调用系统/第三方导航 App） */
    private fun startNavigation() {
        val intent = Intent(Intent.ACTION_VIEW).setData(Uri.parse("geo:0,0?q=home"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }.onFailure { showMessage(getString(R.string.station_navigation_unavailable)) }
    }

    /**
     * 切换卡片图标的开/关状态：
     * 开启显示高亮图标（不带 _white），关闭显示白色图标（带 _white）。
     * @param iconId 图标 ImageView 的 id；[onIcon]/[offIcon] 两态资源；[labelRes] 卡片名称文案。
     */
    private fun toggleIcon(iconId: Int, onIcon: Int, offIcon: Int, labelRes: Int) {
        val on = !(iconToggleStates[iconId] ?: false)
        iconToggleStates[iconId] = on
        findViewById<ImageView>(iconId).setImageResource(if (on) onIcon else offIcon)
        val stateRes = if (on) R.string.launcher_state_on else R.string.launcher_state_off
        showMessage(getString(R.string.launcher_widget_toggle_format, getString(labelRes), getString(stateRes)))
    }

    /** 音乐播放/暂停切换（演示）：播放时封面高亮，暂停时封面白色 */
    private fun toggleMusicPlayback() {
        musicPlaying = !musicPlaying
        findViewById<ImageView>(R.id.ivMusicAlbum).setImageResource(
            if (musicPlaying) R.drawable.ic_music_note else R.drawable.ic_music_note_white
        )
        showMessage(getString(if (musicPlaying) R.string.launcher_music_playing else R.string.launcher_music_paused))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 桌面页不需要系统 ActionBar（默认主题会显示带 App 名称的标题栏），隐藏它
        supportActionBar?.hide()
        // Launcher 作为桌面：Back 键不退出（真实 Launcher3 同样拦截返回键）。
        onBackPressedDispatcher.addCallback(this) {
            // 故意留空：拦截返回，不执行任何退出动作
        }
        // 首个焦点给导航建议卡片按钮，DPAD 一按即可操作（车机桌面常见起手式）
        findViewById<View>(R.id.tvNavStart).requestFocus()
    }

    override fun onDestroy() {
        // 模板页/原生页统一约定：能量订阅必须随页面释放，否则来源持续持有回调
        energyMonitor.stop()
        super.onDestroy()
    }
}
