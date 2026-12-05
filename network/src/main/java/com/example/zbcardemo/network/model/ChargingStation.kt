package com.example.zbcardemo.network.model

import com.google.gson.annotations.SerializedName

/**
 * 充电桩（站）DTO，含实时使用情况。
 */
data class ChargingStation(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("address") val address: String?,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("distance_meters") val distanceMeters: Double?,
    @SerializedName("connector_total") val connectorTotal: Int,
    @SerializedName("connector_available") val connectorAvailable: Int,
    @SerializedName("connector_occupied") val connectorOccupied: Int = connectorTotal - connectorAvailable,
    @SerializedName("price_per_kwh") val pricePerKwh: Double?,
    @SerializedName("update_time") val updateTime: Long,
    @SerializedName("status") val status: Int = STATUS_OPEN
) {
    /** 可用比例 0f..1f，UI 展示"空闲 X / 共 Y" */
    val availableRatio: Float
        get() = if (connectorTotal <= 0) 0f else connectorAvailable.toFloat() / connectorTotal

    companion object {
        const val STATUS_OPEN = 0        // 营业中
        const val STATUS_MAINTENANCE = 1 // 维护中
        const val STATUS_CLOSED = 2      // 已关闭
    }
}
