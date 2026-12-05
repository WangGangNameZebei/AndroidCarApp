package com.example.zbcardemo.data.remote

import com.example.zbcardemo.network.api.ChargingStationApi
import com.example.zbcardemo.network.model.ChargingStation
import com.example.zbcardemo.network.response.BaseResponse
import io.reactivex.Observable

/**
 * 远端数据源：薄封装 Retrofit API，返回统一信封 [BaseResponse]。
 * 拆信封/异常归一在 Repository 中通过 network 的 Rx 扩展完成。
 *
 * 为什么还要包一层而不是 Repository 直接调 Api：
 * 1) 隔离 Retrofit 细节，Repository 不直接依赖具体 Api 类型；
 * 2) 单测时可轻松 mock/fake 这个数据源；
 * 3) 将来加内存缓存、请求合并等逻辑有统一的落点。
 */
class ChargingStationRemoteDataSource(
    private val api: ChargingStationApi
) {

    /**
     *  获取 nearby 充电站
     */
    fun getNearbyStations(
        lat: Double,
        lng: Double,
        radiusMeters: Int,
        onlyAvailable: Boolean
    ): Observable<BaseResponse<List<ChargingStation>>> =
        api.getNearbyStations(lat, lng, radiusMeters, onlyAvailable)

    /**
     *  获取充站实时数据
     */
    fun getStationRealtime(stationId: String): Observable<BaseResponse<ChargingStation>> =
        api.getStationRealtime(stationId)
}
