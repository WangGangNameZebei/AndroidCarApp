package com.example.zbcardemo.network.api

import com.example.zbcardemo.network.model.ChargingStation
import com.example.zbcardemo.network.response.BaseResponse
import io.reactivex.Observable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 充电桩相关接口（示例）。真实 Repository 会调用此接口并映射为 domain 实体。
 *
 * Retrofit 约定：接口只声明"方法 + 注解"，实现类由 NetworkManager 中的
 * retrofit.create() 通过动态代理自动生成，调用方法即发起 HTTP 请求。
 *
 * 注解速查：
 * - @GET("path")：HTTP GET，路径拼接在 baseUrl 之后；
 * - @Query：拼到 URL 问号后的查询参数（如 ?lat=39.9&lng=116.4）；
 * - @Path：替换路径中的 {占位符}；
 * - 返回 Observable 依赖 RxJava2CallAdapterFactory 的支持。
 */
interface ChargingStationApi {

    /** 按经纬度查询附近充电桩 */
    @GET("api/v1/stations/nearby")
    fun getNearbyStations(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius_m") radiusMeters: Int = 5000,
        @Query("only_available") onlyAvailable: Boolean = true
    ): Observable<BaseResponse<List<ChargingStation>>>

    /** 查询单个充电桩实时状态 */
    @GET("api/v1/stations/{id}/realtime")
    fun getStationRealtime(
        @Path("id") stationId: String
    ): Observable<BaseResponse<ChargingStation>>
}
