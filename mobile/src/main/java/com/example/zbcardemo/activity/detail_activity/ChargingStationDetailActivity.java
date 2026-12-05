package com.example.zbcardemo.activity.detail_activity;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.zbcardemo.R;
import com.example.zbcardemo.base.BaseActivity;
import com.example.zbcardemo.domain.model.ChargingStationEntity;
import com.example.zbcardemo.domain.model.DataSourceType;
import com.example.zbcardemo.domain.model.UsageStatus;
import com.example.zbcardemo.navigation.ChargingStationNavigator;
import com.example.zbcardemo.utils.manager.AppManager;
import com.example.zbcardemo.utils.time.TimeUtils;
import com.example.zbcardemo.viewmodel.ChargingStationViewModel;
import com.example.zbcardemo.viewmodel.ChargingUiState;

/**
 * 手机端充电桩详情页（Java 实现）：展示实时使用情况（每 15 秒刷新一次）。
 *
 * 继承 {@link BaseActivity}，复用 {@link ChargingStationViewModel} 的 observeRealtimeStatus。
 */
public class ChargingStationDetailActivity extends BaseActivity {

    private static final String EXTRA_STATION_ID = "extra_station_id";
    private static final String EXTRA_STATION_NAME = "extra_station_name";

    private ChargingStationViewModel viewModel;

    private String stationId;
    private String stationName;

    /** 最近一次渲染的站点数据，导航按钮在数据就绪后才启用 */
    private ChargingStationEntity latestStation;

    public static Intent intent(Context context, String stationId, String stationName) {
        return new Intent(context, ChargingStationDetailActivity.class)
                .putExtra(EXTRA_STATION_ID, stationId)
                .putExtra(EXTRA_STATION_NAME, stationName);
    }

    private ChargingStationViewModel getViewModel() {
        if (viewModel == null) {
            viewModel = new ViewModelProvider(this).get(ChargingStationViewModel.class);
        }
        return viewModel;
    }

    @Override
    protected int layoutId() {
        return R.layout.activity_station_detail;
    }

    @Override
    protected void initView() {
        stationId = valueOrEmpty(getIntent().getStringExtra(EXTRA_STATION_ID));
        stationName = valueOrEmpty(getIntent().getStringExtra(EXTRA_STATION_NAME));

        setTitle(stationName.isEmpty() ? getString(R.string.station_detail_title) : stationName);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        // 返回按钮：返回上一页
        findViewById(R.id.btnBack).setOnClickListener(
                v -> AppManager.getAppManager().finishCurrentActivity());

        // 导航按钮：数据加载完成前禁用，点击调起设备上的导航应用
        View btnNavigate = findViewById(R.id.btnNavigate);
        btnNavigate.setEnabled(false);
        btnNavigate.setOnClickListener(v -> {
            if (latestStation == null) {
                return;
            }
            if (!ChargingStationNavigator.navigate(this, latestStation)) {
                showMessage(R.string.station_navigation_unavailable);
            }
        });
    }

    @Override
    protected void initData() {
        if (stationId.isEmpty()) {
            showMessage(R.string.station_detail_missing_id);
            return;
        }
        subscribeOnMain(getViewModel().getUiState(), this::renderState);
        // 订阅实时状态，每 15 秒自动刷新
        getViewModel().observeRealtimeStatus(stationId, 15L);
    }

    private void renderState(ChargingUiState state) {
        TextView tvMessage = findViewById(R.id.tvDetailMessage);
        if (state instanceof ChargingUiState.Loading) {
            // 实时状态接口首次请求期间：统一全屏 loading
            tvMessage.setVisibility(View.GONE);
            showLoading();
            return;
        }
        hideLoading();
        if (state instanceof ChargingUiState.Error) {
            tvMessage.setVisibility(View.VISIBLE);
            tvMessage.setText(getString(
                    R.string.station_error, ((ChargingUiState.Error) state).getMessage()));
        } else if (state instanceof ChargingUiState.Success) {
            ChargingUiState.Success success = (ChargingUiState.Success) state;
            if (success.getStations().isEmpty()) {
                return;
            }
            tvMessage.setVisibility(View.GONE);
            bindStation(success.getStations().get(0));
        }
    }

    private void bindStation(ChargingStationEntity station) {
        latestStation = station;
        findViewById(R.id.btnNavigate).setEnabled(true);

        int color = ContextCompat.getColor(this, colorRes(station.getUsageStatus()));

        TextView tvName = findViewById(R.id.tvName);
        tvName.setText(station.getName());

        TextView tvAddress = findViewById(R.id.tvAddress);
        tvAddress.setText(station.getAddress() != null
                ? station.getAddress()
                : getString(R.string.station_address_unknown));

        // 使用情况：文案 + 颜色标注
        TextView tvUsage = findViewById(R.id.tvUsage);
        tvUsage.setText(labelRes(station.getUsageStatus()));
        tvUsage.setTextColor(color);
        findViewById(R.id.viewStatusBar).setBackgroundColor(color);

        TextView tvAvailable = findViewById(R.id.tvAvailable);
        tvAvailable.setText(getString(
                R.string.station_detail_available_format,
                station.getConnectorAvailable(),
                station.getConnectorTotal()));

        TextView tvPrice = findViewById(R.id.tvPrice);
        tvPrice.setText(getString(
                R.string.station_detail_price_format,
                station.getPricePerKwh() != null
                        ? String.format("%.2f", station.getPricePerKwh())
                        : "--"));

        TextView tvDistance = findViewById(R.id.tvDistance);
        tvDistance.setText(getString(
                R.string.station_detail_distance_format,
                formatDistance(station.getDistanceMeters())));

        String source = getString(station.getSource() == DataSourceType.CACHE
                ? R.string.station_source_cache
                : R.string.station_source_network);
        TextView tvUpdated = findViewById(R.id.tvUpdated);
        tvUpdated.setText(getString(
                R.string.station_detail_updated_format,
                TimeUtils.INSTANCE.friendlyTimeAgo(
                        station.getUpdateTime(), System.currentTimeMillis()),
                source));
    }

    private String formatDistance(Double meters) {
        if (meters == null) {
            return "--";
        }
        if (meters < 1000) {
            return getString(R.string.station_distance_m, meters.intValue());
        }
        return getString(R.string.station_distance_km, String.format("%.1f", meters / 1000));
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

    private static int labelRes(UsageStatus status) {
        switch (status) {
            case BUSY:
                return R.string.usage_busy;
            case FULL:
                return R.string.usage_full;
            case OFFLINE:
                return R.string.usage_offline;
            case AVAILABLE:
            default:
                return R.string.usage_available;
        }
    }

    private static String valueOrEmpty(String value) {
        return value != null ? value : "";
    }

    @Override
    public boolean onSupportNavigateUp() {
        AppManager.getAppManager().finishCurrentActivity();
        return true;
    }
}
