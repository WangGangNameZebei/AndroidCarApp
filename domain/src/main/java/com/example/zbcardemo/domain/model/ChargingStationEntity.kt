package com.example.zbcardemo.domain.model

/**
 * 充电桩（站）领域实体，脱离任何网络/存储 DTO。
 *
 * 领域实体的特点是"带业务行为"——除了数据字段，还内聚了业务判断：
 * 是否营业、是否还有空闲枪、使用状态分类。这样手机/车机（乃至未来其他端）
 * 都能复用同一套规则，不会各写一份 if-else 导致逻辑漂移。
 *
 * 下面的 isOpen/hasAvailable/availableRatio/usageStatus 都是"计算属性"
 * （只有 getter 没有 backing field），不占内存字段，每次访问实时计算。
 */
data class ChargingStationEntity(
    val id: String,
    val name: String,
    val address: String?,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double?,
    val connectorTotal: Int,
    val connectorAvailable: Int,
    val connectorOccupied: Int,
    val pricePerKwh: Double?,
    val updateTime: Long,
    val status: Int,
    val source: DataSourceType = DataSourceType.NETWORK
) {

    /** 是否营业中 */
    val isOpen: Boolean get() = status == STATUS_OPEN

    /** 是否还有空闲枪 */
    val hasAvailable: Boolean get() = connectorAvailable > 0 && isOpen

    /** 空闲比例 0f..1f */
    val availableRatio: Float
        get() = if (connectorTotal <= 0) 0f else connectorAvailable.toFloat() / connectorTotal

    /**
     * 使用状态，供 UI 直接映射颜色/文案。
     * 判定顺序很重要：先排"未营业"，再排"满位"，最后用空闲率 <30% 判定"繁忙"。
     * 阈值 0.3f 属于业务口径，若产品要调整只改这里。
     */
    val usageStatus: UsageStatus
        get() = when {
            !isOpen -> UsageStatus.OFFLINE
            connectorAvailable <= 0 -> UsageStatus.FULL
            availableRatio < 0.3f -> UsageStatus.BUSY
            else -> UsageStatus.AVAILABLE
        }

    companion object {
        const val STATUS_OPEN = 0
        const val STATUS_MAINTENANCE = 1
        const val STATUS_CLOSED = 2
    }
}

/**
 * 充电桩当前使用情况分类。
 */
enum class UsageStatus {
    /** 空闲充足 */
    AVAILABLE,

    /** 繁忙（空闲较少） */
    BUSY,

    /** 全部占用 */
    FULL,

    /** 暂停/维护/关闭 */
    OFFLINE
}
