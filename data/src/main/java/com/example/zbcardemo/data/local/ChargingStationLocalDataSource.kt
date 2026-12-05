package com.example.zbcardemo.data.local

import com.example.zbcardemo.domain.model.ChargingStationEntity
import com.example.zbcardemo.utils.storage.KV
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 本地数据源：使用腾讯 MMKV（经 :utils 的 [KV]）缓存"附近充电桩"结果，
 * 实现离线秒开与网络失败兜底。
 *
 * MMKV 是基于 mmap 的 key-value 存储，读写接近内存速度且进程崩溃不丢数据，
 * 适合存这类"列表快照"；实体通过 Gson 序列化成 JSON 字符串保存。
 */
class ChargingStationLocalDataSource(
    private val gson: Gson
) {

    private val listType by lazy {
        object : TypeToken<List<ChargingStationEntity>>() {}.type
    }

    /**
     * 依据经纬度分桶生成缓存 key（约 3 位小数 ≈ 百米级精度）。
     * 乘以 1000 后取整：同一百米范围内的多次查询共用一份缓存，避免缓存碎片化。
     */
    fun cacheKey(latitude: Double, longitude: Double): String {
        val lat = (latitude * 1000).toLong()
        val lng = (longitude * 1000).toLong()
        return "$KEY_PREFIX${lat}_$lng"
    }

    /** 保存列表快照；同时记录写入时间戳，便于将来实现"缓存过期"策略 */
    fun saveStations(key: String, stations: List<ChargingStationEntity>) {
        KV.putString(key, gson.toJson(stations))
        KV.putLong("$key@ts", System.currentTimeMillis())
    }

    /** 读取缓存；JSON 损坏等异常一律视为"无缓存"（返回 null），保证不影响主流程 */
    fun loadStations(key: String): List<ChargingStationEntity>? {
        val json = KV.getString(key) ?: return null
        return try {
            gson.fromJson<List<ChargingStationEntity>>(json, listType)
        } catch (e: Exception) {
            null
        }
    }

    fun clear() {
        KV.allKeys()?.filter { it.startsWith(KEY_PREFIX) }?.forEach { KV.remove(it) }
    }

    companion object {
        private const val KEY_PREFIX = "stations_nearby_"
    }
}
