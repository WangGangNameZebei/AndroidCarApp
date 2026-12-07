package com.example.zbcardemo.systemui

import android.content.Context
import com.example.zbcardemo.R
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.shared.CarFormat
import kotlin.math.roundToInt

/** 电量/续航文案：复用 Launcher 顶部同一套格式，保证全工程口径一致 */
object EnergyText {

    fun format(context: Context, snapshot: CarEnergyMonitor.EvSnapshot): String {
        val batteryText = snapshot.batteryPercent
            ?.let { context.getString(R.string.launcher_energy_battery_format, it.roundToInt()) }
            ?: context.getString(R.string.launcher_energy_battery_unknown)
        val rangeText = if (snapshot.hasRange) {
            context.getString(
                R.string.launcher_energy_range_format,
                CarFormat.km((snapshot.rangeRemainingMeters ?: 0f) / 1000.0)
            )
        } else {
            context.getString(R.string.launcher_energy_range_unknown)
        }
        return context.getString(R.string.launcher_energy_format, batteryText, rangeText)
    }
}
