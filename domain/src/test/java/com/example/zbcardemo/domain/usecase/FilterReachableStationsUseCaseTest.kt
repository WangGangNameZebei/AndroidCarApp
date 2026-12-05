package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FilterReachableStationsUseCase 的纯 JVM 单测。
 *
 * 领域层不依赖 Android，所以这些用例可以直接跑单元测试，
 * 不需要车机、不需要 Robolectric，也不受 CarHardwareManager 是否可用影响。
 */
class FilterReachableStationsUseCaseTest {

    private val useCase = FilterReachableStationsUseCase()

    @Test
    fun `续航未知时不过滤任何充电桩`() {
        val stations = listOf(station("A", 400.0), station("B", 30_000.0))

        val result = useCase(stations, remainingRangeMeters = null)

        assertEquals(stations, result.stations)
        assertEquals(0, result.excluded)
        assertNull(result.reachableMeters)
    }

    @Test
    fun `续航为非正数时视为未知`() {
        val stations = listOf(station("A", 400.0))

        val result = useCase(stations, remainingRangeMeters = 0f)

        assertEquals(stations, result.stations)
        assertNull(result.reachableMeters)
    }

    @Test
    fun `只保留安全系数范围内的桩`() {
        val stations = listOf(
            station("400m", 400.0),
            station("1_200m", 1_200.0),
            station("2_500m", 2_500.0),
            station("3_100m", 3_100.0)
        )

        // 3.2km 续航 × 0.8 = 2.56km 可达
        val result = useCase(stations, remainingRangeMeters = 3_200f)

        assertEquals(3, result.stations.size)
        assertEquals(1, result.excluded)
        assertEquals(2_560.0, result.reachableMeters!!, 0.001)
        assertTrue(result.stations.none { it.id == "3_100m" })
    }

    @Test
    fun `距离未知的桩保留，不因缺少数据被隐藏`() {
        val stations = listOf(station("unknown", null), station("far", 30_000.0))

        val result = useCase(stations, remainingRangeMeters = 3_200f)

        assertEquals(1, result.stations.size)
        assertEquals("unknown", result.stations.first().id)
        assertEquals(1, result.excluded)
    }

    private fun station(id: String, distanceMeters: Double?): ChargingStationEntity =
        ChargingStationEntity(
            id = id,
            name = "桩-$id",
            address = "测试地址",
            latitude = 39.9,
            longitude = 116.4,
            distanceMeters = distanceMeters,
            connectorTotal = 8,
            connectorAvailable = 4,
            connectorOccupied = 4,
            pricePerKwh = 1.8,
            updateTime = 0L,
            status = ChargingStationEntity.STATUS_OPEN,
            source = DataSourceType.NETWORK
        )
}
