package com.example.zbcardemo.data.di

import com.example.zbcardemo.data.local.ChargingStationLocalDataSource
import com.example.zbcardemo.data.debug.VehicleStateSimulator
import com.example.zbcardemo.data.mapper.ChargingStationMapper
import com.example.zbcardemo.data.remote.ChargingStationRemoteDataSource
import com.example.zbcardemo.data.repository.ChargingStationRepositoryImpl
import com.example.zbcardemo.domain.repository.ChargingStationRepository
import com.example.zbcardemo.domain.usecase.FilterReachableStationsUseCase
import com.example.zbcardemo.domain.usecase.GetNearbyStationsUseCase
import com.example.zbcardemo.domain.usecase.ObserveStationRealtimeUseCase
import com.example.zbcardemo.network.NetworkManager
import com.example.zbcardemo.network.api.ChargingStationApi

/**
 * 数据层组装（轻量 ServiceLocator，作为组合根供 app 层获取用例）。
 * 若后续引入 Hilt/Koin，可用 Module 替换本对象，调用方无需改动。
 *
 * "组合根"（Composition Root）的概念：所有 new 对象、拼装依赖的脏活集中在程序入口附近，
 * 业务类只声明构造参数（依赖注入），自己不负责创建依赖。
 */
object ChargingDataModule {

    /**
     * by lazy：首次被访问时初始化，之后全局复用（默认线程安全）。
     * 这里体现装配顺序：Api -> Remote，Gson -> Local，三者 -> RepositoryImpl。
     */
    val repository: ChargingStationRepository by lazy {
        // Retrofit 动态代理生成 ChargingStationApi 实现
        val api = NetworkManager.createService(ChargingStationApi::class.java)
        ChargingStationRepositoryImpl(
            remote = ChargingStationRemoteDataSource(api),
            local = ChargingStationLocalDataSource(NetworkManager.gson),
            mapper = ChargingStationMapper()
        )
    }

    // 用例只是对 repository 的薄编排，同样懒加载单例即可
    val getNearbyStationsUseCase: GetNearbyStationsUseCase by lazy {
        GetNearbyStationsUseCase(repository)
    }

    val observeStationRealtimeUseCase: ObserveStationRealtimeUseCase by lazy {
        ObserveStationRealtimeUseCase(repository)
    }

    /** 纯规则用例，不依赖 repository，车机端用它按剩余续航筛桩 */
    val filterReachableStationsUseCase: FilterReachableStationsUseCase by lazy {
        FilterReachableStationsUseCase()
    }

    /**
     * debug 演示开关：模拟车辆续航/电量。
     * 无 EV 数据的环境（模拟器、Android Auto）读不到真实续航，靠它演示「可达 X km + 过滤」。
     */
    val vehicleStateSimulator: VehicleStateSimulator get() = VehicleStateSimulator
}
