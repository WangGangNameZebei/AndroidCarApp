package com.example.zbcardemo.adapter;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.viewholder.BaseViewHolder;
import com.example.zbcardemo.R;
import com.example.zbcardemo.domain.model.ChargingStationEntity;
import com.example.zbcardemo.domain.model.DataSourceType;
import com.example.zbcardemo.domain.model.UsageStatus;
import com.example.zbcardemo.utils.time.TimeUtils;

/**
 * 手机端列表页适配器（基于 BaseRecyclerViewAdapterHelper 3.x，Java 实现）。
 * <p>
 * 命名遵循"页面名 + 组件类型"规范：与 ChargingStationListFragment 对应，
 * 页面专用的类统一带页面名前缀，一眼能看出归属页面。
 * 依据 {@link UsageStatus} 将使用情况映射为不同颜色进行标注。
 */
public class ChargingStationListAdapter
        extends BaseQuickAdapter<ChargingStationEntity, BaseViewHolder> {

    public ChargingStationListAdapter() {
        super(R.layout.item_charging_station);
    }

    @Override
    protected void convert(@NonNull BaseViewHolder holder, ChargingStationEntity item) {
        Context ctx = getContext();
        int color = ContextCompat.getColor(ctx, colorRes(item.getUsageStatus()));

        holder.setText(R.id.tvName, item.getName());
        holder.setText(R.id.tvAddress, item.getAddress() != null
                ? item.getAddress()
                : ctx.getString(R.string.station_address_unknown));
        holder.setText(R.id.tvUsageCount, ctx.getString(
                R.string.station_usage_format,
                item.getConnectorAvailable(),
                item.getConnectorTotal()));
        holder.setText(R.id.tvDistance, formatDistance(ctx, item.getDistanceMeters()));
        holder.setText(R.id.tvPrice, formatPrice(ctx, item.getPricePerKwh()));

        // 使用情况：文案 + 颜色标注
        holder.setText(R.id.tvUsageLabel, ctx.getString(labelRes(item.getUsageStatus())));
        holder.setTextColor(R.id.tvUsageLabel, color);
        holder.setTextColor(R.id.tvUsageCount, color);
        holder.getView(R.id.viewStatusBar).setBackgroundColor(color);

        // 更新时间 + 数据来源
        String updated = TimeUtils.INSTANCE.friendlyTimeAgo(
                item.getUpdateTime(), System.currentTimeMillis());
        String source = ctx.getString(item.getSource() == DataSourceType.CACHE
                ? R.string.station_source_cache
                : R.string.station_source_network);
        holder.setText(R.id.tvUpdated,
                ctx.getString(R.string.station_updated_format, updated) + " · " + source);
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

    private static String formatDistance(Context ctx, Double meters) {
        if (meters == null) {
            return "--";
        }
        if (meters < 1000) {
            return ctx.getString(R.string.station_distance_m, meters.intValue());
        }
        return ctx.getString(R.string.station_distance_km, String.format("%.1f", meters / 1000));
    }

    private static String formatPrice(Context ctx, Double price) {
        return price == null
                ? "--"
                : ctx.getString(R.string.station_price_format, String.format("%.2f", price));
    }
}
