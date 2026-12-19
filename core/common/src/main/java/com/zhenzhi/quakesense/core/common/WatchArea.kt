package com.zhenzhi.quakesense.core.common

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 关注区域（v0.1.2）：用户自选的城市，列表「附近」筛选按到这些点的距离排序。
 *
 * 存储格式：用 `名称|纬度|经度` 的字符串存 DataStore（Set<String>），
 * 读取时经 [parseWatchAreas] 还原。这样零额外序列化依赖、DataStore 原生支持。
 */
data class WatchArea(
    val name: String,
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        /** 内置预设城市（离线，无需地图选点 API）。名称用中文，经纬度 WGS84。 */
        val PRESET_CITIES: List<WatchArea> = listOf(
            WatchArea("北京", 39.9042, 116.4074),
            WatchArea("上海", 31.2304, 121.4737),
            WatchArea("广州", 23.1291, 113.2644),
            WatchArea("深圳", 22.5431, 114.0579),
            WatchArea("成都", 30.5728, 104.0668),
            WatchArea("重庆", 29.5630, 106.5516),
            WatchArea("杭州", 30.2741, 120.1551),
            WatchArea("武汉", 30.5928, 114.3055),
            WatchArea("西安", 34.3416, 108.9398),
            WatchArea("南京", 32.0603, 118.7969),
            WatchArea("昆明", 25.0389, 102.7183),
            WatchArea("拉萨", 29.6520, 91.1721),
            WatchArea("乌鲁木齐", 43.8256, 87.6168),
            WatchArea("哈尔滨", 45.8038, 126.5349),
            WatchArea("香港", 22.3193, 114.1694),
            WatchArea("台北", 25.0330, 121.5654),
            WatchArea("东京", 35.6762, 139.6503),
            WatchArea("大阪", 34.6937, 135.5023),
            WatchArea("洛杉矶", 34.0522, -118.2437),
        )
    }
}

/** 序列化成 `名称|纬度|经度`，供 DataStore 存 Set<String> */
fun WatchArea.serialize(): String = "$name|$latitude|$longitude"

/** 反序列化；格式非法返回 null（调用方过滤），名称里不允许出现 | */
fun parseWatchArea(raw: String): WatchArea? {
    val parts = raw.split('|')
    if (parts.size != 3) return null
    val lat = parts[1].toDoubleOrNull() ?: return null
    val lon = parts[2].toDoubleOrNull() ?: return null
    if (parts[0].isBlank()) return null
    return WatchArea(parts[0], lat, lon)
}

fun parseWatchAreas(raw: Set<String>?): Set<WatchArea> =
    raw.orEmpty().mapNotNull { parseWatchArea(it) }.toSet()

/** 球面距离（公里）。任一坐标缺失返回 null。 */
fun distanceKm(lat1: Double?, lon1: Double?, lat2: Double, lon2: Double): Double? {
    if (lat1 == null || lon1 == null) return null
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a))
}

/**
 * 一条地震到最近关注点的距离（公里）。没有关注区域或坐标缺失时返回 null。
 */
fun nearestWatchDistanceKm(
    quakeLat: Double?,
    quakeLon: Double?,
    areas: Set<WatchArea>,
): Double? = areas.mapNotNull { distanceKm(quakeLat, quakeLon, it.latitude, it.longitude) }.minOrNull()
