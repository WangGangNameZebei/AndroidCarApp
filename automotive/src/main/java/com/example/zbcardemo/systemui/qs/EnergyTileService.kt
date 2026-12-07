package com.example.zbcardemo.systemui.qs

import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.systemui.EnergyText

/**
 * Lesson 1：QS 磁贴（SystemUI 下拉面板）。
 *
 * 关键点与 SystemUI 的 QS 面板一致：
 * - 磁贴不是常驻的：只有 QS 面板展开时系统才回调 onStartListening，
 *   收起后 onStopListening —— 所以能量订阅严格跟随 listening 生命周期；
 * - onClick 里不直接改 UI，而是"改状态 -> renderTile -> updateTile"，
 *   SystemUI 的 QSTile 也是同样的状态驱动模型；
 * - 长按行为不在 TileService 里回调：官方机制是给 Activity 声明
 *   android.service.quicksettings.action.QS_TILE_PREFERENCES，
 *   长按磁贴时 SystemUI 会打开该 Activity（见 Manifest 中 SystemUiLabActivity）。
 */
class EnergyTileService : TileService() {

    private var energyMonitor: CarEnergyMonitor? = null
    private var energyText: String = ""

    override fun onStartListening() {
        super.onStartListening()
        renderTile()
        startEnergyMonitor()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        // 磁贴只能由系统添加/移除，这两个回调是"是否已加入面板"的唯一可靠来源
        setTileAdded(this, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        setTileAdded(this, false)
    }

    override fun onStopListening() {
        stopEnergyMonitor()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        setGuardEnabled(this, !isGuardEnabled(this))
        renderTile()
    }

    /** 状态驱动渲染：磁贴的 active/inactive 与副标题都在这里统一刷新 */
    private fun renderTile() {
        val tile = qsTile ?: return
        val enabled = isGuardEnabled(this)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.sysui_tile_label)
        tile.subtitle = energyText.ifEmpty { getString(R.string.launcher_energy_placeholder) }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_energy)
        tile.updateTile()
    }

    private fun startEnergyMonitor() {
        if (energyMonitor != null) return
        val monitor = CarEnergyMonitor(AutomotiveEnergySource(this))
        energyMonitor = monitor
        monitor.start(ContextCompat.getMainExecutor(this)) { snapshot ->
            energyText = EnergyText.format(this, snapshot)
            // 面板收起后 qsTile 为空，加保护避免 stop 后回调崩溃
            runCatching { renderTile() }
        }
    }

    private fun stopEnergyMonitor() {
        energyMonitor?.stop()
        energyMonitor = null
    }

    override fun onDestroy() {
        stopEnergyMonitor()
        super.onDestroy()
    }

    companion object {
        private const val PREFS = "sysui_lab_qs"
        private const val KEY_GUARD = "energy_guard_enabled"
        private const val KEY_TILE_ADDED = "tile_added"

        /** 磁贴是否已加入 QS 面板（实验室页据此展示状态） */
        fun isTileAdded(context: Context): Boolean =
            prefs(context).getBoolean(KEY_TILE_ADDED, false)

        /** 添加请求成功后立即写一次，避免 onTileAdded 回调与页面刷新存在时序差 */
        fun setTileAdded(context: Context, added: Boolean) {
            prefs(context).edit().putBoolean(KEY_TILE_ADDED, added).apply()
        }

        fun isGuardEnabled(context: Context): Boolean =
            prefs(context).getBoolean(KEY_GUARD, false)

        /** 实验室页的磁贴预览与真实磁贴共用同一份开关状态 */
        fun setGuardEnabled(context: Context, enabled: Boolean) {
            prefs(context).edit().putBoolean(KEY_GUARD, enabled).apply()
        }

        private fun prefs(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
}