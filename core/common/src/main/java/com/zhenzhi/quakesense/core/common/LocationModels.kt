package com.zhenzhi.quakesense.core.common

/**
 * 用户选择的定位方式（设置页可切换）。
 *
 * - [SYSTEM]：用安卓系统自带的定位（GPS + 网络），精度米级，需要运行时授权，消耗少量电量。
 * - [IP]：用 Wolfx geoip.php 按出口 IP 反查，免权限、省电，但精度只有城市级（可能偏差数公里）。
 *
 * 默认 [SYSTEM]——用户换机/升级后第一次进地图就能拿到精确位置；
 * 若用户拒绝定位权限，[EarthquakeRepository.resolveLocation] 会自动降级到 IP，不会白屏。
 */
enum class LocationMode(val label: String, val description: String) {
    SYSTEM("系统定位（GPS/网络）", "精度米级，需授权定位权限，耗电略高"),
    IP("IP 粗略定位", "免权限、省电，精度城市级，可能有数公里偏差");

    companion object {
        /** 从 DataStore 里存的字符串还原；未知值一律回退到 SYSTEM */
        fun fromKey(key: String?): LocationMode = when (key?.lowercase()) {
            "ip" -> IP
            else -> SYSTEM
        }
    }
}

/** 一条实际定位结果的来源，决定 UI 上标注"精确定位"还是"粗略定位" */
enum class LocationSource(val displayName: String) {
    GPS("GPS 精确定位"),
    NETWORK("网络辅助定位"),
    IP("IP 粗略定位");
}
