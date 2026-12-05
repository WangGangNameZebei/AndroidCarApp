package com.example.zbcardemo.activity.home_activity

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.zbcardemo.R
import com.example.zbcardemo.activity.detail_activity.ChargingStationDetailActivity
import com.example.zbcardemo.adapter.ChargingStationListAdapter
import com.example.zbcardemo.base.BaseFragment
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.UsageStatus
import com.example.zbcardemo.domain.usecase.FilterReachableStationsUseCase
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.shared.CarFormat
import com.example.zbcardemo.utils.map.MapCoordinates
import com.example.zbcardemo.utils.map.MapTileSources
import com.example.zbcardemo.viewmodel.ChargingStationViewModel
import com.example.zbcardemo.viewmodel.ChargingUiState
import com.example.zbcardemo.widget.ChargingStationInfoWindow
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

/**
 * 车机端首页：左侧附近充电桩列表，右侧地图标注位置（osmdroid / OpenStreetMap）。
 *
 * 数据来自 [com.example.zbcardemo.viewmodel.ChargingStationViewModel]（复用 Clean 链路），地图与列表共用同一份
 * [com.example.zbcardemo.domain.model.ChargingStationEntity]：Marker 颜色与列表状态色一致，点击条目地图联动定位并进入详情页。
 */
class ChargingStationListFragment : BaseFragment() {

    private val viewModel: ChargingStationViewModel by lazy {
        ViewModelProvider(this)[ChargingStationViewModel::class.java]
    }

    /** 列表页专用适配器，命名带页面名前缀（页面名 + 组件类型） */
    private val adapter = ChargingStationListAdapter()

    /** 可达性判定与模板页同源：续航来自 CarEnergyMonitor，规则来自领域层用例 */
    private val filterReachableStations = ChargingDataModule.filterReachableStationsUseCase

    /** 原生页没有模板宿主，只接模拟续航，取不到时按“续航未知”降级 */
    private var energyMonitor: CarEnergyMonitor? = null
    private var evSnapshot: CarEnergyMonitor.EvSnapshot = CarEnergyMonitor.EvSnapshot.UNKNOWN

    /** 未过滤的原始列表：续航变化时据此重算，避免在已过滤结果上二次过滤 */
    private var rawStations: List<ChargingStationEntity> = emptyList()

    /** 上一次渲染的站点 id：只有集合变化才重置地图视野，续航回调不至于打断用户拖动 */
    private var renderedStationIds: List<String> = emptyList()

    private lateinit var rvStations: RecyclerView
    private lateinit var mapView: MapView

    /** 地图气泡（所有 Marker 共用一个实例）：点击气泡进入详情页 */
    private lateinit var stationInfoWindow: ChargingStationInfoWindow

    override fun layoutId(): Int = R.layout.fragment_station_list

    override fun initView(view: View) {
        // RecyclerView 三件套：布局管理器 + 分割线 + 适配器
        rvStations = view.findViewById(R.id.rvStations)
        rvStations.layoutManager = LinearLayoutManager(requireContext())
        rvStations.addItemDecoration(
            DividerItemDecoration(
                requireContext(), DividerItemDecoration.VERTICAL
            )
        )
        rvStations.adapter = adapter

        setupMap(view)

        // 点击列表条目：地图先联动定位，再进入详情页（详情页提供导航）
        adapter.setOnItemClickListener { _, _, position ->
            val station = adapter.getItem(position)
            focusOnStation(station)
            startActivity(
                ChargingStationDetailActivity.intent(requireContext(), station.id, station.name)
            )
        }
    }

    override fun initData() {
        viewModel.uiState.subscribeOnMain { state -> renderState(state) }
        startEnergyMonitor()

        // 以北京国贸为中心查询附近充电桩；debug 构建内部走假数据源
        viewModel.loadNearbyStations(latitude = DEFAULT_LAT, longitude = DEFAULT_LNG)
    }

    /**
     * 与模板页同一个 [CarEnergyMonitor]：模拟来源相同，真实数据分别来自宿主硬件 API（模板页）
     * 与 [AutomotiveEnergySource]（原生页，CarPropertyManager 读 VHAL）。
     * 回调切主线程后按同一套规则重算列表与地图；读取失败自动回落到模拟续航。
     */
    private fun startEnergyMonitor() {
        // 非 AAOS 设备没有 android.car 共享库，创建失败时回落到“仅模拟值”
        val hardware = runCatching { AutomotiveEnergySource(requireContext()) }.getOrNull()
        val monitor = if (hardware != null) CarEnergyMonitor(hardware) else CarEnergyMonitor()
        energyMonitor = monitor
        monitor.start(requireContext().mainExecutor) { snapshot ->
            evSnapshot = snapshot
            applyReachability()
        }
    }

    /** 侧边栏改模拟续航后调用：与模板页一样先刷新一次模拟值，再重算列表 */
    fun refreshReachability() {
        energyMonitor?.refreshSimulation()
    }

    /**
     * osmdroid 初始化：先 load 全局配置再覆盖 UA（否则会被 SharedPreferences 中的旧值覆盖），
     * 瓦片源使用高德路网（国内可直连，规避 OSM 官方瓦片 403），缓存目录放在应用私有 cache，
     * 无需任何存储权限。
     */
    private fun setupMap(view: View) {
        val context = requireContext()
        Configuration.getInstance().apply {
            load(
                context,
                context.getSharedPreferences(
                    "${context.packageName}_preferences",
                    Context.MODE_PRIVATE
                )
            )
            userAgentValue = "ZBCarDemo/1.0 (${context.packageName})"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }

        mapView = view.findViewById(R.id.mapStations)
        // 高德路网瓦片：国内网络可直连，避免 OSM 主站 403
        mapView.setTileSource(MapTileSources.amapRoad)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(INITIAL_ZOOM)
        mapView.controller.setCenter(toMapPoint(DEFAULT_LAT, DEFAULT_LNG))

        stationInfoWindow = ChargingStationInfoWindow(mapView) { marker ->
            val id = marker.relatedObject as? String
            val station = adapter.data.firstOrNull { it.id == id }
            if (station != null) {
                startActivity(
                    ChargingStationDetailActivity.intent(requireContext(), station.id, station.name)
                )
            }
        }
    }

    /** WGS-84 → GCJ-02：高德底图为 GCJ-02，点位转换后才能与底图对齐 */
    private fun toMapPoint(latitude: Double, longitude: Double): GeoPoint {
        val gcj02 = MapCoordinates.wgs84ToGcj02(latitude, longitude)
        return GeoPoint(gcj02[0], gcj02[1])
    }

    private fun renderState(state: ChargingUiState) {
        val tvStatus = findViewById<TextView>(R.id.tvStatus)
        val tvReachability = findViewById<TextView>(R.id.tvReachability)
        when (state) {
            ChargingUiState.Loading -> {
                // 加载附近充电站接口期间：统一全屏 loading，不再用文字提示
                tvStatus.visibility = View.GONE
                tvReachability.visibility = View.GONE
                showLoading()
            }

            is ChargingUiState.Error -> {
                hideLoading()
                tvStatus.visibility = View.VISIBLE
                tvStatus.text = getString(R.string.station_error, state.message)
                tvReachability.visibility = View.GONE
            }

            is ChargingUiState.Success -> {
                hideLoading()
                rawStations = state.stations
                applyReachability()
            }
        }
    }

    /**
     * 按当前续航重算可见列表：数据加载、续航回调、侧边栏改续航都走这里，
     * 保证原生页与模板页用同一条规则（FilterReachableStationsUseCase + 80% 安全系数）。
     */
    fun applyReachability() {
        if (!isAdded || view == null) return
        val tvReachability = findViewById<TextView>(R.id.tvReachability)

        // 数据还没回来时不更新提示，加载/失败文案由 renderState 负责
        if (rawStations.isEmpty()) {
            tvReachability.visibility = View.GONE
            return
        }

        val result = filterReachableStations(rawStations, evSnapshot.rangeRemainingMeters)
        adapter.setList(result.stations)

        val ids = result.stations.map { it.id }
        renderStationMarkers(result.stations, fitBounds = ids != renderedStationIds)
        renderedStationIds = ids
        renderReachabilityHeader(result)

        val tvStatus = findViewById<TextView>(R.id.tvStatus)
        tvStatus.visibility = if (result.stations.isEmpty()) View.VISIBLE else View.GONE
        if (result.stations.isEmpty()) {
            tvStatus.text = result.reachableMeters
                ?.let { getString(R.string.station_reachable_empty_format, CarFormat.km(it / 1000.0)) }
                ?: getString(R.string.station_empty)
        }
    }

    /** 顶部提示：与模板页标题「可达 X km」同一份 CarFormat 输出 */
    private fun renderReachabilityHeader(result: FilterReachableStationsUseCase.Result) {
        val tvReachability = findViewById<TextView>(R.id.tvReachability)
        val reachableMeters = result.reachableMeters
        if (reachableMeters == null) {
            tvReachability.visibility = View.GONE
            return
        }
        val reachable = CarFormat.km(reachableMeters / 1000.0)
        tvReachability.visibility = View.VISIBLE
        tvReachability.text = if (result.excluded > 0) {
            getString(R.string.station_reachable_filtered_format, reachable, result.excluded)
        } else {
            getString(R.string.station_reachable_all_format, reachable)
        }
    }

    /**
     * 用同一份列表数据渲染 Marker：颜色沿用 UsageStatus 四色，
     * 点击气泡或列表条目都进入详情页；点击 Marker 时左侧列表滚动到对应条目。
     *
     * @param fitBounds 站点集合变化时重新缩放地图；仅续航回调时保留用户当前视野
     */
    private fun renderStationMarkers(stations: List<ChargingStationEntity>, fitBounds: Boolean = true) {
        // 只清理自己添加的 Marker，避免误删 MapView 内部 overlay
        mapView.overlays.removeAll { it is Marker }

        stations.forEach { station ->
            val marker = Marker(mapView).apply {
                position = toMapPoint(station.latitude, station.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = station.name
                snippet = getString(
                    R.string.station_usage_format,
                    station.connectorAvailable,
                    station.connectorTotal
                )
                relatedObject = station.id
                icon =
                    ContextCompat.getDrawable(requireContext(), R.drawable.ic_station_pin)?.mutate()
                        ?.apply {
                            setTint(
                                ContextCompat.getColor(
                                    requireContext(), colorRes(station.usageStatus)
                                )
                            )
                        }
                infoWindow = stationInfoWindow
                setOnMarkerClickListener { m, _ ->
                    val index = adapter.data.indexOfFirst { it.id == m.relatedObject }
                    if (index >= 0) rvStations.scrollToPosition(index)
                    m.showInfoWindow()
                    true
                }
            }
            mapView.overlays.add(marker)
        }
        mapView.invalidate()

        if (fitBounds && stations.isNotEmpty()) {
            val box =
                BoundingBox.fromGeoPoints(stations.map { toMapPoint(it.latitude, it.longitude) })
                    .increaseByScale(1.3f)
            mapView.zoomToBoundingBox(box, true, MAP_EDGE_PADDING_PX)
        }
    }

    private fun focusOnStation(station: ChargingStationEntity) {
        mapView.controller.setZoom(FOCUS_ZOOM)
        mapView.controller.animateTo(toMapPoint(station.latitude, station.longitude))
    }

    private fun colorRes(status: UsageStatus): Int = when (status) {
        UsageStatus.AVAILABLE -> R.color.usage_available
        UsageStatus.BUSY -> R.color.usage_busy
        UsageStatus.FULL -> R.color.usage_full
        UsageStatus.OFFLINE -> R.color.usage_offline
    }

    // osmdroid 要求将 Fragment/Activity 生命周期转发给 MapView（瓦片加载、缓存线程管理）
    override fun onResume() {
        super.onResume()
        mapView.onResume()
        // 从其他页面回来时重新取一次模拟续航，与模板页的口径保持一致
        energyMonitor?.refreshSimulation()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroyView() {
        energyMonitor?.stop()
        energyMonitor = null
        rawStations = emptyList()
        renderedStationIds = emptyList()
        mapView.onDetach()
        super.onDestroyView()
    }

    companion object {
        private const val DEFAULT_LAT = 39.9087
        private const val DEFAULT_LNG = 116.3975
        private const val INITIAL_ZOOM = 12.0
        private const val FOCUS_ZOOM = 15.0
        private const val MAP_EDGE_PADDING_PX = 96
    }
}