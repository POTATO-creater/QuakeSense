package com.zhenzhi.quakesense.core.common

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 地震波传播模型（v0.2.4，纯函数、可单测）。
 *
 * P 波（纵波，Primary）传播最快、破坏力小；S 波（横波，Secondary）较慢、是主要致灾波。
 * 采用地震学常用地壳平均速度近似：P ≈ 6.0 km/s，S ≈ 3.5 km/s。
 * 供地图双色波前等时圈与「到用户位置的到达时间」估算共用，所有数据源通用。
 */
object SeismicWave {

    const val P_VELOCITY_KM_S: Double = 6.0
    const val S_VELOCITY_KM_S: Double = 3.5

    /** 地球平均半径（km），用于大圆距离与波前圆计算 */
    const val EARTH_RADIUS_KM: Double = 6371.0

    /** 波前扩散超过此时长后不再绘制（波早已传遍视野，继续画只会是无意义的大圆） */
    const val MAX_PROPAGATION_SEC: Long = 900L

    enum class Phase(val label: String, val velocityKmS: Double) {
        P("P 波", P_VELOCITY_KM_S),
        S("S 波", S_VELOCITY_KM_S),
    }

    /** 经过 [elapsedSec] 秒后，某相位波前传播半径（km）；负数视作 0 */
    fun radiusKm(phase: Phase, elapsedSec: Double): Double =
        if (elapsedSec <= 0.0) 0.0 else elapsedSec * phase.velocityKmS

    /** 传播 [distanceKm] 公里所需秒数；非正距离视作 0 */
    fun arrivalSeconds(distanceKm: Double, phase: Phase): Double =
        if (distanceKm <= 0.0) 0.0 else distanceKm / phase.velocityKmS

    /** 两点大圆距离（km，Haversine，用 asin 避免远距离 acos 精度问题） */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2.0 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /**
     * 以 (lat, lon) 为圆心、半径 [radiusKm] 生成闭合圆点列（WGS84 近似，供地图绘制）。
     * 小半径内误差可忽略；极点附近对经度缩放做下限保护，防止除零。
     */
    fun circlePoints(
        lat: Double,
        lon: Double,
        radiusKm: Double,
        steps: Int = 72,
    ): List<Pair<Double, Double>> {
        if (radiusKm <= 0.0 || steps < 3) return emptyList()
        val angular = radiusKm / EARTH_RADIUS_KM
        val dLatDeg = Math.toDegrees(angular)
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val dLonDeg = Math.toDegrees(angular / cosLat)
        return (0 until steps).map { i ->
            val theta = 2.0 * Math.PI * i / steps
            (lat + dLatDeg * sin(theta)) to (lon + dLonDeg * cos(theta))
        }
    }
}
