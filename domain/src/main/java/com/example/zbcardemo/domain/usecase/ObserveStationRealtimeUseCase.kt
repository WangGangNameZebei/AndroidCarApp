package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.repository.ChargingStationRepository
import io.reactivex.Observable

/**
 * 用例：订阅单个充电桩的实时使用状态更新（轮询）。
 *
 * 与 [GetNearbyStationsUseCase] 一样只做三件事：校验入参、补默认值/约束、转调 Repository。
 * 真正的轮询逻辑（repeatWhen + delay）属于实现细节，下沉在 RepositoryImpl 中。
 */
class ObserveStationRealtimeUseCase(
    private val repository: ChargingStationRepository
) {

    companion object {
        /** 默认 15 秒刷新一次实时状态 */
        const val DEFAULT_INTERVAL_SECONDS = 15L
    }

    operator fun invoke(
        stationId: String,
        intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS
    ): Observable<ChargingStationEntity> {
        // 传空字符串会在请求时拼出非法 URL，属于调用方错误，提前用 require 拦截
        require(stationId.isNotBlank()) { "stationId 不能为空" }
        // 轮询间隔至少 1 秒，防止调用方传 0/负数造成请求风暴
        return repository.observeStationRealtime(
            stationId = stationId,
            intervalSeconds = intervalSeconds.coerceAtLeast(1L)
        )
    }
}
