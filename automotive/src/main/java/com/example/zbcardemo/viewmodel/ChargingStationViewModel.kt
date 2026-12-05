package com.example.zbcardemo.viewmodel

import androidx.lifecycle.ViewModel
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.domain.usecase.GetNearbyStationsUseCase
import com.example.zbcardemo.domain.usecase.ObserveStationRealtimeUseCase
import com.example.zbcardemo.network.error.ApiException
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.BehaviorSubject

/**
 * 车机端充电桩展示层 ViewModel，与手机端共用同一套 Clean Architecture 链路：
 *
 *   ViewModel -> UseCase(:domain) -> Repository 接口(:domain)
 *             -> RepositoryImpl(:data) -> RemoteDataSource -> Api(:network)
 *                                      -> LocalDataSource -> KV(:utils)
 *
 * debug 构建下 RepositoryImpl 内部走假数据源，因此车机端无需后端即可看到数据。
 */
class ChargingStationViewModel : ViewModel() {

    // 用例来自 ChargingDataModule（组合根）。ViewModel 只依赖 domain 层的 UseCase，
    // 不直接引用 Repository 实现/Retrofit/MMKV，保证展示层与数据实现解耦。
    private val getNearbyStations = ChargingDataModule.getNearbyStationsUseCase
    private val observeRealtime = ChargingDataModule.observeStationRealtimeUseCase

    /**
     * 订阅"合订本"：所有进行中的订阅都登记在这里，dispose() 一撕全部取消。
     * 若不收集，网络回调会持有 ViewModel/页面引用，页面销毁后仍可能回调，造成内存泄漏。
     */
    private val disposables = CompositeDisposable()

    /**
     * BehaviorSubject 同时是 Observer 和 Observable：
     * - 作为 Observer 可以用 onNext 推送新状态；
     * - 作为 Observable 可以给 UI 订阅；
     * - 新订阅者会立即收到"最后一次"状态，因此页面重建后能直接渲染、不用等下一次加载。
     */
    private val uiStateSink = BehaviorSubject.create<ChargingUiState>()

    /**
     * 只暴露 Observable（只读），不把 Subject 直接抛给 UI，
     * 防止外部也能 onNext 篡改状态，保证"状态只能由 ViewModel 修改"。
     */
    val uiState: Observable<ChargingUiState> get() = uiStateSink

    /**
     * 加载附近充电桩。缓存命中会先返回旧数据再刷新。
     */
    fun loadNearbyStations(latitude: Double, longitude: Double, radiusMeters: Int = 5000) {
        // 1) 先发 Loading，UI 立刻显示"加载中"
        uiStateSink.onNext(ChargingUiState.Loading)

        // 2) 通过用例发起请求。Param 把散参数收敛成一个对象，后续加参数不影响方法签名
        getNearbyStations(
            GetNearbyStationsUseCase.Param(
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters
            )
        ).subscribe(
            { list ->
                // 3) onNext 可能被调用两次（缓存一次、网络一次），
                //    用首条数据的 source 是否为 CACHE 标记本批来源，供 UI 区分展示
                val fromCache = list.firstOrNull()?.source == DataSourceType.CACHE
                uiStateSink.onNext(ChargingUiState.Success(list, fromCache))
            },
            { error ->
                // 4) onError：错误已在 network 层经 ExceptionHandle 归一成 ApiException，
                //    这里安全强转取 message，兜底显示"加载失败"
                uiStateSink.onNext(
                    ChargingUiState.Error((error as? ApiException)?.message ?: "加载失败")
                )
            }
        ).let { disposables.add(it) } // 5) Disposable 登记进"合订本"，onCleared 时统一取消
    }

    /**
     * 订阅单个充电桩实时使用状态，每 [intervalSeconds] 秒更新一次。
     */
    fun observeRealtimeStatus(stationId: String, intervalSeconds: Long = 15L) {
        // 轮询订阅开始前先发 Loading：UI 显示全屏 loading，首帧数据/错误返回后关闭
        uiStateSink.onNext(ChargingUiState.Loading)
        // 这是一个"长生命"订阅：RepositoryImpl 内部用 repeatWhen 实现轮询，
        // 每隔 intervalSeconds 秒自动重新请求，直到 dispose 为止
        observeRealtime(stationId, intervalSeconds)
            .subscribe(
                { station ->
                    uiStateSink.onNext(ChargingUiState.Success(listOf(station)))
                },
                { error ->
                    uiStateSink.onNext(
                        ChargingUiState.Error((error as? ApiException)?.message ?: "实时状态获取失败")
                    )
                }
            ).let { disposables.add(it) }
    }

    /** ViewModel 被系统销毁时回调：统一取消所有订阅，防止回调打到已销毁的页面 */
    override fun onCleared() {
        super.onCleared()
        disposables.dispose()
    }
}
