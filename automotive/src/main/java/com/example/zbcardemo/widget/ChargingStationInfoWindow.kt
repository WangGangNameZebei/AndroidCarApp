package com.example.zbcardemo.widget

import android.view.View
import android.widget.Button
import org.osmdroid.library.R as OsmR
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.MarkerInfoWindow

/**
 * 充电站地图气泡：展示站点名称与空闲情况，点击气泡进入详情页。
 *
 * osmdroid 核心库的 Marker 只接受 [MarkerInfoWindow] 类型的气泡，且不提供点击回调
 * （setOnInfoWindowClickListener 是 bonuspack 扩展的 API）。因此继承 [MarkerInfoWindow]，
 * 复用库内置的 bonuspack_bubble 布局（标题/描述由父类 onOpen 填充），
 * 在 onOpen 时给气泡 View 挂点击事件。
 */
class ChargingStationInfoWindow(
    mapView: MapView,
    private val onBubbleClick: (Marker) -> Unit
) : MarkerInfoWindow(OsmR.layout.bonuspack_bubble, mapView) {

    override fun onOpen(item: Any?) {
        // 父类负责填充 bubble_title / bubble_description / bubble_image
        super.onOpen(item)

        val marker = item as? Marker ?: return
        view?.apply {
            // 内置布局右上角"更多"箭头默认隐藏，这里显示出来提示气泡可点击
            findViewById<Button>(OsmR.id.bubble_moreinfo)?.visibility = View.VISIBLE
            setOnClickListener {
                close()
                onBubbleClick(marker)
            }
        }
    }
}
