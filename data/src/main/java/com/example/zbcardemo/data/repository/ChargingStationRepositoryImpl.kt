package com.example.zbcardemo.data.repository

import com.example.zbcardemo.data.BuildConfig
import com.example.zbcardemo.data.debug.ChargingStationDebugDataSource
import com.example.zbcardemo.data.local.ChargingStationLocalDataSource
import com.example.zbcardemo.data.mapper.ChargingStationMapper
import com.example.zbcardemo.data.remote.ChargingStationRemoteDataSource
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.repository.ChargingStationRepository
import com.example.zbcardemo.network.rx.applyScheduler
import com.example.zbcardemo.network.rx.unwrap
import io.reactivex.Observable
import io.reactivex.schedulers.Schedulers
import java.util.concurrent.TimeUnit

/**
 * [ChargingStationRepository] 的数据层实现，聚合远端网络与本地缓存。
 *
 * 当 [BuildConfig.DEBUG] 为 true 时，改用 [ChargingStationDebugDataSource] 提供的假数据，
 * 无需后端即可渲染列表并展示各种使用状态颜色；release 构建不受影响。
 *
 * 本类是整条链路中"策略最集中"的一层：
 * - 缓存优先 + 网络刷新（cachedStream concatWith networkStream）；
 * - 网络成功后回写缓存；
 * - 网络失败时"有缓存则静默降级，无缓存才报错"。
 * 这些策略由 domain 接口注释定义，这里负责落地。
 */
class ChargingStationRepositoryImpl(
    private val remote: ChargingStationRemoteDataSource,
    private val local: ChargingStationLocalDataSource,
    private val mapper: ChargingStationMapper,
    private val debug: ChargingStationDebugDataSource = ChargingStationDebugDataSource(mapper)
) : ChargingStationRepository {

    override fun getNearbyStations(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        onlyAvailable: Boolean
    ): Observable<List<ChargingStationEntity>> {
        // debug 构建直接返回假数据（模拟 250ms 延迟），不读也不写缓存
        if (BuildConfig.DEBUG) {
            return debug.nearbyStations(latitude, longitude, radiusMeters, onlyAvailable)
                .applyScheduler()
        }

        // 按经纬度生成缓存 key（同一"百米格子"共用一份缓存）
        val cacheKey = local.cacheKey(latitude, longitude)

        // defer：把 lambda 推迟到"每个订阅者订阅时"才执行。
        // 若直接写 Observable.just(local.loadStations(...))，读缓存会在创建时执行一次，
        // 且多个订阅者共享同一份旧数据；defer 保证每次订阅都重新读最新缓存。
        return Observable.defer<List<ChargingStationEntity>> {
            val cached = local.loadStations(cacheKey)
            val hasCache = !cached.isNullOrEmpty()

            // 缓存流：命中则发射一份"标记为 CACHE"的副本（copy 不修改原对象），
            // 未命中则 empty()（什么都不发射，直接走后面的网络流）
            val cachedStream: Observable<List<ChargingStationEntity>> =
                if (hasCache) {
                    Observable.just(cached!!.map { it.copy(source = DataSourceType.CACHE) })
                } else {
                    Observable.empty()
                }

            val networkStream = remote
                .getNearbyStations(latitude, longitude, radiusMeters, onlyAvailable)
                .unwrap() // 拆 BaseResponse 信封：业务失败/空数据统一抛 ApiException
                .map { dtos ->
                    // DTO -> 领域实体，同时"副作用"回写缓存（also 不改变发射值），下次冷启动可秒开
                    dtos.map { mapper.toEntity(it, DataSourceType.NETWORK) }.also {
                        local.saveStations(cacheKey, it)
                    }
                }
                .onErrorResumeNext(io.reactivex.functions.Function { error: Throwable ->
                    // 错误恢复策略：已有缓存则静默降级（用户无感知），无缓存才透传异常给上层
                    if (hasCache) {
                        Observable.empty<List<ChargingStationEntity>>()
                    } else {
                        Observable.error<List<ChargingStationEntity>>(error)
                    }
                })

            // concatWith：先订阅完缓存流，再订阅网络流，保证"先旧后新"的顺序。
            // 因此 ViewModel 的 onNext 可能被调用两次，UI 先渲染缓存再被网络数据刷新。
            cachedStream.concatWith(networkStream)
        }.applyScheduler() // io 线程执行，结果切回主线程交给 UI
    }

    override fun refreshStationRealtime(stationId: String): Observable<ChargingStationEntity> {
        if (BuildConfig.DEBUG) {
            return debug.realtime(stationId).applyScheduler()
        }
        // 单次拉取：不经过缓存，直接走网络并映射为实体
        return remote.getStationRealtime(stationId)
            .unwrap()
            .map { mapper.toEntity(it, DataSourceType.NETWORK) }
            .applyScheduler()
    }

    override fun observeStationRealtime(
        stationId: String,
        intervalSeconds: Long
    ): Observable<ChargingStationEntity> {
        if (BuildConfig.DEBUG) {
            return debug.realtimeStream(stationId, intervalSeconds).applyScheduler()
        }
        return Observable.defer {
            // defer 让每次"重新订阅"都真正发起一次新请求（配合 repeatWhen 实现轮询）
            remote.getStationRealtime(stationId)
                .unwrap()
                .map { mapper.toEntity(it, DataSourceType.NETWORK) }
        }
            .subscribeOn(Schedulers.io())
            // repeatWhen：上游 complete 后不结束，而是等 completed 信号延迟 intervalSeconds 秒，
            // 然后重新订阅上游 -> 形成"每隔 N 秒请求一次"的轮询
            .repeatWhen { completed ->
                completed.delay(intervalSeconds, TimeUnit.SECONDS, Schedulers.io())
            }
            // 数据没变化就不往下游发，避免 UI 无意义刷新
            .distinctUntilChanged()
            .applyScheduler()
    }
}
