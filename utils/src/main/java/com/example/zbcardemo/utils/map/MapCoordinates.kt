package com.example.zbcardemo.utils.map

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 坐标转换工具：WGS-84（GPS 原始坐标）→ GCJ-02（高德/腾讯等国内底图坐标）。
 *
 * 高德底图使用 GCJ-02，若直接用 WGS-84 点位标注会产生数百米偏移，
 * 地图展示前统一经此工具转换；境外坐标不偏移，原样返回。
 */
object MapCoordinates {

    /** 克拉索夫斯基椭球长半轴 */
    private const val A = 6378245.0

    /** 椭球偏心率平方 */
    private const val EE = 0.00669342162296594323

    /**
     * WGS-84 转 GCJ-02。
     *
     * @return 长度为 2 的数组：[纬度, 经度]，便于 Java 侧直接取值
     */
    fun wgs84ToGcj02(latitude: Double, longitude: Double): DoubleArray {
        if (outOfChina(latitude, longitude)) {
            return doubleArrayOf(latitude, longitude)
        }
        var dLat = transformLatitude(longitude - 105.0, latitude - 35.0)
        var dLng = transformLongitude(longitude - 105.0, latitude - 35.0)
        val radLat = latitude / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = dLat * 180.0 / (A * (1 - EE) / (magic * sqrtMagic) * PI)
        dLng = dLng * 180.0 / (A / sqrtMagic * cos(radLat) * PI)
        return doubleArrayOf(latitude + dLat, longitude + dLng)
    }

    /** 中国大陆范围外不做偏移 */
    private fun outOfChina(latitude: Double, longitude: Double): Boolean =
        longitude < 72.004 || longitude > 137.8347 || latitude < 0.8293 || latitude > 55.8271

    private fun transformLatitude(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLongitude(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
