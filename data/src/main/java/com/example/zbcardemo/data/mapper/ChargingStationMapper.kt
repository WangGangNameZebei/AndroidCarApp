package com.example.zbcardemo.data.mapper

import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.network.model.ChargingStation

/**
 * 网络 DTO -> 领域 Entity 映射。保持领域模型与后端字段解耦。
 *
 * 为什么要多这一层转换：
 * 1) 后端字段改名/改类型时只改 Mapper，domain/UI 不受影响；
 * 2) Entity 可以带 `source` 这类"纯客户端"字段（NETWORK/CACHE），DTO 里没有；
 * 3) 转换时还能顺手做默认值、单位换算等数据清洗。
 */
class ChargingStationMapper {

    fun toEntity(dto: ChargingStation, source: DataSourceType = DataSourceType.NETWORK): ChargingStationEntity {
        return ChargingStationEntity(
            id = dto.id,
            name = dto.name,
            address = dto.address,
            latitude = dto.latitude,
            longitude = dto.longitude,
            distanceMeters = dto.distanceMeters,
            connectorTotal = dto.connectorTotal,
            connectorAvailable = dto.connectorAvailable,
            connectorOccupied = dto.connectorOccupied,
            pricePerKwh = dto.pricePerKwh,
            updateTime = dto.updateTime,
            status = dto.status,
            source = source
        )
    }

    fun toEntityList(
        dtos: List<ChargingStation>,
        source: DataSourceType = DataSourceType.NETWORK
    ): List<ChargingStationEntity> = dtos.map { toEntity(it, source) }
}
