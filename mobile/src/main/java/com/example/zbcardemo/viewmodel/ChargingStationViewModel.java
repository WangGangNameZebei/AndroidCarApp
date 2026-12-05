package com.example.zbcardemo.viewmodel;

import androidx.lifecycle.ViewModel;

import com.example.zbcardemo.data.di.ChargingDataModule;
import com.example.zbcardemo.domain.model.DataSourceType;
import com.example.zbcardemo.domain.usecase.GetNearbyStationsUseCase;
import com.example.zbcardemo.domain.usecase.ObserveStationRealtimeUseCase;
import com.example.zbcardemo.network.error.ApiException;

import java.util.Collections;

import io.reactivex.Observable;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.subjects.BehaviorSubject;

/**
 * 手机端充电桩展示层 ViewModel（Java 实现），完整链路：
 *
 *   ViewModel -> UseCase(:domain) -> Repository 接口(:domain)
 *             -> RepositoryImpl(:data) -> RemoteDataSource -> Api(:network)
 *                                      -> LocalDataSource -> KV(:utils)
 *
 * debug 构建下 RepositoryImpl 内部走假数据源，因此无需后端即可看到数据。
 * @author Administrator
 */
public class ChargingStationViewModel extends ViewModel {

    private static final int DEFAULT_RADIUS_METERS = 5000;
    private static final long DEFAULT_INTERVAL_SECONDS = 15L;

    private final GetNearbyStationsUseCase getNearbyStations =
            ChargingDataModule.INSTANCE.getGetNearbyStationsUseCase();
    private final ObserveStationRealtimeUseCase observeRealtime =
            ChargingDataModule.INSTANCE.getObserveStationRealtimeUseCase();

    private final CompositeDisposable disposables = new CompositeDisposable();

    private final BehaviorSubject<ChargingUiState> uiStateSink = BehaviorSubject.create();

    /** 面向 View 的单一数据流，BehaviorSubject 保证新订阅者立即拿到最近状态 */
    public Observable<ChargingUiState> getUiState() {
        return uiStateSink;
    }

    /** 加载附近充电桩（默认 5km 半径） */
    public void loadNearbyStations(double latitude, double longitude) {
        loadNearbyStations(latitude, longitude, DEFAULT_RADIUS_METERS);
    }

    /** 加载附近充电桩。缓存命中会先返回旧数据再刷新。 */
    public void loadNearbyStations(double latitude, double longitude, int radiusMeters) {
        uiStateSink.onNext(ChargingUiState.Loading.INSTANCE);
        disposables.add(getNearbyStations.invoke(
                new GetNearbyStationsUseCase.Param(latitude, longitude, radiusMeters, false)
        ).subscribe(
                list -> {
                    boolean fromCache = !list.isEmpty()
                            && list.get(0).getSource() == DataSourceType.CACHE;
                    uiStateSink.onNext(new ChargingUiState.Success(list, fromCache));
                },
                error -> uiStateSink.onNext(new ChargingUiState.Error(errorMessage(error, "加载失败")))
        ));
    }

    /** 订阅单个充电桩实时使用状态（默认 15 秒刷新一次） */
    public void observeRealtimeStatus(String stationId) {
        observeRealtimeStatus(stationId, DEFAULT_INTERVAL_SECONDS);
    }

    /** 订阅单个充电桩实时使用状态，每 intervalSeconds 秒更新一次 */
    public void observeRealtimeStatus(String stationId, long intervalSeconds) {
        // 轮询订阅开始前先发 Loading：UI 显示全屏 loading，首帧数据/错误返回后关闭
        uiStateSink.onNext(ChargingUiState.Loading.INSTANCE);
        disposables.add(observeRealtime.invoke(stationId, intervalSeconds).subscribe(
                station -> uiStateSink.onNext(
                        new ChargingUiState.Success(Collections.singletonList(station))
                ),
                error -> uiStateSink.onNext(
                        new ChargingUiState.Error(errorMessage(error, "实时状态获取失败"))
                )
        ));
    }

    /** 统一错误文案：优先使用 ApiException 携带的提示 */
    private static String errorMessage(Throwable error, String fallback) {
        return error instanceof ApiException && error.getMessage() != null
                ? error.getMessage()
                : fallback;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        disposables.dispose();
    }
}
