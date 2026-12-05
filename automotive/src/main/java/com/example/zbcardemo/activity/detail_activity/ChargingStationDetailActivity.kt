package com.example.zbcardemo.activity.detail_activity

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.model.UsageStatus
import com.example.zbcardemo.navigation.ChargingStationNavigator
import com.example.zbcardemo.utils.manager.AppManager
import com.example.zbcardemo.utils.time.TimeUtils
import com.example.zbcardemo.viewmodel.ChargingStationViewModel
import com.example.zbcardemo.viewmodel.ChargingUiState

/**
 * 车机端充电桩详情页：展示实时使用情况（每 15 秒刷新一次）。
 *
 * 继承 [com.example.zbcardemo.base.BaseActivity]，复用 [com.example.zbcardemo.viewmodel.ChargingStationViewModel] 的 observeRealtimeStatus。
 */
class ChargingStationDetailActivity : BaseActivity() {

    private val viewModel: ChargingStationViewModel by lazy {
        ViewModelProvider(this)[ChargingStationViewModel::class.java]
    }

    private val stationId: String by lazy { intent.getStringExtra(EXTRA_STATION_ID).orEmpty() }
    private val stationName: String by lazy { intent.getStringExtra(EXTRA_STATION_NAME).orEmpty() }

    /** 最近一次渲染的站点数据，导航按钮在数据就绪后才启用 */
    private var latestStation: ChargingStationEntity? = null

    override fun layoutId(): Int = R.layout.activity_station_detail

    override fun initView() {
        title = stationName.ifEmpty { getString(R.string.station_detail_title) }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        // 导航按钮：数据加载完成前禁用，点击调起车机上的导航应用
        findViewById<Button>(R.id.btnNavigate).apply {
            isEnabled = false
            setOnClickListener {
                val station = latestStation ?: return@setOnClickListener
                if (!ChargingStationNavigator.navigate(this@ChargingStationDetailActivity, station)) {
                    showMessage(R.string.station_navigation_unavailable)
                }
            }
        }
    }

    override fun initData() {
        if (stationId.isEmpty()) {
            showMessage(R.string.station_detail_missing_id)
            return
        }
        viewModel.uiState.subscribeOnMain { state -> renderState(state) }
        // 订阅实时状态，每 15 秒自动刷新
        viewModel.observeRealtimeStatus(stationId, intervalSeconds = 15L)
    }

    private fun renderState(state: ChargingUiState) {
        val tvMessage = findViewById<TextView>(R.id.tvDetailMessage)
        when (state) {
            ChargingUiState.Loading -> {
                // 实时状态接口首次请求期间：统一全屏 loading
                tvMessage.visibility = View.GONE
                showLoading()
            }

            is ChargingUiState.Error -> {
                hideLoading()
                tvMessage.visibility = View.VISIBLE
                tvMessage.text = getString(R.string.station_error, state.message)
            }

            is ChargingUiState.Success -> {
                hideLoading()
                val station = state.stations.firstOrNull() ?: return
                tvMessage.visibility = View.GONE
                bindStation(station)
            }
        }
    }

    private fun bindStation(station: ChargingStationEntity) {
        latestStation = station
        findViewById<Button>(R.id.btnNavigate).isEnabled = true

        val color = ContextCompat.getColor(this, colorRes(station.usageStatus))

        findViewById<TextView>(R.id.tvName).text = station.name
        findViewById<TextView>(R.id.tvAddress).text =
            station.address ?: getString(R.string.station_address_unknown)

        // 使用情况：文案 + 颜色标注
        findViewById<TextView>(R.id.tvUsage).apply {
            text = getString(labelRes(station.usageStatus))
            setTextColor(color)
        }
        findViewById<View>(R.id.viewStatusBar).setBackgroundColor(color)

        findViewById<TextView>(R.id.tvAvailable).text = getString(
            R.string.station_detail_available_format,
            station.connectorAvailable,
            station.connectorTotal
        )
        findViewById<TextView>(R.id.tvPrice).text = getString(
            R.string.station_detail_price_format,
            station.pricePerKwh?.let { String.format("%.2f", it) } ?: "--"
        )
        findViewById<TextView>(R.id.tvDistance).text = getString(
            R.string.station_detail_distance_format,
            formatDistance(station.distanceMeters)
        )

        val source = getString(
            if (station.source == DataSourceType.CACHE) R.string.station_source_cache
            else R.string.station_source_network
        )
        findViewById<TextView>(R.id.tvUpdated).text = getString(
            R.string.station_detail_updated_format,
            TimeUtils.friendlyTimeAgo(station.updateTime),
            source
        )
    }

    private fun formatDistance(meters: Double?): String = when {
        meters == null -> "--"
        meters < 1000 -> getString(R.string.station_distance_m, meters.toInt())
        else -> getString(R.string.station_distance_km, String.format("%.1f", meters / 1000))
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

    override fun onSupportNavigateUp(): Boolean {
        AppManager.getAppManager().finishCurrentActivity()
        return true
    }

    companion object {
        private const val EXTRA_STATION_ID = "extra_station_id"
        private const val EXTRA_STATION_NAME = "extra_station_name"

        fun intent(context: Context, stationId: String, stationName: String): Intent =
            Intent(context, ChargingStationDetailActivity::class.java)
                .putExtra(EXTRA_STATION_ID, stationId)
                .putExtra(EXTRA_STATION_NAME, stationName)
    }
}