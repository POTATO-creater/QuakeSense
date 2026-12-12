package com.zhenzhi.quakesense.core.common

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 数值展示的格式化工具。接口里这些字段常常是 "不明"、空串或字符串型数字。 */
object Formatters {

    /** "5.2" → "M5.2"；"不明"/空/null → "M—" */
    fun magnitude(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "不明" || s == "-" || s == "null") return "M—"
        val value = s.removePrefix("M").removePrefix("m").toDoubleOrNull() ?: return "M$s"
        return "M%.1f".format(value)
    }

    /** 数值形式的震级（CENC EEW 用数值型） */
    fun magnitude(value: Double?): String =
        if (value == null || value <= 0.0) "M—" else "M%.1f".format(value)

    /** "30km" / "30" / "10 km" → "30 km"；未知 → "深度不明" */
    fun depth(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s == "不明" || s == "null") return "深度不明"
        val number = Regex("""\d+(\.\d+)?""").find(s)?.value ?: return "深度不明"
        val value = number.toDoubleOrNull() ?: return "深度不明"
        return if (value == 0.0) "深度不明" else "${trimZero(value)} km"
    }

    fun depth(value: Double?): String =
        if (value == null || value <= 0.0) "深度不明" else "${trimZero(value)} km"

    /** 经纬度展示："35.6°N 139.7°E" */
    fun coordinate(lat: Double?, lon: Double?): String {
        if (lat == null || lon == null) return "坐标未知"
        if (lat == 0.0 && lon == 0.0) return "坐标未知"
        val latText = "%.1f°%s".format(kotlin.math.abs(lat), if (lat >= 0) "N" else "S")
        val lonText = "%.1f°%s".format(kotlin.math.abs(lon), if (lon >= 0) "E" else "W")
        return "$latText $lonText"
    }

    private fun trimZero(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
}

/** 震中与用户位置的大圆距离，用于详情页「距你 xx km」 */
object GeoDistance {

    private const val EARTH_RADIUS_KM = 6371.0

    fun betweenKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun describe(km: Double): String = when {
        km < 1 -> "震中就在附近"
        km < 100 -> "距你约 ${km.toInt()} km"
        else -> "距你约 ${(km / 10).toInt() * 10} km"
    }
}
