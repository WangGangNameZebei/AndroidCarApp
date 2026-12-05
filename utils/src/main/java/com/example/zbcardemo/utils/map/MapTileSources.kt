package com.example.zbcardemo.utils.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * 地图瓦片源集合。
 *
 * 默认使用高德路网瓦片：国内网络可直连、无需 Key，可避免 OSM 官方瓦片服务
 * 对默认 UA / 特定网络返回 403 的问题。
 *
 * 注意：高德底图坐标系为 GCJ-02，展示 WGS-84 点位前必须先经
 * [MapCoordinates.wgs84ToGcj02] 转换，否则标注会偏移数百米。
 */
object MapTileSources {

    private const val MIN_ZOOM_LEVEL = 3
    private const val MAX_ZOOM_LEVEL = 18
    private const val TILE_SIZE_PX = 256

    /** 高德路网瓦片（含中文标注），子域按 x 轮询分摊 */
    val amapRoad: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "AmapRoad",
        MIN_ZOOM_LEVEL,
        MAX_ZOOM_LEVEL,
        TILE_SIZE_PX,
        "",
        arrayOf("https://webrd01.is.autonavi.com/appmaptile")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val sub = x % 4 + 1
            return "https://webrd0$sub.is.autonavi.com/appmaptile" +
                "?lang=zh_cn&size=1&scale=1&style=8&x=$x&y=$y&z=$z"
        }
    }
}
