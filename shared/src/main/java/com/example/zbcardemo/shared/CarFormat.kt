package com.example.zbcardemo.shared

import kotlin.math.roundToInt

/**
 * 车机端数值格式化，模板页与原生页共用同一套口径。
 *
 * 车机文案空间很窄（模板 Row 通常只显示 1~2 行，原生卡片也放不下长数字），
 * 所以续航、距离统一按 km 展示：不足 10km 保留一位小数（"2.4 km"），
 * 超过 10km 取整（"312 km"），避免"312.3871 km"这种噪音。
 *
 * 不能声明为 internal：:automotive / :mobile 是独立模块，需要跨模块复用。
 */
object CarFormat {

    fun km(km: Double): String =
        if (km < 10) "%.1f km".format(km) else "${km.roundToInt()} km"

    /**
     * 把数据源上报的电量统一成 0-100 的百分比。
     *
     * 标准 VHAL（EV_BATTERY_LEVEL）与 Car App Library（EnergyLevel.batteryPercent）
     * 都以百分比上报，但部分定制 VHAL / 宿主用 0.01% 定点数（如 6400 表示 64%），
     * 直接展示会出现「6400%」这种异常值。这里先换算再夹取范围；
     * NaN / Infinity / 超出可解释范围的值一律视为无数据。
     */
    fun normalizeBatteryPercent(raw: Float?): Float? {
        val value = raw?.takeIf { it.isFinite() } ?: return null
        val percent = when {
            value <= 100f -> value
            value <= 10_000f -> value / 100f
            else -> return null
        }
        return percent.coerceIn(0f, 100f)
    }
}
