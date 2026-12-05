package com.example.zbcardemo.activity.home_activity;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.zbcardemo.R;
import com.example.zbcardemo.activity.detail_activity.ChargingStationDetailActivity;
import com.example.zbcardemo.adapter.ChargingStationListAdapter;
import com.example.zbcardemo.base.BaseFragment;
import com.example.zbcardemo.data.di.ChargingDataModule;
import com.example.zbcardemo.domain.model.ChargingStationEntity;
import com.example.zbcardemo.domain.model.UsageStatus;
import com.example.zbcardemo.domain.usecase.FilterReachableStationsUseCase;
import com.example.zbcardemo.utils.map.MapCoordinates;
import com.example.zbcardemo.utils.map.MapTileSources;
import com.example.zbcardemo.viewmodel.ChargingStationViewModel;
import com.example.zbcardemo.viewmodel.ChargingUiState;
import com.example.zbcardemo.widget.ChargingStationInfoWindow;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 手机端首页（Java 实现，与车机端同构）：左侧附近充电桩列表，右侧地图标注位置（osmdroid / OpenStreetMap）。
 *
 * 继承 {@link BaseFragment}，数据来自 {@link ChargingStationViewModel}（复用 Clean 链路），地图与列表共用同一份
 * {@link ChargingStationEntity}：Marker 颜色与列表状态色一致，点击条目地图联动定位并进入详情页。
 */
public class ChargingStationListFragment extends BaseFragment {

    private static final double DEFAULT_LAT = 39.9087;
    private static final double DEFAULT_LNG = 116.3975;
    private static final double INITIAL_ZOOM = 12.0;
    private static final double FOCUS_ZOOM = 15.0;
    private static final int MAP_EDGE_PADDING_PX = 96;

    private ChargingStationViewModel viewModel;

    /** 列表页专用适配器，命名带页面名前缀（页面名 + 组件类型） */
    private final ChargingStationListAdapter adapter = new ChargingStationListAdapter();

    private RecyclerView rvStations;
    private MapView mapView;

    /** 地图气泡（所有 Marker 共用一个实例）：点击气泡进入详情页 */
    private ChargingStationInfoWindow stationInfoWindow;

    /** 侧边栏「模拟车辆续航」的开/关与改值都会基于这份原始列表重算，避免二次过滤越滤越少 */
    @Nullable
    private List<ChargingStationEntity> rawStations;

    private final FilterReachableStationsUseCase filterReachableStations =
            ChargingDataModule.INSTANCE.getFilterReachableStationsUseCase();

    private ChargingStationViewModel getViewModel() {
        if (viewModel == null) {
            viewModel = new ViewModelProvider(this).get(ChargingStationViewModel.class);
        }
        return viewModel;
    }

    @Override
    protected int layoutId() {
        return R.layout.fragment_station_list;
    }

    @Override
    protected void initView(@NonNull View view) {
        // RecyclerView 三件套：布局管理器 + 分割线 + 适配器
        rvStations = view.findViewById(R.id.rvStations);
        rvStations.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvStations.addItemDecoration(new DividerItemDecoration(
                requireContext(), DividerItemDecoration.VERTICAL));
        rvStations.setAdapter(adapter);

        setupMap(view);

        // 点击列表条目：地图先联动定位，再进入详情页（详情页提供导航）
        adapter.setOnItemClickListener((baseAdapter, itemView, position) -> {
            ChargingStationEntity station = adapter.getItem(position);
            if (station == null) {
                return;
            }
            focusOnStation(station);
            startActivity(ChargingStationDetailActivity.intent(
                    requireContext(), station.getId(), station.getName()));
        });
    }

    @Override
    protected void initData() {
        subscribeOnMain(getViewModel().getUiState(), this::renderState);

        // 以北京国贸为中心查询附近充电桩；debug 构建内部走假数据源
        getViewModel().loadNearbyStations(DEFAULT_LAT, DEFAULT_LNG);
    }

    /**
     * osmdroid 初始化：先 load 全局配置再覆盖 UA（否则会被 SharedPreferences 中的旧值覆盖），
     * 瓦片源使用高德路网（国内可直连，规避 OSM 官方瓦片 403），缓存目录放在应用私有 cache，
     * 无需任何存储权限。
     */
    private void setupMap(@NonNull View view) {
        Context context = requireContext();
        IConfigurationProvider config = Configuration.getInstance();
        config.load(context, context.getSharedPreferences(
                context.getPackageName() + "_preferences", Context.MODE_PRIVATE));
        config.setUserAgentValue("ZBCarDemo/1.0 (" + context.getPackageName() + ")");
        File basePath = new File(context.getCacheDir(), "osmdroid");
        config.setOsmdroidBasePath(basePath);
        config.setOsmdroidTileCache(new File(basePath, "tiles"));

        mapView = view.findViewById(R.id.mapStations);
        // 高德路网瓦片：国内网络可直连，避免 OSM 主站 403
        mapView.setTileSource(MapTileSources.INSTANCE.getAmapRoad());
        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(INITIAL_ZOOM);
        mapView.getController().setCenter(toMapPoint(DEFAULT_LAT, DEFAULT_LNG));

        stationInfoWindow = new ChargingStationInfoWindow(mapView, marker -> {
            ChargingStationEntity station = findStation(marker.getRelatedObject());
            if (station != null) {
                startActivity(ChargingStationDetailActivity.intent(
                        requireContext(), station.getId(), station.getName()));
            }
        });
    }

    /** WGS-84 → GCJ-02：高德底图为 GCJ-02，点位转换后才能与底图对齐 */
    @NonNull
    private static GeoPoint toMapPoint(double latitude, double longitude) {
        double[] gcj02 = MapCoordinates.INSTANCE.wgs84ToGcj02(latitude, longitude);
        return new GeoPoint(gcj02[0], gcj02[1]);
    }

    private void renderState(@NonNull ChargingUiState state) {
        TextView tvStatus = findViewById(R.id.tvStatus);
        if (state instanceof ChargingUiState.Loading) {
            // 加载附近充电站接口期间：统一全屏 loading，不再用文字提示
            tvStatus.setVisibility(View.GONE);
            showLoading();
        } else if (state instanceof ChargingUiState.Error) {
            hideLoading();
            tvStatus.setVisibility(View.VISIBLE);
            tvStatus.setText(getString(
                    R.string.station_error, ((ChargingUiState.Error) state).getMessage()));
        } else if (state instanceof ChargingUiState.Success) {
            hideLoading();
            ChargingUiState.Success success = (ChargingUiState.Success) state;
            rawStations = success.getStations();
            // 列表与地图共用同一份过滤结果，保证两边一致
            applyReachability();
        }
    }

    /**
     * 按侧边栏「模拟车辆续航」过滤列表与地图。
     *
     * 手机没有车辆硬件 API（CarHardwareManager 仅 AAOS 宿主提供），所以续航完全来自调试开关；
     * 开关未开启时 reachableMeters 为 null，等价于不过滤，行为与接续航前一致。
     */
    public void applyReachability() {
        List<ChargingStationEntity> source = rawStations;
        if (source == null || rvStations == null) {
            return;
        }

        Float rangeMeters = ChargingDataModule.INSTANCE.getVehicleStateSimulator().getRangeMeters();
        FilterReachableStationsUseCase.Result result = filterReachableStations.invoke(
                source, rangeMeters, FilterReachableStationsUseCase.DEFAULT_SAFETY_FACTOR);
        List<ChargingStationEntity> visible = result.getStations();

        adapter.setList(visible);
        renderStationMarkers(visible);
        renderReachabilityHeader(result);

        TextView tvStatus = findViewById(R.id.tvStatus);
        if (visible.isEmpty()) {
            tvStatus.setVisibility(View.VISIBLE);
            tvStatus.setText(R.string.station_empty);
        } else {
            tvStatus.setVisibility(View.GONE);
        }
    }

    /** 顶部提示：可达半径 + 模拟续航 + 被过滤数量；未开启模拟续航时隐藏 */
    private void renderReachabilityHeader(@NonNull FilterReachableStationsUseCase.Result result) {
        TextView tvReachability = findViewById(R.id.tvReachability);
        Double reachableMeters = result.getReachableMeters();
        Float rangeMeters = ChargingDataModule.INSTANCE.getVehicleStateSimulator().getRangeMeters();
        if (reachableMeters == null || rangeMeters == null) {
            tvReachability.setVisibility(View.GONE);
            return;
        }

        String reachableKm = formatKm(reachableMeters);
        String simulatedKm = formatKm(rangeMeters);
        tvReachability.setText(result.getExcluded() > 0
                ? getString(R.string.station_reachable_filtered_format,
                        reachableKm, simulatedKm, result.getExcluded())
                : getString(R.string.station_reachable_all_format, reachableKm, simulatedKm));
        tvReachability.setVisibility(View.VISIBLE);
    }

    @NonNull
    private static String formatKm(double meters) {
        return String.format(Locale.CHINA, "%.1f km", meters / 1000.0);
    }

    /**
     * 用同一份列表数据渲染 Marker：颜色沿用 UsageStatus 四色，
     * 点击气泡或列表条目都进入详情页；点击 Marker 时左侧列表滚动到对应条目。
     */
    private void renderStationMarkers(@NonNull List<ChargingStationEntity> stations) {
        // 只清理自己添加的 Marker，避免误删 MapView 内部 overlay
        mapView.getOverlays().removeIf(overlay -> overlay instanceof Marker);

        for (ChargingStationEntity station : stations) {
            Marker marker = new Marker(mapView);
            marker.setPosition(toMapPoint(station.getLatitude(), station.getLongitude()));
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            marker.setTitle(station.getName());
            marker.setSnippet(getString(
                    R.string.station_usage_format,
                    station.getConnectorAvailable(),
                    station.getConnectorTotal()));
            marker.setRelatedObject(station.getId());
            marker.setIcon(tintedPin(station.getUsageStatus()));
            marker.setInfoWindow(stationInfoWindow);
            marker.setOnMarkerClickListener((m, mv) -> {
                int index = indexOfStation(m.getRelatedObject());
                if (index >= 0) {
                    rvStations.scrollToPosition(index);
                }
                m.showInfoWindow();
                return true;
            });
            mapView.getOverlays().add(marker);
        }
        mapView.invalidate();

        if (!stations.isEmpty()) {
            List<GeoPoint> points = new ArrayList<>(stations.size());
            for (ChargingStationEntity station : stations) {
                points.add(toMapPoint(station.getLatitude(), station.getLongitude()));
            }
            BoundingBox box = BoundingBox.fromGeoPoints(points).increaseByScale(1.3f);
            mapView.zoomToBoundingBox(box, true, MAP_EDGE_PADDING_PX);
        }
    }

    /** 每个 Marker 单独 mutate 一份图标，避免 tint 互相污染 */
    @Nullable
    private Drawable tintedPin(@NonNull UsageStatus status) {
        Drawable icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_station_pin);
        if (icon == null) {
            return null;
        }
        Drawable tinted = icon.mutate();
        tinted.setTint(ContextCompat.getColor(requireContext(), colorRes(status)));
        return tinted;
    }

    private void focusOnStation(@NonNull ChargingStationEntity station) {
        mapView.getController().setZoom(FOCUS_ZOOM);
        mapView.getController().animateTo(toMapPoint(station.getLatitude(), station.getLongitude()));
    }

    /** 按 marker 关联的站点 ID 在列表中查找，未找到返回 null */
    @Nullable
    private ChargingStationEntity findStation(@Nullable Object relatedObject) {
        if (!(relatedObject instanceof String)) {
            return null;
        }
        for (ChargingStationEntity station : adapter.getData()) {
            if (relatedObject.equals(station.getId())) {
                return station;
            }
        }
        return null;
    }

    private int indexOfStation(@Nullable Object relatedObject) {
        if (!(relatedObject instanceof String)) {
            return -1;
        }
        List<ChargingStationEntity> data = adapter.getData();
        for (int i = 0; i < data.size(); i++) {
            if (relatedObject.equals(data.get(i).getId())) {
                return i;
            }
        }
        return -1;
    }

    private static int colorRes(UsageStatus status) {
        switch (status) {
            case BUSY:
                return R.color.usage_busy;
            case FULL:
                return R.color.usage_full;
            case OFFLINE:
                return R.color.usage_offline;
            case AVAILABLE:
            default:
                return R.color.usage_available;
        }
    }

    // osmdroid 要求将 Fragment/Activity 生命周期转发给 MapView（瓦片加载、缓存线程管理）
    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
        // 从详情页返回时同步侧边栏可能刚改过的模拟续航
        applyReachability();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mapView != null) {
            mapView.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        if (mapView != null) {
            mapView.onDetach();
            mapView = null;
        }
        stationInfoWindow = null;
        rvStations = null;
        rawStations = null;
        super.onDestroyView();
    }
}
