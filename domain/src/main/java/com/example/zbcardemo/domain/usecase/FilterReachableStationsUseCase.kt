package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.ChargingStationEntity

/**
 * 用例：按车辆剩余续航筛出"可达"的充电桩。
 *
 * 这条规则放在领域层而不是车机页面里，原因有三：
 * 1. 它是业务口径（留多少余量、距离未知怎么算），不属于某个端的 UI；
 * 2. 不依赖任何 Android / Car API，可以用纯 JVM 单测覆盖边界；
 * 3. 手机端将来要接"按电量筛选"时可以直接复用。
 *
 * 入参的续航由端侧提供（车机端来自 CarHardwareManager，手机端可以来自用户手填），
 * 领域层不关心数据来源，只做判定。
 */
class FilterReachableStationsUseCase {

    /**
     * @param stations 过滤后的充电桩（保持原有顺序）
     * @param excluded 因超出续航被过滤掉的数量
     * @param reachableMeters 实际生效的可达半径（米）；为 null 表示没有续航数据、未做任何过滤
     */
    data class Result(
        val stations: List<ChargingStationEntity>,
        val excluded: Int,
        val reachableMeters: Double?
    )

    /**
     * @param remainingRangeMeters 车辆剩余续航（米），null 或非正数表示"不可知"，此时原样返回
     * @param safetyFactor 安全系数，默认只用到 80% 续航
     */
    operator fun invoke(
        stations: List<ChargingStationEntity>,
        remainingRangeMeters: Float?,
        safetyFactor: Double = DEFAULT_SAFETY_FACTOR
    ): Result {
        // 续航未知就不做过滤：宁可多显示，也不能凭空隐藏数据
        if (remainingRangeMeters == null || remainingRangeMeters <= 0f) {
            return Result(stations, 0, null)
        }

        // 直线距离不代表实际里程（要绕路、开空调、留电量找下一个桩），打八折后再比较
        val reachableMeters = remainingRangeMeters * safetyFactor.coerceIn(0.1, 1.0)

        val kept = stations.filter { station ->
            // 距离未知的桩无法判定，保留并交给 UI 展示"距离未知"
            val distance = station.distanceMeters ?: return@filter true
            distance <= reachableMeters
        }

        return Result(
            stations = kept,
            excluded = stations.size - kept.size,
            reachableMeters = reachableMeters.toDouble()
        )
    }

    companion object {
        /** 默认只用 80% 续航，留 20% 余量用于绕路、空调和寻找下一个桩 */
        const val DEFAULT_SAFETY_FACTOR = 0.8
    }
}
