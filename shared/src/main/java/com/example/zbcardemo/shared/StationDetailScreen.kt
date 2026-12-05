package com.example.zbcardemo.shared

import android.content.Intent
import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarText
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.usecase.ObserveStationRealtimeUseCase
import com.example.zbcardemo.utils.time.TimeUtils
import io.reactivex.disposables.CompositeDisposable
import kotlin.math.roundToInt

/**
 * 车机端充电桩详情页：实时使用情况 + 续航余量 + 一键导航，每 15 秒自动刷新。
 * 复用 ObserveStationRealtimeUseCase（:domain）与 data 层链路。
 *
 * 相比首页多做了两件"车机才有意义"的事：
 * 1) 把车辆剩余续航和到站距离合成一句"到站后约剩多少"，帮司机判断来不来得及；
 * 2) 底部 ActionStrip 提供"导航到此"，通过 CarContext.ACTION_NAVIGATE 交给车机导航应用。
 */
class StationDetailScreen(
    carContext: CarContext,
    private val stationId: String,
    private val stationName: String
) : Screen(carContext) {

    private val observeRealtime = ChargingDataModule.observeStationRealtimeUseCase
    private val disposables = CompositeDisposable()

    /** 与首页同一套能量读取：AAOS 才有数据，取不到时"续航余量"降级为提示文案 */
    private val energyMonitor = CarEnergyMonitor(carContext)
    private var evSnapshot: CarEnergyMonitor.EvSnapshot = CarEnergyMonitor.EvSnapshot.UNKNOWN

    private var station: ChargingStationEntity? = null
    private var errorText: String? = null

    /** 首次加载/手动刷新期间显示模板自带 loading（ListTemplate.setLoading） */
    private var loading: Boolean = true

    init {
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) {
                    energyMonitor.stop()
                    disposables.dispose()
                }
            }
        )
        subscribeRealtime()
        // 续航变化时重算"续航余量"那一行
        energyMonitor.start(carContext.mainExecutor) { snapshot ->
            evSnapshot = snapshot
            invalidate()
        }
    }

    private fun subscribeRealtime() {
        loading = true
        invalidate()
        observeRealtime(stationId, ObserveStationRealtimeUseCase.DEFAULT_INTERVAL_SECONDS)
            .subscribe(
                { entity ->
                    station = entity
                    errorText = null
                    loading = false
                    invalidate()
                },
                { error ->
                    errorText = error.message ?: "实时状态获取失败"
                    loading = false
                    invalidate()
                }
            ).let { disposables.add(it) }
    }

    private fun refreshNow() {
        // 侧边栏可能刚改过模拟续航，刷新时重算一次
        energyMonitor.refreshSimulation()
        loading = true
        invalidate()
        ChargingDataModule.repository.refreshStationRealtime(stationId)
            .subscribe(
                { entity ->
                    station = entity
                    errorText = null
                    loading = false
                    invalidate()
                },
                { error ->
                    errorText = error.message ?: "刷新失败"
                    loading = false
                    invalidate()
                }
            ).let { disposables.add(it) }
    }

    override fun onGetTemplate(): Template {
        // 接口等待期间用模板自带 loading：宿主显示转圈，避免只剩"正在获取实时状态…"文字
        if (loading) {
            return ListTemplate.Builder()
                .setTitle(stationName)
                .setLoading(true)
                .setHeaderAction(Action.APP_ICON)
                .build()
        }

        val section = ItemList.Builder()

        val current = station
        if (current == null) {
            section.addItem(
                Row.Builder()
                    .setTitle(CarText.create(errorText ?: "正在获取实时状态…"))
                    .build()
            )
        } else {
            section.addItem(
                Row.Builder()
                    .setTitle(
                        CarText.create(
                            "使用情况：" + StationListScreen.glyph(current.usageStatus) + " " +
                                StationListScreen.statusLabel(current.usageStatus)
                        )
                    )
                    .build()
            )
            // 续航余量紧跟使用情况：司机第一关心"来不来得及"
            section.addItem(rangeMarginRow(current))
            section.addItem(navigationRow())
            section.addItem(field("空闲枪数", "${current.connectorAvailable} / ${current.connectorTotal}"))
            section.addItem(field("占用枪数", current.connectorOccupied.toString()))
            section.addItem(field("价格", current.pricePerKwh?.let { "¥%.2f / kWh".format(it) } ?: "未知"))
            section.addItem(field("距离", distanceText(current)))
            section.addItem(field("地址", current.address ?: "未知地址"))
            section.addItem(field("更新时间", TimeUtils.friendlyTimeAgo(current.updateTime)))
            section.addItem(field("数据来源", sourceLabel(current.source)))
        }

        if (errorText != null && current != null) {
            section.addItem(Row.Builder().setTitle(CarText.create(errorText!!)).build())
        }

        section.addItem(
            Row.Builder()
                .setTitle(CarText.create("立即刷新"))
                .setOnClickListener { refreshNow() }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle(stationName)
            .setSingleList(section.build())
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(navigateActionStrip())
            .build()
    }

    /**
     * 导航入口同时做成一条可点的行：部分车机宿主的 ActionStrip 只能触屏点，
     * 旋钮/方向键用户需要一个行级入口（旋钮能直接选中行）。
     */
    private fun navigationRow(): Row =
        Row.Builder()
            .setTitle(CarText.create("导航到此"))
            .addText(CarText.create("交给车机导航应用规划路线"))
            .setOnClickListener { navigateToStation() }
            .build()

    /**
     * 底部主按钮「导航到此」。
     *
     * 车机端不能自己 startActivity，必须把"去某地"的意图交给模板宿主，
     * 由宿主路由到车机上已安装的导航应用（手机端走 ChargingStationNavigator，思路一致）。
     */
    private fun navigateActionStrip(): ActionStrip =
        ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("导航到此")
                    .setOnClickListener { navigateToStation() }
                    .build()
            )
            .build()

    private fun navigateToStation() {
        val target = station
        if (target == null) {
            errorText = "桩信息还没加载出来，暂时无法导航"
            invalidate()
            return
        }

        // geo:lat,lng?q=lat,lng(名称) 是车机导航应用普遍支持的标准写法
        val uri = Uri.parse(
            "geo:${target.latitude},${target.longitude}" +
                "?q=${target.latitude},${target.longitude}(${Uri.encode(target.name)})"
        )
        val intent = Intent(CarContext.ACTION_NAVIGATE, uri)

        // 宿主没装导航应用 / 不支持该 action 时可能直接抛异常，兜住并回显，避免模板异常退出
        runCatching { carContext.startCarApp(intent) }
            .onFailure { error ->
                errorText = "无法启动车机导航：${error.message ?: "宿主未安装导航应用"}"
                invalidate()
            }
    }

    /**
     * 续航余量 = 车辆剩余续航 - 到站距离。
     *
     * 这里展示的是"物理余量"；首页列表的过滤用的是领域层的 80% 安全系数。
     * 两者口径不同，所以文案只说"到站后约剩"，不写"可达/不可达"，避免与列表结论打架。
     */
    private fun rangeMarginRow(current: ChargingStationEntity): Row {
        val rangeMeters = evSnapshot.rangeRemainingMeters
        val distanceMeters = current.distanceMeters

        val text = when {
            rangeMeters == null -> evSnapshot.batteryPercent
                ?.let { "车辆未上报剩余续航（电量 ${it.roundToInt()}%）" }
                ?: "车辆未上报剩余续航"
            distanceMeters == null -> "剩余续航 ${CarFormat.km(rangeMeters / 1000.0)} · 到站距离未知"
            rangeMeters >= distanceMeters ->
                "到站后约剩 ${CarFormat.km((rangeMeters - distanceMeters) / 1000.0)}" +
                    "（续航 ${CarFormat.km(rangeMeters / 1000.0)} / 距离 ${CarFormat.km(distanceMeters / 1000.0)}）"
            else ->
                "超出续航 ${CarFormat.km((distanceMeters - rangeMeters) / 1000.0)}，不建议前往"
        }

        return field("续航余量", text)
    }

    private fun field(title: String, value: String): Row {
        return Row.Builder()
            .setTitle(CarText.create(title))
            .addText(CarText.create(value))
            .build()
    }

    private fun sourceLabel(source: DataSourceType): String = when (source) {
        DataSourceType.NETWORK -> "实时"
        DataSourceType.CACHE -> "缓存"
    }

    /** 与原生详情页的 tvDistance 对齐：不足 1km 用米，其余按 km 展示 */
    private fun distanceText(current: ChargingStationEntity): String {
        val meters = current.distanceMeters ?: return "距离未知"
        return if (meters < 1000) "${meters.toInt()} m" else CarFormat.km(meters / 1000.0)
    }
}
