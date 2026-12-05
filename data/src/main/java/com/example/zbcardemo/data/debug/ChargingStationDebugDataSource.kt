package com.example.zbcardemo.data.debug

import com.example.zbcardemo.data.mapper.ChargingStationMapper
import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.domain.model.DataSourceType
import com.example.zbcardemo.network.model.ChargingStation
import io.reactivex.Observable
import io.reactivex.schedulers.Schedulers
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 调试用假数据源：无需后端即可渲染充电桩列表，并覆盖全部使用情况
 * （空闲/繁忙/满位/离线），实时轮询时可用枪数会变化以体现颜色切换。
 *
 * 仅在 [com.example.zbcardemo.data.BuildConfig].DEBUG 为 true 时被 [com.example.zbcardemo.data.repository.ChargingStationRepositoryImpl] 使用。
 */
class ChargingStationDebugDataSource(
    private val mapper: ChargingStationMapper
) {

    /** 每次调用自增，用于模拟"当前使用情况"的实时变化 */
    private var tick = 0L

    private val baseStations = listOf(
        Seed("ST_001", "国家电网·国贸充电站", "北京市朝阳区建国路 88 号", 0.4, 10, 7, 1.80, ChargingStation.STATUS_OPEN),
        Seed("ST_002", "特来电·大望路快充站", "北京市朝阳区西大望路甲 12 号", 1.2, 8, 1, 1.65, ChargingStation.STATUS_OPEN),
        Seed("ST_003", "星星充电·CBD 广场", "北京市朝阳区东三环中路 39 号", 2.5, 6, 0, 1.95, ChargingStation.STATUS_OPEN),
        Seed("ST_004", "云快充·双井站(维护)", "北京市朝阳区广渠路 66 号", 3.1, 4, 4, 1.50, ChargingStation.STATUS_MAINTENANCE),
        Seed("ST_005", "小桔充电·百子湾", "北京市朝阳区百子湾南二路 29 号", 4.6, 12, 9, 1.40, ChargingStation.STATUS_OPEN),
        Seed("ST_006", "蔚来超充·合生汇", "北京市朝阳区西大望路 21 号", 5.8, 8, 2, 2.10, ChargingStation.STATUS_CLOSED),
    )

    fun nearbyStations(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        onlyAvailable: Boolean
    ): Observable<List<ChargingStationEntity>> {
        return Observable.fromCallable {
            tick += 1
            val dtos = baseStations.map { it.toDto(latitude, longitude, tick) }
            val entities = dtos.map { mapper.toEntity(it, DataSourceType.NETWORK) }
            if (onlyAvailable) entities.filter { it.connectorAvailable > 0 } else entities
        }
            .delaySubscription(SIMULATE_LATENCY_MS, TimeUnit.MILLISECONDS)
            .subscribeOn(Schedulers.io())
    }

    fun realtime(stationId: String): Observable<ChargingStationEntity> {
        return Observable.fromCallable {
            tick += 1
            val seed = baseStations.firstOrNull { it.id == stationId } ?: baseStations.first()
            mapper.toEntity(seed.toDto(seed.latitudeHint, seed.longitudeHint, tick), DataSourceType.NETWORK)
        }
            .subscribeOn(Schedulers.io())
    }

    fun realtimeStream(
        stationId: String,
        intervalSeconds: Long
    ): Observable<ChargingStationEntity> =
        Observable.interval(0, intervalSeconds.coerceAtLeast(1L), TimeUnit.SECONDS, Schedulers.io())
            .map { tick += 1; tick }
            .map {
                val seed = baseStations.firstOrNull { s -> s.id == stationId } ?: baseStations.first()
                mapper.toEntity(seed.toDto(seed.latitudeHint, seed.longitudeHint, it), DataSourceType.NETWORK)
            }
            .distinctUntilChanged()

    private data class Seed(
        val id: String,
        val name: String,
        val address: String,
        val distanceKm: Double,
        val total: Int,
        val baseAvailable: Int,
        val pricePerKwh: Double,
        val status: Int
    ) {
        var latitudeHint: Double = 39.9087
        var longitudeHint: Double = 116.3975

        fun toDto(lat: Double, lng: Double, tick: Long): ChargingStation {
            val index = id.hashCode() and 0x7
            val available = if (status == ChargingStation.STATUS_OPEN) {
                simulateAvailable(total, baseAvailable, index, tick)
            } else {
                0
            }
            return ChargingStation(
                id = id,
                name = name,
                address = address,
                latitude = lat + (index % 5) * 0.001,
                longitude = lng + (index % 3) * 0.001,
                distanceMeters = distanceKm * 1000,
                connectorTotal = total,
                connectorAvailable = available,
                pricePerKwh = pricePerKwh,
                updateTime = System.currentTimeMillis(),
                status = status
            )
        }
    }

    companion object {
        private const val SIMULATE_LATENCY_MS = 250L

        /**
         * 依据 tick 生成 0..total 循环变化的可用枪数，从而在多次刷新中呈现不同颜色。
         */
        private fun simulateAvailable(total: Int, base: Int, seedIndex: Int, tick: Long): Int {
            val step = ((tick + seedIndex) % (total + 1)).toInt()
            // 在基准值附近做有限波动，既保证覆盖各种状态又不至于每次全随机
            return abs((base + step - total / 2)) % (total + 1)
        }
    }
}
