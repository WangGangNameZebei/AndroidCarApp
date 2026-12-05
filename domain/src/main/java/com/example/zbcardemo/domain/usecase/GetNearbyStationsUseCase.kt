package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.repository.ChargingStationRepository
import io.reactivex.Observable

/**
 * 用例：查询附近充电桩并标注使用情况。
 *
 * 用例（UseCase）是领域层对"一次业务操作"的封装，职责只有三件事：
 * 1. 参数校验（把非法入参挡在数据层之外）；
 * 2. 补齐默认值与业务约束；
 * 3. 转调 Repository 接口，不关心数据来自网络还是缓存。
 *
 * 因为不依赖任何 Android 类，可以直接用 fake Repository 写纯 JVM 单测。
 */
class GetNearbyStationsUseCase(
    private val repository: ChargingStationRepository
) {

    /**
     * 参数对象：把散落的参数收敛成一个 data class，
     * 以后新增参数（如排序方式）只需改这里，调用方方法签名不变。
     */
    data class Param(
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Int = 5000,
        val onlyAvailable: Boolean = false
    )

    /**
     * operator invoke 让用例实例可以像函数一样调用：useCase(Param(...))，
     * 这是 Kotlin 惯用法，比 useCase.execute(...) 更简洁。
     *
     * 返回 Observable 而不是 List：数据层可能"缓存流 + 网络流"两段发射，
     * 且调用方可以通过 Disposable 中途取消请求。
     */
    operator fun invoke(param: Param): Observable<List<ChargingStationEntity>> {
        // require 校验失败抛 IllegalArgumentException，属于"调用方编程错误"，
        // 与网络/业务异常（ApiException）区分开，便于排查
        require(param.latitude in -90.0..90.0) { "纬度非法: ${param.latitude}" }
        require(param.longitude in -180.0..180.0) { "经度非法: ${param.longitude}" }

        // coerceIn 把越界的搜索半径收敛到服务端允许范围（100m~50km），
        // 宁可静默修正也不让服务端报错
        return repository.getNearbyStations(
            latitude = param.latitude,
            longitude = param.longitude,
            radiusMeters = param.radiusMeters.coerceIn(100, 50_000),
            onlyAvailable = param.onlyAvailable
        )
    }
}
