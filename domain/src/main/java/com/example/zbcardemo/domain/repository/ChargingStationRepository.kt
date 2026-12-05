package com.example.zbcardemo.domain.repository

import com.example.zbcardemo.domain.model.ChargingStationEntity
import io.reactivex.Observable

/**
 * 充电桩数据仓库契约（领域层定义，data 层实现）。
 * 通过 [Observable] 暴露数据流，具体线程调度由实现负责。
 *
 * 这是"依赖倒置"的落点：核心层只声明需要什么能力，
 * 外围的 data 层用 Retrofit/MMKV/假数据去实现，因此换实现不影响 ViewModel/UI。
 *
 * 为什么返回 Observable 而不是 List：
 * 1) 数据流可能多次发射（缓存一次、网络一次）；
 * 2) 调用方可用 Disposable 随时取消；
 * 3) 错误以 onError 事件统一传递，避免到处 try-catch。
 */
interface ChargingStationRepository {

    /**
     * 查询附近充电桩。采用"缓存优先 + 网络刷新"策略：
     * 若本地有缓存会先立即发射缓存数据，随后发射网络最新数据；
     * 网络失败且已有缓存时静默吞掉错误，无缓存时透传异常。
     */
    fun getNearbyStations(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        onlyAvailable: Boolean
    ): Observable<List<ChargingStationEntity>>

    /** 单次拉取某个充电桩的实时状态 */
    fun refreshStationRealtime(stationId: String): Observable<ChargingStationEntity>

    /**
     * 周期性订阅某个充电桩的实时状态。
     * @param intervalSeconds 轮询间隔（秒）
     */
    fun observeStationRealtime(
        stationId: String,
        intervalSeconds: Long
    ): Observable<ChargingStationEntity>
}
