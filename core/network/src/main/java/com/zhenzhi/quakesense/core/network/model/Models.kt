package com.zhenzhi.quakesense.core.network.model

import com.zhenzhi.quakesense.core.common.LocationSource
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import java.time.Instant

/** 数据源分类：决定这条数据在 App 里走哪条通道（列表 / 预警弹窗 / 海啸页）。 */
enum class SourceCategory {
    /** 地震情报：进列表、地图、详情、统计 */
    INFO,
    /** 紧急地震速报：进全屏预警弹窗 */
    EEW,
    /** 海啸预警：进海啸预警页 */
    TSUNAMI,
}

/**
 * 数据来源。列表/详情/预警都要标清楚是哪家台网发的，否则时区与震度体系会混乱。
 *
 * v0.2.0：从 11 个源扩展到覆盖 CAPQHT(37) + WHEWS(46) 的全部地震/预警/海啸源。
 * 新增源都走 [aggregateOnly] = true 的聚合 WebSocket 通道（两条长连收全部源），
 * 不再逐个对接上游 HTTP；原有 11 个源的直连逻辑保持不变。
 *
 * @param category 数据通道分类
 * @param defaultEnabled 新装用户是否默认开启（情报类克制开启，避免主列表被小震淹没；预警/海啸默认开）
 * @param aggregateOnly true=仅靠聚合 WS 推送，无独立 HTTP 拉取实现
 */
enum class QuakeSource(
    val displayName: String,
    val shortName: String,
    val category: SourceCategory = SourceCategory.INFO,
    val defaultEnabled: Boolean = false,
    val aggregateOnly: Boolean = false,
) {
    // ---------- 原有直连源（保留 HTTP 拉取，category 按实际能力标注） ----------
    CENC("中国地震台网", "中国", SourceCategory.INFO, true),
    JMA("日本气象厅", "日本", SourceCategory.INFO, true),
    SC("四川省地震局", "四川", SourceCategory.EEW, false),
    FJ("福建省地震局", "福建", SourceCategory.EEW, false),
    CQ("重庆市地震局", "重庆", SourceCategory.EEW, false),
    USGS("美国地质调查局", "USGS", SourceCategory.INFO, true),
    EMSC("欧洲地震中心", "EMSC", SourceCategory.INFO, true),
    CWA("中国台湾地区气象部门", "中国台湾", SourceCategory.INFO, true),
    HKO("中国香港天文台", "中国香港", SourceCategory.INFO, true),
    GEONET("新西兰 GeoNet", "新西兰", SourceCategory.INFO, true),
    BMKG("印尼 BMKG", "印尼", SourceCategory.INFO, true),

    // ---------- v0.2.0 聚合情报源（进地震列表，默认开启覆盖面广的几家） ----------
    GFZ("德国 GFZ", "GFZ", SourceCategory.INFO, true, true),
    INGV("意大利 INGV", "INGV", SourceCategory.INFO, true, true),
    AFAD("土耳其 AFAD", "土耳其", SourceCategory.INFO, true, true),
    PHIVOLCS("菲律宾 PHIVOLCS", "菲律宾", SourceCategory.INFO, true, true),
    TMD("泰国气象厅", "泰国", SourceCategory.INFO, false, true),
    USP("巴西 USP", "巴西", SourceCategory.INFO, false, true),
    FUNVISIS("委内瑞拉 FUNVISIS", "委内瑞拉", SourceCategory.INFO, false, true),
    CENAIS("阿尔及利亚 CENAIS", "阿尔及利亚", SourceCategory.INFO, false, true),
    BCSF("法国 BCSF", "法国", SourceCategory.INFO, false, true),
    ICL("冰岛 IMO", "冰岛", SourceCategory.INFO, false, true),
    MMD("缅甸 MMD", "缅甸", SourceCategory.INFO, false, true),
    GA("澳大利亚 GA", "澳大利亚", SourceCategory.INFO, false, true),
    GSRAS("俄罗斯 GSRAS", "俄罗斯", SourceCategory.INFO, false, true),
    IPMA("葡萄牙 IPMA", "葡萄牙", SourceCategory.INFO, false, true),
    NOA("希腊 NOA", "希腊", SourceCategory.INFO, false, true),
    NEPAL("尼泊尔", "尼泊尔", SourceCategory.INFO, false, true),
    BEIJING("北京台网", "北京", SourceCategory.INFO, false, true),
    YUNNAN("云南台网", "云南", SourceCategory.INFO, false, true),
    NINGXIA("宁夏台网", "宁夏", SourceCategory.INFO, false, true),
    FUJIAN("福建台网", "福建台网", SourceCategory.INFO, false, true),
    SSN("墨西哥 SSN", "墨西哥", SourceCategory.INFO, false, true),
    NRCAN("加拿大 NRCAN", "加拿大", SourceCategory.INFO, false, true),
    IAG("秘鲁 IAG", "秘鲁", SourceCategory.INFO, false, true),
    SASMEX_CITY("墨西哥 SASMEX", "墨西哥城", SourceCategory.INFO, false, true),
    SASMEX_REPORT("墨西哥 SASMEX 报告", "墨报告", SourceCategory.INFO, false, true),
    PALERT("中国台湾地区 P-Alert", "P-Alert", SourceCategory.INFO, false, true),
    JMA_REPORT("日本地震信息", "日本情报", SourceCategory.INFO, true, true),
    CWA_REPORT("中国台湾地区地震报告", "台情报", SourceCategory.INFO, false, true),
    KMA_REPORT("韩国地震报告", "韩情报", SourceCategory.INFO, false, true),
    JMA_LPGM("日本长周期地震动", "日本长周期", SourceCategory.INFO, false, true),
    GEONET_DYFI("新西兰 DYFI", "新西兰DYFI", SourceCategory.INFO, false, true),
    BMKG_INTENSITY("印尼烈度", "印尼烈度", SourceCategory.INFO, false, true),
    GEONET_INTENSITY("新西兰烈度", "新西兰烈度", SourceCategory.INFO, false, true),
    PALERT_LPGM("中国台湾地区 P-Alert 长周期", "P长周期", SourceCategory.INFO, false, true),

    // ---------- v0.2.0 聚合预警源（进全屏预警弹窗，默认开启） ----------
    CEA("中国地震预警网", "中国预警", SourceCategory.EEW, true, true),
    CEA_PR("中国省级预警", "省级预警", SourceCategory.EEW, true, true),
    CWA_EEW("中国台湾地区预警", "台预警", SourceCategory.EEW, true, true),
    JMA_EEW("日本紧急地震速报", "日本预警", SourceCategory.EEW, true, true),
    KMA_EEW("韩国预警", "韩预警", SourceCategory.EEW, false, true),
    SHAKEALERT("美国 ShakeAlert", "美预警", SourceCategory.EEW, false, true),
    SASMEX_WARNING("墨西哥预警", "墨预警", SourceCategory.EEW, false, true),
    EARLY_EST("意大利早期估计", "意初期", SourceCategory.EEW, false, true),
    SA_EEW("南美预警", "南美预警", SourceCategory.EEW, false, true),

    // ---------- v0.2.0 聚合海啸源（进海啸预警页，默认开启） ----------
    JMA_TSUNAMI("日本海啸预警", "日本海啸", SourceCategory.TSUNAMI, true, true),
    NOAA_TSUNAMI("NOAA 海啸预警", "NOAA海啸", SourceCategory.TSUNAMI, true, true),
    NMEFC_TSUNAMI("中国海啸预警", "中国海啸", SourceCategory.TSUNAMI, true, true),
    GDACS_TSUNAMI("GDACS 海啸", "GDACS海啸", SourceCategory.TSUNAMI, false, true),
    CWA_TSUNAMI("中国台湾地区海啸", "台海啸", SourceCategory.TSUNAMI, false, true),
    TSUNAMI_CN("中国海啸信息", "海啸信息", SourceCategory.TSUNAMI, false, true),
    NTWC("加拿大海啸", "NTWC", SourceCategory.TSUNAMI, false, true),
    PTWC("太平洋海啸", "PTWC", SourceCategory.TSUNAMI, false, true),
    INCOIS("印度洋海啸", "INCOIS", SourceCategory.TSUNAMI, false, true),
    CAT_TSUNAMI("中美洲海啸", "中美洲海啸", SourceCategory.TSUNAMI, false, true),

    UNKNOWN("未知来源", "未知", SourceCategory.INFO, false, false);

    /** 是否为全球/地区源（Wolfx 之外的免费直连源，走 GlobalQuakeRemoteDataSource） */
    val isGlobal: Boolean
        get() = this in setOf(USGS, EMSC, CWA, HKO, GEONET, BMKG)

    /** 是否地震情报类（列表/地图/详情/统计可见） */
    val isInfo: Boolean get() = category == SourceCategory.INFO

    companion object {
        /** 新装用户默认开启的源（由 [defaultEnabled] 汇总，避免多处维护两份清单） */
        val DEFAULT_ENABLED: Set<QuakeSource> = entries.filter { it.defaultEnabled }.toSet()

        /**
         * 上游 key → 源。两个 API 的短名可能不同（如 WHEWS 的 cea-pr / capqe 的 cea_pr），
         * 统一在这里归一，解析器只认 [QuakeSource]。
         */
        fun fromKey(key: String?): QuakeSource = when (key?.lowercase()?.replace('-', '_')) {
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
            "gfz" -> GFZ
            "ingv" -> INGV
            "afad" -> AFAD
            "phivolcs" -> PHIVOLCS
            "tmd" -> TMD
            "usp" -> USP
            "funvisis" -> FUNVISIS
            "cenais" -> CENAIS
            "bcsf" -> BCSF
            "icl" -> ICL
            "mmd" -> MMD
            "ga" -> GA
            "gsras" -> GSRAS
            "ipma" -> IPMA
            "noa" -> NOA
            "nepal" -> NEPAL
            "beijing" -> BEIJING
            "yunnan" -> YUNNAN
            "ningxia" -> NINGXIA
            "fujian" -> FUJIAN
            "ssn" -> SSN
            "nrcan" -> NRCAN
            "iag" -> IAG
            "sasmex_city" -> SASMEX_CITY
            "sasmex_report" -> SASMEX_REPORT
            "palert_eq" -> PALERT
            "jma_report" -> JMA_REPORT
            "cwa_report" -> CWA_REPORT
            "kma_report" -> KMA_REPORT
            "jma_lpgm" -> JMA_LPGM
            "geonet_dyfi" -> GEONET_DYFI
            "bmkg_intensity" -> BMKG_INTENSITY
            "geonet_intensity" -> GEONET_INTENSITY
            "palert_lpgm" -> PALERT_LPGM
            // 预警
            "cea" -> CEA
            "cea_pr" -> CEA_PR
            "cwa_eew" -> CWA_EEW
            "jma_eew" -> JMA_EEW
            "kma_eew" -> KMA_EEW
            "shakealert" -> SHAKEALERT
            "sasmex_warning" -> SASMEX_WARNING
            "early_est" -> EARLY_EST
            "sa_eew" -> SA_EEW
            // 海啸
            "jma_tsunami" -> JMA_TSUNAMI
            "noaa_tsunami" -> NOAA_TSUNAMI
            "nmefc_tsunami", "tsunami" -> NMEFC_TSUNAMI
            "gdacs_tsunami" -> GDACS_TSUNAMI
            "cwa_tsunami" -> CWA_TSUNAMI
            "ntwc" -> NTWC
            "ptwc" -> PTWC
            "incois" -> INCOIS
            "cat_tsunami" -> CAT_TSUNAMI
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

/**
 * 海啸预警事件（v0.2.0）。
 *
 * 两个聚合 API 的海啸源字段各异（JMA 给 areas 数组、NOAA 给 segments、中国海啸给 level_text），
 * 这里抽成统一领域模型，只保留 App 展示真正需要的字段：级别、发信时刻、区域列表、来源、原文链接。
 *
 * 级别 [level] 归一到 0~4：0=信息/解除，1=预报，2=注意报，3=警报，4=大警报。
 * 这样海啸页的配色与排序可以统一处理，不必关心上游各家的等级字符串。
 */
data class TsunamiAlert(
    /** 全局唯一 id（用上游 id，加来源前缀防撞车） */
    val id: String,
    val source: QuakeSource,
    val eventId: String,
    /** 第几报：同一事件后续报覆盖旧报 */
    val serial: Int,
    /** 归一级别 0~4 */
    val level: Int,
    /** 上游原始级别文案（如 "津波警报" / "Warning" / "橙色"） */
    val levelText: String,
    /** 发信时刻 */
    val announceTime: Instant?,
    /** 海啸到达/预报时刻 */
    val targetTime: Instant?,
    /** 触发地震的震中地名（可能为空，如 JMA 津波予报只有区域） */
    val place: String,
    val magnitude: Double?,
    val latitude: Double?,
    val longitude: Double?,
    /** 受影响的区域（名称 + 级别 + 浪高） */
    val areas: List<TsunamiAreaInfo>,
    /** 标题 / 要点 */
    val headline: String,
    /** 详情原文链接 */
    val detailUrl: String = "",
    /** 是否已解除 */
    val isCancelled: Boolean = false,
) {
    /** 是否需要提醒用户（未解除且级别≥预报） */
    val isActive: Boolean get() = !isCancelled && level >= 1

    /** 级别展示名 */
    val levelLabel: String
        get() = when (level) {
            4 -> "大海啸警报"
            3 -> "海啸警报"
            2 -> "海啸注意报"
            1 -> "海啸预报"
            else -> if (isCancelled) "已解除" else "海啸信息"
        }
}

data class TsunamiAreaInfo(
    val name: String,
    /** 归一级别 0~4 */
    val level: Int,
    /** 最大浪高（米），可能为空 */
    val maxWaveHeight: Double? = null,
    /** 预计到达时刻文本（上游给的多为本地时间字符串） */
    val arrivalText: String = "",
)
