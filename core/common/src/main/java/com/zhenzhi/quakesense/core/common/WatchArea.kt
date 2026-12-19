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
        /**
         * 内置预设城市（离线，无需地图选点 API）。名称用中文，经纬度 WGS84。
         *
         * v0.1.5 从 19 个扩充到 80+：全国省会/直辖市 + 地震多发城市（川滇甘青新藏等）
         * + 港澳台 + 海外主要城市。顺序按「国内主要城市 → 地震多发区 → 港澳台 → 海外」，
         * 设置页默认展示前若干个，输入关键字可搜索全部。
         */
        val PRESET_CITIES: List<WatchArea> = listOf(
            // ---------------- 直辖市 / 省会 ----------------
            WatchArea("北京", 39.9042, 116.4074),
            WatchArea("天津", 39.3434, 117.3616),
            WatchArea("上海", 31.2304, 121.4737),
            WatchArea("重庆", 29.5630, 106.5516),
            WatchArea("石家庄", 38.0428, 114.5149),
            WatchArea("太原", 37.8706, 112.5489),
            WatchArea("呼和浩特", 40.8426, 111.7492),
            WatchArea("沈阳", 41.8057, 123.4315),
            WatchArea("大连", 38.9140, 121.6147),
            WatchArea("长春", 43.8171, 125.3235),
            WatchArea("哈尔滨", 45.8038, 126.5349),
            WatchArea("南京", 32.0603, 118.7969),
            WatchArea("杭州", 30.2741, 120.1551),
            WatchArea("合肥", 31.8206, 117.2272),
            WatchArea("福州", 26.0745, 119.2965),
            WatchArea("厦门", 24.4798, 118.0894),
            WatchArea("南昌", 28.6820, 115.8579),
            WatchArea("济南", 36.6512, 117.1201),
            WatchArea("青岛", 36.0671, 120.3826),
            WatchArea("郑州", 34.7466, 113.6254),
            WatchArea("武汉", 30.5928, 114.3055),
            WatchArea("长沙", 28.2282, 112.9388),
            WatchArea("广州", 23.1291, 113.2644),
            WatchArea("深圳", 22.5431, 114.0579),
            WatchArea("南宁", 22.8170, 108.3665),
            WatchArea("海口", 20.0440, 110.1999),
            WatchArea("成都", 30.5728, 104.0668),
            WatchArea("贵阳", 26.6470, 106.6302),
            WatchArea("昆明", 25.0389, 102.7183),
            WatchArea("拉萨", 29.6520, 91.1721),
            WatchArea("西安", 34.3416, 108.9398),
            WatchArea("兰州", 36.0611, 103.8343),
            WatchArea("西宁", 36.6171, 101.7782),
            WatchArea("银川", 38.4872, 106.2309),
            WatchArea("乌鲁木齐", 43.8256, 87.6168),

            // ---------------- 地震多发城市 / 重点区域 ----------------
            WatchArea("绵阳", 31.4675, 104.6796),
            WatchArea("雅安", 29.9805, 103.0133),
            WatchArea("宜宾", 28.7518, 104.6432),
            WatchArea("西昌", 27.8944, 102.2640),
            WatchArea("马尔康", 31.8994, 102.2214),
            WatchArea("大理", 25.6065, 100.2676),
            WatchArea("丽江", 26.8550, 100.2277),
            WatchArea("玉溪", 24.3520, 102.5465),
            WatchArea("普洱", 22.8251, 100.9662),
            WatchArea("陇南", 33.4010, 104.9217),
            WatchArea("天水", 34.5809, 105.7249),
            WatchArea("玉树", 33.0040, 97.0065),
            WatchArea("喀什", 39.4704, 75.9898),
            WatchArea("伊宁", 43.9090, 81.3241),
            WatchArea("日喀则", 29.2675, 88.8810),
            WatchArea("林芝", 29.6490, 94.3624),
            WatchArea("唐山", 39.6305, 118.1802),
            WatchArea("烟台", 37.4638, 121.4479),
            WatchArea("泉州", 24.8741, 118.6757),
            WatchArea("漳州", 24.5130, 117.6471),
            WatchArea("汕头", 23.3541, 116.6819),
            WatchArea("三亚", 18.2528, 109.5119),

            // ---------------- 港澳台 ----------------
            WatchArea("香港", 22.3193, 114.1694),
            WatchArea("澳门", 22.1987, 113.5439),
            WatchArea("台北", 25.0330, 121.5654),
            WatchArea("高雄", 22.6273, 120.3014),
            WatchArea("花莲", 23.9910, 121.6112),

            // ---------------- 海外主要城市 ----------------
            WatchArea("东京", 35.6762, 139.6503),
            WatchArea("大阪", 34.6937, 135.5023),
            WatchArea("札幌", 43.0618, 141.3545),
            WatchArea("仙台", 38.2682, 140.8694),
            WatchArea("福冈", 33.5904, 130.4017),
            WatchArea("首尔", 37.5665, 126.9780),
            WatchArea("马尼拉", 14.5995, 120.9842),
            WatchArea("雅加达", -6.2088, 106.8456),
            WatchArea("曼谷", 13.7563, 100.5018),
            WatchArea("新加坡", 1.3521, 103.8198),
            WatchArea("加德满都", 27.7172, 85.3240),
            WatchArea("伊斯坦布尔", 41.0082, 28.9784),
            WatchArea("雅典", 37.9838, 23.7275),
            WatchArea("罗马", 41.9028, 12.4964),
            WatchArea("洛杉矶", 34.0522, -118.2437),
            WatchArea("旧金山", 37.7749, -122.4194),
            WatchArea("西雅图", 47.6062, -122.3321),
            WatchArea("纽约", 40.7128, -74.0060),
            WatchArea("墨西哥城", 19.4326, -99.1332),
            WatchArea("圣地亚哥", -33.4489, -70.6693),
            WatchArea("惠灵顿", -41.2866, 174.7756),
            WatchArea("奥克兰", -36.8485, 174.7633),
            WatchArea("悉尼", -33.8688, 151.2093),
            WatchArea("墨尔本", -37.8136, 144.9631),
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

/**
 * 按关键字过滤预设城市（纯函数，便于单测）。
 * 空关键字返回前 [defaultLimit] 个（低端机避免一次组合过多 chip），
 * 有输入时按城市名包含匹配、最多返回全部匹配项。
 */
fun filterPresetCities(query: String, defaultLimit: Int = 20): List<WatchArea> {
    val q = query.trim()
    return if (q.isEmpty()) {
        WatchArea.PRESET_CITIES.take(defaultLimit)
    } else {
        WatchArea.PRESET_CITIES.filter { it.name.contains(q, ignoreCase = true) }
    }
}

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
