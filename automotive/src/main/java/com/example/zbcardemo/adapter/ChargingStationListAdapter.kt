package com.example.zbcardemo.adapter

import android.content.Context
import android.view.View
import androidx.core.content.ContextCompat
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.viewholder.BaseViewHolder
import com.example.zbcardemo.R
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.model.UsageStatus
import com.example.zbcardemo.utils.time.TimeUtils

/**
 * 车机端列表页适配器（基于 BaseRecyclerViewAdapterHelper 3.x）。
 *
 * 命名遵循"页面名 + 组件类型"规范：与 ChargingStationListFragment 对应，
 * 页面专用的类统一带页面名前缀，一眼能看出归属页面。
 * 依据 [UsageStatus] 将使用情况映射为不同颜色进行标注。
 */
class ChargingStationListAdapter :
    BaseQuickAdapter<ChargingStationEntity, BaseViewHolder>(R.layout.item_charging_station) {

    override fun convert(holder: BaseViewHolder, item: ChargingStationEntity) {
        val ctx: Context = holder.itemView.context
        val color = ContextCompat.getColor(ctx, colorRes(item.usageStatus))

        holder.setText(R.id.tvName, item.name)
        holder.setText(R.id.tvAddress, item.address ?: ctx.getString(R.string.station_address_unknown))
        holder.setText(
            R.id.tvUsageCount,
            ctx.getString(R.string.station_usage_format, item.connectorAvailable, item.connectorTotal)
        )
        holder.setText(R.id.tvDistance, formatDistance(ctx, item.distanceMeters))
        holder.setText(R.id.tvPrice, formatPrice(ctx, item.pricePerKwh))

        // 使用情况：文案 + 颜色标注
        holder.setText(R.id.tvUsageLabel, ctx.getString(labelRes(item.usageStatus)))
        holder.setTextColor(R.id.tvUsageLabel, color)
        holder.setTextColor(R.id.tvUsageCount, color)
        holder.getView<View>(R.id.viewStatusBar).setBackgroundColor(color)

        // 更新时间 + 数据来源
        val updated = TimeUtils.friendlyTimeAgo(item.updateTime)
        val source = ctx.getString(
            if (item.source == DataSourceType.CACHE) R.string.station_source_cache
            else R.string.station_source_network
        )
        holder.setText(
            R.id.tvUpdated,
            ctx.getString(R.string.station_updated_format, updated) + " · " + source
        )
    }

    private fun colorRes(status: UsageStatus): Int = when (status) {
        UsageStatus.AVAILABLE -> R.color.usage_available
        UsageStatus.BUSY -> R.color.usage_busy
        UsageStatus.FULL -> R.color.usage_full
        UsageStatus.OFFLINE -> R.color.usage_offline
    }

    private fun labelRes(status: UsageStatus): Int = when (status) {
        UsageStatus.AVAILABLE -> R.string.usage_available
        UsageStatus.BUSY -> R.string.usage_busy
        UsageStatus.FULL -> R.string.usage_full
        UsageStatus.OFFLINE -> R.string.usage_offline
    }

    private fun formatDistance(ctx: Context, meters: Double?): String = when {
        meters == null -> "--"
        meters < 1000 -> ctx.getString(R.string.station_distance_m, meters.toInt())
        else -> ctx.getString(R.string.station_distance_km, String.format("%.1f", meters / 1000))
    }

    private fun formatPrice(ctx: Context, price: Double?): String =
        if (price == null) "--" else ctx.getString(R.string.station_price_format, String.format("%.2f", price))
}
