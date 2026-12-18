package com.zhenzhi.quakesense.feature.map

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 坐标系转换：WGS84（Wolfx 原始经纬度）→ GCJ-02（高德/腾讯等国内瓦片所用坐标系）。
 *
 * 为什么必须转：
 *  高德瓦片是 GCJ-02（俗称"火星坐标"），而 Wolfx 地震数据、OpenStreetMap 都是 WGS84。
 *  若把 WGS84 经纬度直接打到高德底图上，震中会偏移约 300~600 米——对地震类应用
 *  来说这是不可接受的误差（震中位置本身就是关键信息）。所以上图前统一转成 GCJ-02。
 *
 * 算法来源：国测局 GCJ-02 公开偏移算法（业界通用实现），纯数学、无网络、无依赖。
 * 注意：境外坐标（如日本 JMA 数据）不在 GCJ-02 覆盖范围，原样返回——
 *  高德底图在境外虽以 WGS84 近似，但境外偏移算法对境外点无意义，保持原值最稳妥。
 */
internal object CoordTransform {

    private const val PI = 3.1415926535897932384626
    /** 克拉索夫斯基椭球长半轴 */
    private const val A = 6378245.0
    /** 第一偏心率平方 */
    private const val EE = 0.00669342162296594323

    /** 粗略判断坐标是否在中国境内（GCJ-02 只对中国境内有效） */
    private fun outOfChina(lat: Double, lon: Double): Boolean =
        lon < 73.66 || lon > 135.05 || lat < 3.86 || lat > 53.55

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    /**
     * WGS84 → GCJ-02。返回 (纬度, 经度) 顺序的 Pair。
     * 境外坐标原样返回，避免对非中国区域施加无意义的偏移。
     */
    fun wgs84ToGcj02(lat: Double, lon: Double): Pair<Double, Double> {
        if (outOfChina(lat, lon)) return lat to lon
        var dLat = transformLat(lon - 105.0, lat - 35.0)
        var dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        dLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        return (lat + dLat) to (lon + dLon)
    }
}
