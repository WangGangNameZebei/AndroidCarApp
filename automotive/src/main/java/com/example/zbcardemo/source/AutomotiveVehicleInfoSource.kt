package com.example.zbcardemo.source

import android.car.Car
import android.car.VehicleGear
import android.car.VehiclePropertyIds
import android.car.drivingstate.CarUxRestrictions
import android.car.drivingstate.CarUxRestrictionsManager
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.Context
import android.util.Log
import com.example.zbcardemo.shared.CarFormat
import java.util.concurrent.Executor


/**
 * 车辆信息页数据源：直接通过 AAOS 平台 API（android.car）读取车辆信息。
 * 这条链路（VHAL → CarService → android.car）在手机端不存在，是"车机原生页"独有的能力。
 *
 * 三类数据，对应页面三块内容：
 * 1. VHAL INFO_* 属性（CarPropertyManager）  品牌 / 型号 / 年款 / VIN（静态，读一次）
 * 2. VHAL 动态属性（CarPropertyManager）     车速 / 档位 / 里程 / 续航 / 电量（OnChange 订阅）
 * 3. Car.CAR_UX_RESTRICTION_SERVICE → CarUxRestrictionsManager  行驶中的分心限制状态
 *
 * 注意：Android 16（API 36）起 CarInfoManager 已废弃（getVIN→getVehicleId、getMake→getManufacturer、
 * getModelYear 改为返回 String），所以身份信息统一改读 VHAL 的 INFO_* 属性，跨版本更稳。
 *
 * 降级原则（与 AutomotiveEnergySource 一致）：
 * 非 AAOS、车型不支持、无权限时对应字段为 null，页面显示「不可用」，绝不让车机页崩溃。
 */
@Suppress("DEPRECATION")
class AutomotiveVehicleInfoSource(context: Context) {

    private val appContext = context.applicationContext

    private var car: Car? = null                   // 车机服务:获取车辆信息
    private var propertyManager: CarPropertyManager? = null        // 属性管理器:获取车辆属性
    private var uxManager: CarUxRestrictionsManager? = null        // 分心驾驶管理器:获取驾驶状态

    private var propertyCallback: CarPropertyManager.CarPropertyEventCallback? = null        // 属性回调:监听车辆属性变化

    private var onSnapshot: ((VehicleSnapshot) -> Unit)? = null        // 快照回调:当车辆信息有更新时，会调用此回调，将更新后的车辆信息传递给 UI

    /** VHAL 各属性分开回调，这里缓存最近值，合并成一次快照再推给 UI */
    private var speedMs: Float? = null          // 车速
    private var gearRaw: Int? = null          // 档位
    private var odometerKm: Float? = null      // 里程
    private var rangeMeters: Float? = null    // 续航
    private var batteryPercent: Float? = null  // 电量

    private var identity: VehicleIdentity = VehicleIdentity.UNKNOWN  // 身份信息
    private var uxState: UxState = UxState.UNKNOWN                  // 驾驶状态

    /**
     * 连接车机服务并订阅数据。
     * @param executor 回调线程
     * @param onSnapshot 快照回调
     * @return false 表示当前环境没有 android.car 能力（普通手机 / 非 AAOS）
     */
    fun start(executor: Executor, onSnapshot: (VehicleSnapshot) -> Unit): Boolean {
        if (propertyManager != null) return true  // 已经连接过，直接返回
        this.onSnapshot = onSnapshot   // 设置快照回调

        // 非 AAOS 设备上 createCar 会抛异常：这就是"手机做不到"的第一道分水岭
        val created = try {
            Car.createCar(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Car.createCar 失败（非 AAOS 或不支持），车辆信息不可用", e)
            return false
        }

        val manager = try {
            created.getCarManager(Car.PROPERTY_SERVICE) as? CarPropertyManager
        } catch (e: Exception) {
            Log.w(TAG, "PROPERTY_SERVICE 不可用", e)
            null
        }
        if (manager == null) {
            disconnectQuietly(created)
            return false
        }

        // 1) 静态身份：INFO_* 属性需要 CAR_INFO（普通权限），AAOS 上安装即授予
        identity = readIdentity(manager)

        // 先读一次当前值：不是所有车型都主动推变化，注册回调前页面也得有数据
        speedMs = manager.readFloat(VehiclePropertyIds.PERF_VEHICLE_SPEED)  // 获取车速
        gearRaw = manager.readInt(VehiclePropertyIds.GEAR_SELECTION)  // 获取档位
        odometerKm = manager.readFloat(VehiclePropertyIds.PERF_ODOMETER)  // 获取里程
        rangeMeters = manager.readFloat(VehiclePropertyIds.RANGE_REMAINING)  // 获取续航
        batteryPercent = CarFormat.normalizeBatteryPercent(
            manager.readFloat(VehiclePropertyIds.EV_BATTERY_LEVEL)
        )  // 获取电量（统一成 0-100 百分比）

        // 2) 动态属性：注册回调
        val propertyCallback = object : CarPropertyManager.CarPropertyEventCallback {
            override fun onChangeEvent(value: CarPropertyValue<*>) {
                when (value.propertyId) {
                    VehiclePropertyIds.PERF_VEHICLE_SPEED -> speedMs = value.value as? Float
                    VehiclePropertyIds.GEAR_SELECTION -> gearRaw = value.value as? Int
                    VehiclePropertyIds.PERF_ODOMETER -> odometerKm = value.value as? Float
                    VehiclePropertyIds.RANGE_REMAINING -> rangeMeters = value.value as? Float
                    VehiclePropertyIds.EV_BATTERY_LEVEL ->
                        batteryPercent = CarFormat.normalizeBatteryPercent(value.value as? Float)
                    else -> return
                }
                emit(executor)
            }

            override fun onErrorEvent(propId: Int, zone: Int) = Unit
        }

        // 逐个属性注册：某个属性不支持 / 没权限，只影响它自己，不影响其它数据
        val subscribed = WATCHED_PROPERTIES.count { propId ->
            runCatching {
                manager.registerCallback(
                    propertyCallback, propId, CarPropertyManager.SENSOR_RATE_ONCHANGE
                )
            }.isSuccess
        }
        if (subscribed == 0) {
            Log.w(TAG, "所有车辆属性都不可读（车型不支持或未授予车机权限）")
        }

        // 3) 行驶限制：老平台可能没有该服务，失败不影响其它信息
        val ux = try {
            created.getCarManager(Car.CAR_UX_RESTRICTION_SERVICE) as? CarUxRestrictionsManager
        } catch (e: Exception) {
            Log.w(TAG, "CAR_UX_RESTRICTION_SERVICE 不可用", e)
            null
        }
        // SDK 36 的公开 API 只剩单参 registerListener：回调线程不再由我们指定，
        // 监听器里统一走 emit(executor) 切主线程，所以不受影响
        var uxRegistered = false
        if (ux != null) {
            val listener = CarUxRestrictionsManager.OnUxRestrictionsChangedListener { restrictions ->
                uxState = restrictions.toUxState()
                emit(executor)
            }
            uxRegistered = runCatching { ux.registerListener(listener) }.isSuccess
            if (uxRegistered) {
                // 注册后主动拉一次当前状态，不必等下一次变化
                runCatching {
                    val current = ux.currentCarUxRestrictions
                    uxState = current.toUxState()
                }
            }
        }

        this.car = created
        this.propertyManager = manager
        this.propertyCallback = propertyCallback
        this.uxManager = if (uxRegistered) ux else null

        // 首帧快照：读到的值 / null（不可用）一起推给 UI
        emit(executor)
        return true
    }

    // 车机危险权限（CAR_SPEED / CAR_MILEAGE_3P / CAR_ENERGY）改在 Activity 侧用
    // ActivityCompat.requestPermissions 申请：SDK 36 已移除 Car.requestPermissions。

    /** 页面销毁时务必调用：与注册一一对应地注销，否则 CarService 会持续推数据给已销毁的页面 */
    fun stop() {
        val manager = propertyManager
        val propertyCb = propertyCallback
        if (manager != null && propertyCb != null) {
            WATCHED_PROPERTIES.forEach { propId ->
                runCatching { manager.unregisterCallback(propertyCb, propId) }
            }
        }
        val ux = uxManager
        if (ux != null) {
            runCatching { ux.unregisterListener() }
        }

        propertyManager = null
        propertyCallback = null
        uxManager = null
        onSnapshot = null
        car?.let(::disconnectQuietly)
        car = null
    }

    /**
     * 静态身份：直接读 VHAL 的 INFO_* 属性（需要 CAR_INFO 普通权限）。
     *
     * 为什么不用 CarInfoManager：Android 16（API 36）已将其标记废弃，
     * 且方法改名为 getVehicleId / getManufacturer / getModelYear(返回 String)；
     * 用 CarPropertyManager 读 INFO_* 属性是当前平台推荐、跨版本更稳的写法。
     * VIN（INFO_VIN）需要系统级 CAR_IDENTIFICATION 权限，第三方应用读不到，返回 null。
     */
    private fun readIdentity(manager: CarPropertyManager): VehicleIdentity = VehicleIdentity(
        vin = manager.readString(VehiclePropertyIds.INFO_VIN),
        make = manager.readString(VehiclePropertyIds.INFO_MAKE),
        model = manager.readString(VehiclePropertyIds.INFO_MODEL),
        modelYear = runCatching {
            manager.getIntProperty(VehiclePropertyIds.INFO_MODEL_YEAR, 0)
        }.getOrNull()
    )

    /** 回调在 Binder 线程：先拼好快照，再切到调用方指定的线程（主线程）刷 UI */
    private fun emit(executor: Executor) {
        val snapshot = buildSnapshot()
        executor.execute { onSnapshot?.invoke(snapshot) }
    }

    /** 拼装当前车辆快照：身份 + 状态 + 驾驶限制 */
    private fun buildSnapshot(): VehicleSnapshot = VehicleSnapshot(
        identity = identity,
        status = VehicleStatus(
            speedKmh = speedMs?.times(3.6f), // VHAL 单位是 m/s，换算成 km/h
            gear = gearRaw?.let(::gearLabel),
            odometerKm = odometerKm,
            rangeMeters = rangeMeters,
            batteryPercent = batteryPercent
        ),
        ux = uxState
    )

    /** GEAR 是 VehicleGear 枚举值（P/R/N/D 各占一个 bit），按优先级取一个展示 */
    private fun gearLabel(raw: Int): String? = when {
        raw and VehicleGear.GEAR_PARK != 0 -> "P"
        raw and VehicleGear.GEAR_REVERSE != 0 -> "R"
        raw and VehicleGear.GEAR_NEUTRAL != 0 -> "N"
        raw and VehicleGear.GEAR_DRIVE != 0 -> "D"
        else -> null
    }

    /** 将 CarUxRestrictions 转换为 UxState */
    private fun CarUxRestrictions.toUxState(): UxState = UxState(
        requiresDistractionOptimization = isRequiresDistractionOptimization,
        activeRestrictions = activeRestrictions
    )

    /** 字符串属性（INFO_MAKE / INFO_MODEL / INFO_VIN）没有专用 getter，走带类型的 getProperty */
    private fun CarPropertyManager.readString(propertyId: Int): String? =
        runCatching { getProperty(String::class.java, propertyId, 0)?.value }.getOrNull()

    /** 读取失败（不支持 / 无权限）一律当"没有数据"，页面显示不可用 */
    private fun CarPropertyManager.readFloat(propertyId: Int): Float? =
        runCatching { getFloatProperty(propertyId, 0) }.getOrNull()

    private fun CarPropertyManager.readInt(propertyId: Int): Int? =
        runCatching { getIntProperty(propertyId, 0) }.getOrNull()

    /**
     * 断开车机服务，忽略断开失败。
     */
    private fun disconnectQuietly(car: Car) {
        runCatching { car.disconnect() }
    }

    private companion object {
        const val TAG = "AutomotiveVehicleInfo"

        /** 本页订阅的 VHAL 属性：注册与注销必须用同一份列表 */
        val WATCHED_PROPERTIES = intArrayOf(
            VehiclePropertyIds.PERF_VEHICLE_SPEED,
            VehiclePropertyIds.GEAR_SELECTION,
            VehiclePropertyIds.PERF_ODOMETER,
            VehiclePropertyIds.RANGE_REMAINING,
            VehiclePropertyIds.EV_BATTERY_LEVEL
        )
    }
}

/** 车辆静态身份：全部可空，null = 车型不上报 / 无权限（VIN 需系统权限，第三方应用恒为 null） */
data class VehicleIdentity(
    val vin: String?,
    val make: String?,
    val model: String?,
    val modelYear: Int?
) {
    companion object {
        val UNKNOWN = VehicleIdentity(null, null, null, null)
    }
}

/** 实时行驶状态：null 表示该属性读不到（车型不支持 / 未授权） */
data class VehicleStatus(
    val speedKmh: Float?,
    val gear: String?,
    val odometerKm: Float?,
    val rangeMeters: Float?,
    val batteryPercent: Float?
)

/** 驾驶限制：requiresDistractionOptimization 为 null 表示当前环境没有 UX 限制服务 */
data class UxState(
    val requiresDistractionOptimization: Boolean?,
    val activeRestrictions: Int
) {
    companion object {
        val UNKNOWN = UxState(null, 0)
    }
}

/** 一次完整快照：身份 + 实时状态 + 驾驶限制 */
data class VehicleSnapshot(
    val identity: VehicleIdentity,
    val status: VehicleStatus,
    val ux: UxState
)