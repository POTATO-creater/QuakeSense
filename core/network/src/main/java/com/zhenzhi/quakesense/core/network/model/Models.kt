package com.zhenzhi.quakesense.core.network.model

import com.zhenzhi.quakesense.core.common.LocationSource
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import java.time.Instant

/** 数据来源。列表/详情/预警都要标清楚是哪家台网发的，否则时区与震度体系会混乱。 */
enum class QuakeSource(val displayName: String, val shortName: String) {
    CENC("中国地震台网", "中国"),
    JMA("日本气象厅", "日本"),
    SC("四川省地震局", "四川"),
    FJ("福建省地震局", "福建"),
    CQ("重庆市地震局", "重庆"),
    // 免费免鉴权的全球/地区源（见 docs/GLOBAL-QUAKES.md）
    USGS("美国地质调查局", "USGS"),
    EMSC("欧洲地震中心", "EMSC"),
    CWA("中国台湾地区气象部门", "中国台湾"),
    HKO("中国香港天文台", "中国香港"),
    // v0.1.2 新增：新西兰 GeoNet、印尼 BMKG（均免费免鉴权）
    GEONET("新西兰 GeoNet", "新西兰"),
    BMKG("印尼 BMKG", "印尼"),
    UNKNOWN("未知来源", "未知");

    /** 是否为全球/地区源（Wolfx 之外的免费直连源） */
    val isGlobal: Boolean
        get() = this in setOf(USGS, EMSC, CWA, HKO, GEONET, BMKG)

    companion object {
        fun fromKey(key: String?): QuakeSource = when (key?.lowercase()) {
            "cenc" -> CENC
            "jma" -> JMA
            "sc" -> SC
            "fj" -> FJ
            "cq" -> CQ
            "usgs" -> USGS
            "emsc" -> EMSC
            "cwa" -> CWA
            "hko" -> HKO
            "geonet" -> GEONET
            "bmkg" -> BMKG
            else -> UNKNOWN
        }
    }
}

/**
 * 统一的地震条目模型（列表 + 详情共用一个）。
 *
 * 设计取舍：保留 [magnitudeRaw] / [depthRaw] 这类原始字符串，
 * 因为接口经常给 "不明"、"30km"、"5.2" 三种形态，
 * 直接转成数值会丢信息。展示时统一走 core:common 的 Formatters。
 */
data class Earthquake(
    /** 全局唯一 id，加来源前缀避免 CENC 与 JMA 的 EventID 撞车 */
    val id: String,
    val source: QuakeSource,
    val eventId: String,
    val title: String,
    /** 震源地名称，如 "四川省雅安市" */
    val place: String,
    val magnitudeRaw: String,
    val magnitudeValue: Double?,
    val depthRaw: String,
    val intensity: SeismicIntensity,
    val latitude: Double?,
    val longitude: Double?,
    /** 发震时刻（已统一为 Instant） */
    val originTime: Instant?,
    /** 发布时刻 */
    val reportTime: Instant?,
    /** 津波/海啸等补充说明，可能为空 */
    val info: String = "",
    /** CENC 专有：true 表示人工确认（reviewed），false 表示自动测定（automatic） */
    val isReviewed: Boolean = true,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
}

/**
 * 紧急地震速报（EEW）。
 *
 * ⚠️ 必须过滤的三类消息（漏了会误报，见 docs/API-MAP.md）：
 *  - [isTraining] 训练报：日本气象厅定期演练，不是真地震
 *  - [isCancel]   取消报：之前发错了
 *  - [hasContent] 为 false：占位/空报
 */
data class EewAlert(
    val id: String,
    val source: QuakeSource,
    val eventId: String,
    /** 第几报。同一 eventId 的后续报会更新本对象的字段 */
    val serial: Int,
    val originTime: Instant?,
    val announceTime: Instant?,
    val place: String,
    val latitude: Double?,
    val longitude: Double?,
    val magnitude: Double?,
    val depth: Double?,
    val maxIntensity: SeismicIntensity,
    val isWarning: Boolean,
    val isFinal: Boolean,
    val isCancel: Boolean,
    val isTraining: Boolean,
    val isSea: Boolean,
    val areas: List<EewArea> = emptyList(),
    val text: String = "",
) {
    /** 可以真正推送给用户的条件 */
    val shouldNotify: Boolean get() = !isTraining && !isCancel && place.isNotBlank() && place != "不明"

    /**
     * 预警转成列表条目（地方台网 SC/FJ/CQ 无历史列表接口，用当前预警在列表占一条）。
     * id 加 `eew:` 前缀，避免与 CENC/JMA 列表的 `cenc:`/`jma:` 撞车。
     */
    fun toEarthquake(): Earthquake = Earthquake(
        id = "eew:${source.name}:$eventId",
        source = source,
        eventId = eventId,
        title = "地震预警",
        place = place,
        magnitudeRaw = magnitude?.toString().orEmpty(),
        magnitudeValue = magnitude,
        depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
        intensity = maxIntensity,
        latitude = latitude,
        longitude = longitude,
        originTime = originTime,
        reportTime = announceTime ?: originTime,
        info = "预警通道实时事件",
        isReviewed = false,
    )
}

data class EewArea(
    val name: String,
    /** 预测震度上限/下限，JMA 给 "5弱" 这类字符串 */
    val intensityHigh: String,
    val intensityLow: String,
    /** 主要动到达预测时刻，JMA 给 "HHMMSS"，不明为 "//////" */
    val expectedTime: String,
    /** "予報" 或 "警報" */
    val type: String,
)

/** 津波（海啸）状态。v0.0.1 只做展示，不做推送。 */
data class TsunamiStatus(
    val status: String,
    val reason: String,
    val areas: List<TsunamiArea>,
    val text: String,
    val updatedAt: Instant?,
) {
    /** 是否处于需要提醒的状态 */
    val isActive: Boolean
        get() = status == "active" || status == "forecast_only"

    /** 有明确危险等级的区域 */
    val alarmingAreas: List<TsunamiArea>
        get() = areas.filter { it.level in setOf("major_warning", "warning", "advisory") }

    companion object {
        val None = TsunamiStatus("uninitialized", "暂无数据", emptyList(), "", null)
    }
}

data class TsunamiArea(
    val name: String,
    /** major_warning / warning / advisory / forecast / cleared / none */
    val level: String,
    val maxWaveHeight: Double?,
    val firstWaveTime: Instant?,
) {
    val levelLabel: String
        get() = when (level) {
            "major_warning" -> "大津波警报"
            "warning" -> "津波警报"
            "advisory" -> "津波注意报"
            "forecast" -> "津波预报"
            "cleared" -> "已解除"
            "none" -> "无津波"
            else -> level
        }
}

/** 特别情报（南海トラフ临时情报 / 北海道・三陸沖后续地震注意情报） */
data class SpecialReport(
    val product: String,
    val title: String,
    val label: String,
    val status: String,
    val time: Instant?,
    val text: String,
) {
    val isCancelled: Boolean get() = status == "cancelled"
}

/**
 * 用户位置（统一领域模型）。
 *
 * 来源有两种，靠 [source] 区分，UI 必须如实标注，不能让用户把 IP 定位误当 GPS：
 *  - [LocationSource.IP]：geoip.php 按请求源 IP 反查，城市级精度，可能有几公里偏差；
 *  - [LocationSource.GPS] / [LocationSource.NETWORK]：安卓系统定位（见 core:location），
 *    精度米级，返回 WGS84 经纬度与精度半径。
 *
 * 无论哪种来源，经纬度都是 WGS84；上图前必须经 CoordTransform 转 GCJ-02 与高德底图对齐。
 */
data class UserLocation(
    val ip: String = "",
    val countryNameZh: String = "",
    val provinceNameZh: String = "",
    val cityZh: String = "",
    val latitude: Double?,
    val longitude: Double?,
    /** 定位来源，决定 UI 标注"精确定位"还是"粗略定位" */
    val source: LocationSource = LocationSource.IP,
    /** 系统定位的精度半径（米）；IP 定位为 null */
    val accuracyMeters: Float? = null,
) {
    val hasCoordinate: Boolean get() = latitude != null && longitude != null

    /** 展示用：省 + 市，缺哪个就退到国家 */
    val displayName: String
        get() = if (source == LocationSource.IP) {
            listOf(provinceNameZh, cityZh).filter { it.isNotBlank() }.joinToString("")
                .ifBlank { countryNameZh.ifBlank { "当前位置" } }
        } else {
            listOf(provinceNameZh, cityZh).filter { it.isNotBlank() }.joinToString("")
                .ifBlank { source.displayName }
        }

    /** 地图标记上的精度说明，例如 "GPS 精确定位 · ±12 米" 或 "IP 粗略定位" */
    val accuracyLabel: String
        get() = if (source == LocationSource.IP) {
            "IP 粗略定位"
        } else {
            val radius = accuracyMeters?.let { " · ±${it.toInt()} 米" }.orEmpty()
            "${source.displayName}$radius"
        }
}

/**
 * 服务器标准时间（ntp.json）。
 *
 * 用服务器返回的 UNIX 毫秒时间戳做基准，本地用 SystemClock 走秒，
 * 避免每帧都请求网络。断网时用最后一次校准值继续走。
 */
data class ServerTime(
    /** 服务器 UNIX 毫秒时间戳，用于校准本地时钟 */
    val timestampMs: Long,
    /** 中国标准时 UTC+8 文本，如 "2026-12-19 09:38:20" */
    val cstText: String,
    /** 日本标准时 UTC+9 文本 */
    val jstText: String,
)
