package com.example.zbcardemo.shared

import com.example.zbcardemo.utils.storage.KV

/**
 * 模板页展示偏好（车机原生页侧边栏可改）。
 *
 * 为什么需要它：PlaceListMapTemplate 的地图**由宿主绘制**。应用侧既拿不到瓦片，
 * 也收不到"地图不可用"的回调——宿主没有 GAS、连不上 Google 地图瓦片或镜像未集成
 * 地图渲染时，地图区只会是一块空白底色（实测 AAOS 模拟器就是这种情况，
 * 连 Google Maps 自己打开也是灰屏），页面等于少了一半空间还看不到任何信息。
 *
 * 所以默认走 ListTemplate：不依赖宿主地图，行数更多，信息与原生列表页一致。
 * 在真的有地图能力的宿主机上，用户可以在车机原生页侧边栏打开 [mapEnabled] 切回地图版。
 */
object TemplateUiSettings {

    private const val KEY_MAP_ENABLED = "template_map_enabled"

    /** true = PlaceListMapTemplate（宿主画地图）；false = ListTemplate（默认，不依赖宿主地图） */
    var mapEnabled: Boolean
        get() = KV.getBoolean(KEY_MAP_ENABLED, false)
        set(value) {
            KV.putBoolean(KEY_MAP_ENABLED, value)
        }
}
