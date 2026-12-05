package com.example.zbcardemo.data.debug

import com.example.zbcardemo.data.BuildConfig
import com.example.zbcardemo.utils.storage.KV

/**
 * 调试用「模拟车辆续航」开关（车机侧边栏可开关）。
 *
 * 为什么要它：Android Auto 根本没有硬件 API；AAOS 模拟器的 VHAL 不提供 RANGE_REMAINING、
 * 读值与回调都是 null，而 `cmd car_service inject-vhal-event` 又要求 non-user 构建。
 * 结果是"按剩余续航过滤充电桩"在任何演示环境都不会触发，看起来像没生效。
 * 这里用 MMKV 存一份假续航，[com.example.zbcardemo.shared.CarEnergyMonitor] 读到后优先使用，
 * 从而随时能演示「可达 X km + 列表过滤」。
 *
 * release 构建下所有 getter 恒为 null（BuildConfig.DEBUG == false），不会把假数据带上线。
 */
object VehicleStateSimulator {

    /**
     * 默认模拟续航。
     * 假数据距离是 0.4 / 1.2 / 2.5 / 3.1 / 4.6 / 5.8 km，4km × 0.8 安全系数 = 3.2km，
     * 正好演示"6 个桩里滤掉最后两个"的效果。
     */
    const val DEFAULT_RANGE_KM = 4f

    const val DEFAULT_BATTERY_PERCENT = 60f

    private const val KEY_ENABLED = "debug_simulated_range_enabled"
    private const val KEY_RANGE_KM = "debug_simulated_range_km"
    private const val KEY_BATTERY_PERCENT = "debug_simulated_battery_percent"

    /** 开关是否打开；release 构建恒为 false */
    val enabled: Boolean
        get() = BuildConfig.DEBUG && KV.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        KV.putBoolean(KEY_ENABLED, enabled)
    }

    /** 模拟续航（km），供侧边栏回填输入框 */
    val rangeKm: Float
        get() = KV.getFloat(KEY_RANGE_KM, DEFAULT_RANGE_KM)

    fun setRangeKm(km: Float) {
        if (km > 0f) {
            KV.putFloat(KEY_RANGE_KM, km.coerceAtMost(1000f))
        }
    }

    /** 模拟续航（米）；开关关闭或 release 时为 null，调用方按"续航未知"处理 */
    val rangeMeters: Float?
        get() = if (enabled) rangeKm * 1000f else null

    /** 模拟电量（%）；开关关闭或 release 时为 null */
    val batteryPercent: Float?
        get() = if (enabled) KV.getFloat(KEY_BATTERY_PERCENT, DEFAULT_BATTERY_PERCENT) else null

    fun setBatteryPercent(percent: Float) {
        KV.putFloat(KEY_BATTERY_PERCENT, percent.coerceIn(1f, 100f))
    }
}
