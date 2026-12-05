package com.example.zbcardemo.shared

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.OnRequestPermissionsListener
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarLocation
import androidx.car.app.model.CarText
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ForegroundCarColorSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Metadata
import androidx.car.app.model.OnContentRefreshListener
import androidx.car.app.model.Place
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.model.UsageStatus
import com.example.zbcardemo.domain.usecase.FilterReachableStationsUseCase
import com.example.zbcardemo.domain.usecase.GetNearbyStationsUseCase
import com.example.zbcardemo.utils.time.TimeUtils
import io.reactivex.disposables.CompositeDisposable
import kotlin.math.roundToInt

/**
 * 车机端首页：附近充电桩列表（可选地图）。
 *
 * 两套模板，共用一个行构造器，信息与原生列表页对齐：
 * - 状态色点（四色）+ 名称
 * - 距离 · 状态文案 · 空闲 x/y
 * - 地址 · 更新时间 · 实时/缓存
 *
 * 模板选择由 [TemplateUiSettings.mapEnabled] 决定：
 * - 默认列表版 ListTemplate：不依赖宿主地图，行数更多，信息与原生列表页一致；
 * - 地图版 PlaceListMapTemplate：地图由宿主绘制，只有宿主真能渲染瓦片时才有内容，
 *   需在车机原生页侧边栏手动开启。
 *
 * 地图版必须注意：`ModelUtils.validateAllNonBrowsableRowsHaveDistance` 要求非 browsable 行
 * 带 DistanceSpan，否则 setItemList 直接抛异常、宿主杀进程，见 [stationRow]。
 */
class StationListScreen(carContext: CarContext) : Screen(carContext) {

    private val getNearbyStations = ChargingDataModule.getNearbyStationsUseCase
    private val filterReachableStations = ChargingDataModule.filterReachableStationsUseCase
    private val disposables = CompositeDisposable()

    /** 车辆能量信息：AAOS 能读到真实续航；Android Auto / 无该能力时保持 UNKNOWN，列表不过滤 */
    private val energyMonitor = CarEnergyMonitor(carContext)
    private var evSnapshot: CarEnergyMonitor.EvSnapshot = CarEnergyMonitor.EvSnapshot.UNKNOWN

    private var stations: List<ChargingStationEntity> = emptyList()
    private var statusText: String = "正在加载附近充电桩…"
    private var loading: Boolean = true

    /** 地图锚点：优先当前定位，取不到时用演示坐标 */
    private var anchorLatitude: Double = DEMO_LATITUDE
    private var anchorLongitude: Double = DEMO_LONGITUDE

    /**
     * 是否真的拿到了可用定位。
     * 不能只看权限：授权了但没有定位数据时，若把 currentLocation 交给宿主，部分宿主会因为
     * 找不到中心点而不渲染地图，所以只有拿到 lastKnownLocation 才启用。
     */
    private var hasLocationFix: Boolean = false

    init {
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) {
                    energyMonitor.stop()
                    disposables.dispose()
                }
            }
        )
        // 先按已有锚点出结果，再尝试授权定位：授权成功后按真实位置重查，避免一直卡在加载态
        applyLastKnownLocation()
        load()
        requestLocationPermission()
        // 订阅车辆剩余续航：回调切到主线程，拿到数据后直接重算列表
        energyMonitor.start(carContext.mainExecutor) { snapshot ->
            evSnapshot = snapshot
            invalidate()
        }
    }

    /**
     * 查询附近充电桩。
     * @param showLoading 刷新时传 false：模板的 loading 态会清空列表，刷新时列表应当保持可见
     */
    private fun load(showLoading: Boolean = true) {
        if (showLoading) {
            loading = true
            statusText = "正在加载附近充电桩…"
            invalidate()
        }

        getNearbyStations(
            GetNearbyStationsUseCase.Param(
                latitude = anchorLatitude,
                longitude = anchorLongitude
            )
        ).subscribe(
            { list ->
                stations = list
                loading = false
                statusText = if (list.isEmpty()) "附近暂无充电桩" else "共 ${list.size} 个充电桩"
                invalidate()
            },
            { error ->
                stations = emptyList()
                loading = false
                statusText = "加载失败：${error.message ?: "未知错误"}"
                invalidate()
            }
        ).let { disposables.add(it) }
    }

    /** 刷新：先把模拟续航重算一遍（侧边栏可能刚改过），再拉最新数据 */
    private fun refreshAll() {
        energyMonitor.refreshSimulation()
        load(showLoading = false)
    }

    override fun onGetTemplate(): Template {
        // 可达性判定交给领域层用例，这里只负责把结果映射成模板文案
        val reachable = filterReachableStations(stations, evSnapshot.rangeRemainingMeters)
        val title = buildTitle(reachable)
        return runCatching {
            if (TemplateUiSettings.mapEnabled) {
                buildMapTemplate(reachable, title)
            } else {
                buildListTemplate(reachable, title)
            }
        }.getOrElse {
            // 宿主不支持地图模板 / 行校验不通过时宁可降级成列表，也不要让宿主杀掉进程
            buildListTemplate(reachable, title)
        }
    }

    /** 标题与原生一致地给出数量；有续航时再补「可达 X km」，有电量就补电量 */
    private fun buildTitle(reachable: FilterReachableStationsUseCase.Result): String {
        val reachableKm = reachable.reachableMeters?.let { it / 1000.0 }
        val batterySuffix = evSnapshot.batteryPercent?.let { " · 电量 ${it.roundToInt()}%" }.orEmpty()
        val countSuffix = " · ${reachable.stations.size} 个"
        return if (reachableKm != null) {
            "附近充电桩$countSuffix · 可达 ${CarFormat.km(reachableKm)}$batterySuffix"
        } else {
            "附近充电桩$countSuffix$batterySuffix"
        }
    }

    /** 地图版：宿主绘制地图，支持下拉刷新，行数受宿主限制 */
    private fun buildMapTemplate(
        reachable: FilterReachableStationsUseCase.Result,
        title: String
    ): Template {
        val builder = PlaceListMapTemplate.Builder()
            .setTitle(title)
            .setAnchor(anchorPlace())
            .setCurrentLocationEnabled(hasLocationFix)
            .setHeaderAction(Action.APP_ICON)
            .setOnContentRefreshListener(
                OnContentRefreshListener {
                    refreshAll()
                    true
                }
            )

        // loading 与 itemList 互斥：同时设置会被模板校验直接抛 IllegalArgumentException
        return if (loading) {
            builder.setLoading(true).build()
        } else {
            builder.setItemList(
                buildItemList(
                    reachable,
                    limit = MAX_MAP_ITEMS,
                    withSummary = false,
                    withRefreshRow = false,
                    withMarker = true
                )
            ).build()
        }
    }

    /** 列表版：不依赖宿主地图，行数更多；ListTemplate 没有下拉刷新，补一行显式的「立即刷新」 */
    private fun buildListTemplate(
        reachable: FilterReachableStationsUseCase.Result,
        title: String
    ): Template {
        val builder = ListTemplate.Builder()
            .setTitle(title)
            .setHeaderAction(Action.APP_ICON)

        return if (loading) {
            builder.setLoading(true).build()
        } else {
            builder.setSingleList(
                buildItemList(
                    reachable,
                    limit = MAX_LIST_ITEMS,
                    withSummary = true,
                    withRefreshRow = true,
                    withMarker = false
                )
            ).build()
        }
    }

    private fun buildItemList(
        reachable: FilterReachableStationsUseCase.Result,
        limit: Int,
        withSummary: Boolean,
        withRefreshRow: Boolean,
        withMarker: Boolean
    ): ItemList {
        val list = ItemList.Builder().setNoItemsMessage(noItemsMessage(reachable))

        // 列表版把原生页顶部的「共 N 个 · 可达 X · 已过滤 M 个」搬过来；
        // 地图版不能有这种无距离的行，会被 ModelUtils 校验拦下
        if (withSummary) list.addItem(summaryRow(reachable))

        reachable.stations.take(limit).forEach { station ->
            list.addItem(stationRow(station, withMarker))
        }
        if (withRefreshRow) {
            list.addItem(
                Row.Builder()
                    .setTitle(CarText.create("立即刷新"))
                    .addText(CarText.create("重新拉取附近充电桩与实时状态"))
                    .setOnClickListener { refreshAll() }
                    .build()
            )
        }

        return list.build()
    }

    /** 顶部汇总行：与原生列表页的续航提示条文案一致 */
    private fun summaryRow(reachable: FilterReachableStationsUseCase.Result): Row {
        val reachableText = reachable.reachableMeters
            ?.let { " · 可达 ${CarFormat.km(it / 1000.0)}" }
            .orEmpty()
        val excludedText = if (reachable.excluded > 0) {
            " · 已过滤 ${reachable.excluded} 个超续航"
        } else {
            ""
        }
        return Row.Builder()
            .setTitle(CarText.create("$statusText$reachableText$excludedText"))
            .build()
    }

    /**
     * 一行 = 原生列表卡片的等价信息：
     * 标题（状态色点 + 名称）、第二行（距离/状态/空闲）、第三行（地址/更新时间/来源）。
     *
     * 地图模板对 Row 有硬校验（ModelUtils.validateAllNonBrowsableRowsHaveDistance）：
     * 非 browsable 的行必须带 DistanceSpan，所以距离必须包成带 span 的 CarText；
     * 距离未知时给不出 span，退化成 browsable 行绕过校验。
     */
    private fun stationRow(station: ChargingStationEntity, withMarker: Boolean): Row {
        val builder = Row.Builder()
            .setTitle(titleText(station))
            .addText(metaText(station))
            .addText(secondaryText(station))
            .setOnClickListener {
                screenManager.push(StationDetailScreen(carContext, station.id, station.name))
            }

        // 只有地图模板会用到 Place 元数据去打点，列表模板里 Metadata 没有意义
        if (withMarker) builder.setMetadata(placeMetadataOf(station))

        if (station.distanceMeters == null) {
            builder.setBrowsable(true)
        }
        return builder.build()
    }

    /**
     * 标题只能是「符号 + 名称」。
     *
     * Row.setTitle 用的是 CarTextConstraints.TEXT_AND_ICON，不允许 ForegroundCarColorSpan，
     * 带了颜色宿主会扔 IllegalArgumentException 直接杀进程；颜色只能放在 addText 里
     * （TEXT_WITH_COLORS_AND_ICON 才允许着色）。
     */
    private fun titleText(station: ChargingStationEntity): CarText =
        CarText.create("${glyph(station.usageStatus)} ${station.name}")

    /** 距离（DistanceSpan）· 状态文案（着色）· 空闲枪数 */
    private fun metaText(station: ChargingStationEntity): CarText {
        val distanceLabel = formatDistance(station.distanceMeters)
        val status = statusLabel(station.usageStatus)
        val text = SpannableString(
            "$distanceLabel · $status · 空闲 ${station.connectorAvailable}/${station.connectorTotal}"
        )

        station.distanceMeters?.let { meters ->
            val distance = if (meters < 1000) {
                Distance.create(meters, Distance.UNIT_METERS)
            } else {
                Distance.create(meters / 1000.0, Distance.UNIT_KILOMETERS)
            }
            text.setSpan(
                DistanceSpan.create(distance),
                0,
                distanceLabel.length,
                Spanned.SPAN_INCLUSIVE_INCLUSIVE
            )
        }

        val statusStart = distanceLabel.length + 3
        text.setSpan(
            ForegroundCarColorSpan.create(statusColor(station.usageStatus)),
            statusStart,
            statusStart + status.length,
            Spanned.SPAN_INCLUSIVE_INCLUSIVE
        )
        return CarText.create(text)
    }

    /** 地址 · 电价 · 更新于 X · 实时/缓存（与原生 item 底行的 tvPrice / tvUpdated 对齐） */
    private fun secondaryText(station: ChargingStationEntity): CarText {
        val address = station.address ?: "未知地址"
        val price = station.pricePerKwh?.let { "¥%.2f/kWh".format(it) } ?: "电价未知"
        val updated = TimeUtils.friendlyTimeAgo(station.updateTime)
        return CarText.create("$address · $price · 更新于 $updated · ${sourceLabel(station.source)}")
    }

    private fun sourceLabel(source: DataSourceType): String = when (source) {
        DataSourceType.NETWORK -> "实时"
        DataSourceType.CACHE -> "缓存"
    }

    /** 过滤后为空要区分两种原因：附近本来就没有桩，还是有桩但都超出续航 */
    private fun noItemsMessage(reachable: FilterReachableStationsUseCase.Result): String {
        if (stations.isEmpty()) return statusText
        val reachableMeters = reachable.reachableMeters ?: return statusText
        return "续航约 ${CarFormat.km(reachableMeters / 1000.0)} 内暂无可达充电桩"
    }

    /** 锚点：始终有效（定位优先，取不到用演示坐标），避免宿主因无中心点而不画地图 */
    private fun anchorPlace(): Place =
        Place.Builder(CarLocation.create(anchorLatitude, anchorLongitude)).build()

    /** 把充电桩的经纬度 + 使用情况颜色塞进 Row 的元数据，宿主据此在地图上打点 */
    private fun placeMetadataOf(station: ChargingStationEntity): Metadata {
        val place = Place.Builder(CarLocation.create(station.latitude, station.longitude))
            .setMarker(
                PlaceMarker.Builder()
                    .setColor(statusColor(station.usageStatus))
                    .build()
            )
            .build()
        return Metadata.Builder().setPlace(place).build()
    }

    /**
     * 四种使用情况映射到宿主预设色（与原生页四色含义一致）。
     *
     * 不能用 createCustom：宿主默认不支持自定义色，会报
     * "Car color type is not allowed: [type: CUSTOM...]" 并丢掉该模板。
     */
    private fun statusColor(status: UsageStatus): CarColor = when (status) {
        UsageStatus.AVAILABLE -> CarColor.GREEN
        UsageStatus.BUSY -> CarColor.YELLOW
        UsageStatus.FULL -> CarColor.RED
        UsageStatus.OFFLINE -> CarColor.SECONDARY
    }

    // ===== 定位 =====

    private fun hasLocationPermission(): Boolean =
        carContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 定位不能再用 Activity 的 API：模板里没有 Activity，读平台 LocationManager 的
     * lastKnownLocation 是模板环境下最省事、且 Android Auto / AAOS 都能用的方式。
     */
    private fun applyLastKnownLocation() {
        if (!hasLocationPermission()) return
        val location: Location? = runCatching {
            val manager = carContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return
            manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()

        if (location != null) {
            anchorLatitude = location.latitude
            anchorLongitude = location.longitude
            hasLocationFix = true
        }
    }

    /** 模板宿主的权限弹窗由宿主渲染，应用只负责发起请求 */
    private fun requestLocationPermission() {
        if (hasLocationPermission()) return
        runCatching {
            carContext.requestPermissions(
                listOf(Manifest.permission.ACCESS_FINE_LOCATION),
                carContext.mainExecutor,
                OnRequestPermissionsListener { granted, _ ->
                    if (granted.contains(Manifest.permission.ACCESS_FINE_LOCATION)) {
                        applyLastKnownLocation()
                        load(showLoading = false)
                    }
                }
            )
        }
    }

    // ===== 文案 =====

    private fun formatDistance(meters: Double?): String = when {
        meters == null -> "距离未知"
        meters < 1000 -> "${meters.toInt()} m"
        else -> "%.1f km".format(meters / 1000)
    }

    companion object {
        private const val DEMO_LATITUDE = 39.9087
        private const val DEMO_LONGITUDE = 116.3975

        /** 地图模板宿主通常最多展示 6 行，超出会被截断 */
        private const val MAX_MAP_ITEMS = 6

        /** 列表模板没有地图占位，可以多放几行（原生首屏约 5 行） */
        private const val MAX_LIST_ITEMS = 8

        /** 车机模板不支持自定义颜色，用符号区分使用情况 */
        fun glyph(status: UsageStatus): String = when (status) {
            UsageStatus.AVAILABLE -> "●"
            UsageStatus.BUSY -> "◐"
            UsageStatus.FULL -> "○"
            UsageStatus.OFFLINE -> "—"
        }

        fun statusLabel(status: UsageStatus): String = when (status) {
            UsageStatus.AVAILABLE -> "空闲充足"
            UsageStatus.BUSY -> "较为繁忙"
            UsageStatus.FULL -> "已全部占用"
            UsageStatus.OFFLINE -> "暂停/维护"
        }
    }
}
