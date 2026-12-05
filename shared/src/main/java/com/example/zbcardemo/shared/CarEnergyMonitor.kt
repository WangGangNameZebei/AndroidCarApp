package com.example.zbcardemo.shared

import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.EnergyLevel
import com.example.zbcardemo.data.di.ChargingDataModule
import java.util.concurrent.Executor

/**
 * 车辆能量信息（剩余续航 / 电量）读取器。
 *
 * 能力来源：Car App Library 的硬件 API，走 `androidx.car.app.hardware`：
 * - 只有 AAOS 宿主才具备该能力（实现类 AutomotiveCarHardwareManager 由 app-automotive 注入）；
 * - Android Auto 投屏、或宿主 Car API 等级 < 3 时会直接抛异常；
 * - 所以这里的对外语义是"尽力而为"：拿到就回调，拿不到就返回 false，绝不让车机页面崩溃。
 *
 * 注意：模板里没有 Activity，不能用 ActivityCompat.requestPermissions，
 * 硬件信息也不需要本应用申请 android.car 权限——由车机宿主（templated host）代为读取。
 * 原生页（MainActivity / Fragment）没有模板宿主，可注入 [HardwareSource]：
 * `:automotive` 的 AutomotiveEnergySource 用 CarPropertyManager 直接读 VHAL，
 * 模拟来源与模板页共用同一份 VehicleStateSimulator，保证两端“可达 X km”口径一致。
 *
 * 调试：若在侧边栏开启了「模拟车辆续航」，模拟值优先于真实数据（见 VehicleStateSimulator），
 * 以便在无 EV 数据的模拟器 / Android Auto 上演示「可达 X km + 过滤」。
 */
class CarEnergyMonitor private constructor(
    /** 调试用模拟续航来源；返回 null 表示没有开启模拟，走真实数据 */
    private val simulatedState: () -> EvSnapshot?,
    /** 真实数据来源：模板页走 Car App Library，原生页走 android.car（见 [HardwareSource]） */
    private val hardware: HardwareSource?
) {

    /**
     * 真实车辆数据来源。两个实现：
     * - 模板页：CarAppHardwareSource（androidx.car.app.hardware，由宿主代读）；
     * - 原生页：AutomotiveEnergySource（:automotive，CarPropertyManager 读 VHAL）。
     */
    interface HardwareSource {
        /** 当前是否已接上真实数据来源 */
        val isSupported: Boolean

        /** 订阅成功返回 true；不支持 / 无权限时返回 false，调用方按“续航未知”降级 */
        fun start(executor: Executor, onSnapshot: (EvSnapshot) -> Unit): Boolean

        fun stop()
    }

    /** 原生页无真实数据来源时：只保留模拟值 */
    constructor() : this(DEFAULT_SIMULATED, null)

    /** 模板页：宿主提供 Car App Library 硬件服务（androidx.car.app.hardware） */
    constructor(carContext: CarContext) : this(DEFAULT_SIMULATED, CarAppHardwareSource(carContext))

    /** 原生页：注入 android.car 的 CarPropertyManager 数据来源（真车续航） */
    constructor(hardware: HardwareSource) : this(DEFAULT_SIMULATED, hardware)

    /**
     * 一次能量快照。字段为 null 表示该车型没有上报该项（不是 0）。
     */
    data class EvSnapshot(
        val rangeRemainingMeters: Float?,
        val batteryPercent: Float?
    ) {
        val hasRange: Boolean get() = rangeRemainingMeters != null && rangeRemainingMeters > 0f

        companion object {
            /** 无车辆数据时的占位值，UI 据此跳过续航过滤 */
            val UNKNOWN = EvSnapshot(null, null)
        }
    }

    private var onEnergyCallback: ((EvSnapshot) -> Unit)? = null

    /** 最近一次真实硬件回调（未合并模拟值）；关掉模拟后续播它，避免页面停在旧模拟续航上 */
    private var lastHardwareSnapshot: EvSnapshot? = null

    /** 当前是否已接上真实车辆数据来源（模板宿主硬件 API / 原生 CarPropertyManager） */
    val isSupported: Boolean get() = hardware?.isSupported == true

    /**
     * 订阅能量变化，回调在传入的 executor 上执行（传主线程即可直接刷新模板）。
     *
     * @return true 表示订阅成功；false 表示没有可用数据来源，调用方应按"续航未知"降级
     */
    fun start(executor: Executor, onEnergy: (EvSnapshot) -> Unit): Boolean {
        onEnergyCallback = onEnergy
        // 先给一次模拟值：模拟器/Android Auto 上可能永远等不到真实回调，否则过滤永远不会触发
        simulatedState()?.let(onEnergy)

        val source = hardware ?: return false
        return source.start(executor) { snapshot ->
            lastHardwareSnapshot = snapshot
            onEnergy(mergeSimulation(snapshot))
        }
    }

    /** 页面销毁时务必调用，否则数据来源会一直持有回调 */
    fun stop() {
        hardware?.stop()
        lastHardwareSnapshot = null
        onEnergyCallback = null
    }

    /**
     * 侧边栏改了模拟续航后，让页面立即用新值重算（模板下拉刷新、原生页开关变化时调用）。
     * 不依赖数据来源是否可用，所以模拟演示在所有环境都能生效；
     * 关掉模拟时回放最近一次真实快照（没有则清空），否则页面会停留在上一次的模拟续航。
     */
    fun refreshSimulation() {
        val callback = onEnergyCallback ?: return
        val simulated = simulatedState()
        when {
            simulated != null -> callback(simulated)
            else -> callback(lastHardwareSnapshot ?: EvSnapshot.UNKNOWN)
        }
    }

    /** 模拟值优先：有模拟续航时覆盖真实续航；真实电量缺失时用模拟电量补上 */
    private fun mergeSimulation(snapshot: EvSnapshot): EvSnapshot {
        val simulated = simulatedState() ?: return snapshot
        return EvSnapshot(
            rangeRemainingMeters = simulated.rangeRemainingMeters,
            batteryPercent = simulated.batteryPercent ?: snapshot.batteryPercent
        )
    }

    companion object {
        /** 默认模拟来源：读侧边栏「模拟车辆续航」，未开启时返回 null 走真实数据 */
        private val DEFAULT_SIMULATED: () -> EvSnapshot? = {
            val simulator = ChargingDataModule.vehicleStateSimulator
            simulator.rangeMeters?.let { EvSnapshot(it, simulator.batteryPercent) }
        }
    }
}

/**
 * 模板页的真实数据来源：Car App Library 硬件 API。
 * 宿主不支持（Android Auto、Car API 等级 < 3）时 getCarService 会抛异常，统一降级为 false。
 */
private class CarAppHardwareSource(
    private val carContext: CarContext
) : CarEnergyMonitor.HardwareSource {

    private var carInfo: CarInfo? = null
    private var energyListener: OnCarDataAvailableListener<EnergyLevel>? = null

    override val isSupported: Boolean get() = carInfo != null

    override fun start(
        executor: Executor,
        onSnapshot: (CarEnergyMonitor.EvSnapshot) -> Unit
    ): Boolean {
        if (carInfo != null) return true

        // 宿主不支持硬件服务时，getCarService 会抛 IllegalArgumentException /
        // IllegalStateException / UnsupportedOperationException，统一按“不支持”处理
        val info = runCatching {
            carContext.getCarService(CarHardwareManager::class.java).carInfo
        }.getOrNull() ?: return false

        val listener = OnCarDataAvailableListener<EnergyLevel> { level ->
            onSnapshot(level.toSnapshot())
        }
        val registered = runCatching { info.addEnergyLevelListener(executor, listener) }.isSuccess
        if (registered) {
            carInfo = info
            energyListener = listener
        }
        return registered
    }

    override fun stop() {
        val info = carInfo
        val listener = energyListener
        if (info != null && listener != null) {
            runCatching { info.removeEnergyLevelListener(listener) }
        }
        carInfo = null
        energyListener = null
    }

    private fun EnergyLevel.toSnapshot(): CarEnergyMonitor.EvSnapshot = CarEnergyMonitor.EvSnapshot(
        rangeRemainingMeters = rangeRemainingMeters?.successValue(),
        // 宿主上报口径不一（0-100 或 0.01% 定点），统一归一化后再交给 UI
        batteryPercent = CarFormat.normalizeBatteryPercent(batteryPercent?.successValue())
    )

    /** CarValue 只有 STATUS_SUCCESS 时值才有意义，其余（UNKNOWN/UNIMPLEMENTED/UNAVAILABLE）一律当没有数据 */
    private fun CarValue<Float>.successValue(): Float? =
        if (status == CarValue.STATUS_SUCCESS) value else null
}
