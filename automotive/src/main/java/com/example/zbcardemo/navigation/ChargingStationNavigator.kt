package com.example.zbcardemo.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.zbcardemo.domain.model.ChargingStationEntity

/**
 * 充电站导航调起器：不依赖任何地图 SDK，通过标准/厂商 URI 调起车机上已安装的导航应用。
 *
 * 优先级：高德 > 百度 > 通用 geo（带 GAS 的车机会路由到 Google Maps 等系统导航）。
 * 返回 false 表示设备上没有可处理导航 Intent 的应用。
 */
object ChargingStationNavigator {

    fun navigate(context: Context, station: ChargingStationEntity): Boolean {
        val intent = buildCandidates(context, station).firstOrNull {
            it.resolveActivity(context.packageManager) != null
        } ?: return false
        context.startActivity(intent)
        return true
    }

    private fun buildCandidates(context: Context, station: ChargingStationEntity): List<Intent> {
        val lat = station.latitude
        val lng = station.longitude
        val name = Uri.encode(station.name)
        val pkg = context.packageName
        return listOf(
            // 高德地图车机版/手机版导航
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("androidamap://navi?sourceApplication=$pkg&poiname=$name&lat=$lat&lon=$lng&dev=0&style=2")
            ),
            // 百度地图
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("baidumap://map/direction?destination=latlng:$lat,$lng|name:$name&coord_type=gcj02&mode=driving&src=$pkg")
            ),
            // 通用地理 URI（系统导航 / Google Maps）
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng($name)"))
        )
    }
}
