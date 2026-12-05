package com.example.zbcardemo.source

import android.car.Car
import android.car.VehiclePropertyIds
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.Context
import android.util.Log
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.shared.CarFormat
import java.util.concurrent.Executor

/**
 * 原生页的真实续航来源：AAOS 平台 API（CarPropertyManager → Vehicle HAL）。
 *
 * 与模板页 CarHardwareManager 读的是同一组车辆属性：
 * - [VehiclePropertyIds.RANGE_REMAINING]：剩余续航（米，Float）
 * - [VehiclePropertyIds.EV_BATTERY_LEVEL]：动力电池电量（百分比，Float）
 *
 * 非 AAOS 环境、车型不支持、未授予 android.car.permission.CAR_ENERGY 时，
 * 一律返回 false 并释放资源，由 CarEnergyMonitor 回落到侧边栏的模拟续航。
 *
 * （registerCallback 的 rate 重载在 API 36 标记废弃，但面向存量 AAOS 仍是最通用写法）
 */
@Suppress("DEPRECATION")
class AutomotiveEnergySource(context: Context) : CarEnergyMonitor.HardwareSource {

    private val appContext = context.applicationContext

    private var car: Car? = null
    private var propertyManager: CarPropertyManager? = null
    private var callback: CarPropertyManager.CarPropertyEventCallback? = null
    private var onSnapshot: ((CarEnergyMonitor.EvSnapshot) -> Unit)? = null

    /** 两个属性分别回调，这里缓存最近一次值再合并成一次快照 */
    private var rangeMeters: Float? = null
    private var batteryPercent: Float? = null

    override val isSupported: Boolean get() = propertyManager != null

    override fun start(
        executor: Executor,
        onSnapshot: (CarEnergyMonitor.EvSnapshot) -> Unit
    ): Boolean {
        if (propertyManager != null) return true
        this.onSnapshot = onSnapshot

        // 非 AAOS / 车机服务不可用时 createCar 会抛异常
        val car = try {
            Car.createCar(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Car.createCar 失败，回落到模拟续航", e)
            return false
        }
        val manager = try {
            car.getCarManager(Car.PROPERTY_SERVICE) as? CarPropertyManager
        } catch (e: Exception) {
            Log.w(TAG, "PROPERTY_SERVICE 不可用，回落到模拟续航", e)
            null
        }
        if (manager == null) {
            disconnectQuietly(car)
            return false
        }

        // 先读一次当前值：部分车型注册回调后不会立刻回推
        rangeMeters = manager.readFloat(VehiclePropertyIds.RANGE_REMAINING)
        batteryPercent = CarFormat.normalizeBatteryPercent(
            manager.readFloat(VehiclePropertyIds.EV_BATTERY_LEVEL)
        )

        val listener = object : CarPropertyManager.CarPropertyEventCallback {
            override fun onChangeEvent(value: CarPropertyValue<*>) {
                when (value.propertyId) {
                    VehiclePropertyIds.RANGE_REMAINING -> rangeMeters = value.value as? Float
                    VehiclePropertyIds.EV_BATTERY_LEVEL ->
                        batteryPercent = CarFormat.normalizeBatteryPercent(value.value as? Float)
                    else -> return
                }
                val snapshot = CarEnergyMonitor.EvSnapshot(rangeMeters, batteryPercent)
                // 回调在 Binder 线程，切到调用方指定的线程再刷新 UI
                executor.execute { this@AutomotiveEnergySource.onSnapshot?.invoke(snapshot) }
            }

            override fun onErrorEvent(propId: Int, zone: Int) = Unit
        }

        // 车型不支持这两个属性（或没有 CAR_ENERGY 权限）时 registerCallback 抛异常
        val registered = try {
            manager.registerCallback(
                listener,
                VehiclePropertyIds.RANGE_REMAINING,
                CarPropertyManager.SENSOR_RATE_ONCHANGE
            )
            manager.registerCallback(
                listener,
                VehiclePropertyIds.EV_BATTERY_LEVEL,
                CarPropertyManager.SENSOR_RATE_ONCHANGE
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "RANGE_REMAINING / EV_BATTERY_LEVEL 不可用，回落到模拟续航", e)
            false
        }

        if (!registered) {
            runCatching { manager.unregisterCallback(listener) }
            disconnectQuietly(car)
            return false
        }

        Log.i(TAG, "已订阅 VHAL 能量属性：range=$rangeMeters battery=$batteryPercent")

        this.car = car
        propertyManager = manager
        callback = listener

        // 首帧快照：部分车型注册后不会主动推变化事件，不补推一次 Launcher 顶部会一直空白
        executor.execute {
            this@AutomotiveEnergySource.onSnapshot?.invoke(
                CarEnergyMonitor.EvSnapshot(rangeMeters, batteryPercent)
            )
        }
        return true
    }

    override fun stop() {
        val manager = propertyManager
        val listener = callback
        if (manager != null && listener != null) {
            runCatching { manager.unregisterCallback(listener) }
        }
        propertyManager = null
        callback = null
        onSnapshot = null
        car?.let(::disconnectQuietly)
        car = null
    }

    /** 读取失败（不支持 / 无权限）一律当没有数据，不影响模拟续航演示 */
    private fun CarPropertyManager.readFloat(propertyId: Int): Float? =
        runCatching { getFloatProperty(propertyId, 0) }.getOrNull()

    private fun disconnectQuietly(car: Car) {
        runCatching { car.disconnect() }
    }

    private companion object {
        const val TAG = "AutomotiveEnergySource"
    }
}
