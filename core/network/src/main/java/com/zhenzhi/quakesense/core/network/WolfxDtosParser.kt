package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.EewArea
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.SpecialReport
import com.zhenzhi.quakesense.core.network.model.TsunamiArea
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
import com.zhenzhi.quakesense.core.network.model.UserLocation
import com.zhenzhi.quakesense.core.network.model.ServerTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import java.time.Instant

/**
 * Wolfx 原始 JSON → 领域模型。
 *
 * 解析原则（很重要，改动时请守住）：
 *  1. 任何字段缺失／类型不对 → 用默认值，不抛异常
 *  2. 单个条目解析失败 → 跳过这一条，不能整批失败
 *  3. 每条都带上 [QuakeSource]，避免时区与震度体系串台
 *
 * 这个类不依赖 Android 框架，所以可以直接写纯 JVM 单测（见 WolfxDtosParserTest）。
 */
class WolfxDtosParser {

    private companion object {
        const val MAX_LIST_ITEMS = 50
    }

    // ------------------------------------------------------------------
    // 地震列表
    // ------------------------------------------------------------------

    /** cenc_eqlist.json：键为 No1~No50，未使用的槽位是空字符串 */
    fun parseCencEqList(raw: String): List<Earthquake> {
        val root = asObject(raw) ?: return emptyList()
        return (1..MAX_LIST_ITEMS).mapNotNull { index ->
            root.obj("No$index")?.let(::parseCencItem)
        }
    }

    private fun parseCencItem(item: JsonObject): Earthquake? {
        // 空槽位可能是 {} 或 ""，两者都拿不到 EventID
        val eventId = item.string("EventID") ?: return null
        val place = item.string("location") ?: "震源调查中"
        val originTime = TimeFormats.parseCenc(item.string("time"))
            ?: TimeFormats.parseCenc(item.string("time_full"))
        val magnitudeRaw = item.string("magnitude").orEmpty()

        return Earthquake(
            id = "cenc:$eventId",
            source = QuakeSource.CENC,
            eventId = eventId,
            title = item.string("Title") ?: "地震情报",
            place = place,
            magnitudeRaw = magnitudeRaw,
            magnitudeValue = magnitudeRaw.toDoubleOrNull(),
            depthRaw = item.string("depth").orEmpty(),
            intensity = SeismicIntensity.fromCencIntensity(item.string("intensity")),
            latitude = item.double("latitude")?.takeIf { it != 0.0 },
            longitude = item.double("longitude")?.takeIf { it != 0.0 },
            originTime = originTime,
            reportTime = TimeFormats.parseCenc(item.string("ReportTime")) ?: originTime,
            info = item.string("info").orEmpty(),
            isReviewed = item.string("type")?.equals("reviewed", ignoreCase = true) ?: true,
        )
    }

    /** jma_eqlist.json：结构与 CENC 类似，但时间是 UTC+9 且震度是 1~7 体系 */
    fun parseJmaEqList(raw: String): List<Earthquake> {
        val root = asObject(raw) ?: return emptyList()
        return (1..MAX_LIST_ITEMS).mapNotNull { index ->
            root.obj("No$index")?.let(::parseJmaItem)
        }
    }

    private fun parseJmaItem(item: JsonObject): Earthquake? {
        val eventId = item.string("EventID") ?: return null
        val originTime = TimeFormats.parseJma(item.string("time_full"))
            ?: TimeFormats.parseJma(item.string("time"))
        val magnitudeRaw = item.string("magnitude").orEmpty()

        return Earthquake(
            id = "jma:$eventId",
            source = QuakeSource.JMA,
            eventId = eventId,
            title = item.string("Title") ?: "地震情報",
            place = item.string("location") ?: "震源調査中",
            magnitudeRaw = magnitudeRaw,
            magnitudeValue = magnitudeRaw.toDoubleOrNull(),
            depthRaw = item.string("depth").orEmpty(),
            intensity = SeismicIntensity.fromJmaShindo(item.string("shindo")),
            latitude = item.double("latitude")?.takeIf { it != 0.0 },
            longitude = item.double("longitude")?.takeIf { it != 0.0 },
            originTime = originTime,
            reportTime = originTime,
            info = item.string("info").orEmpty(),
        )
    }

    // ------------------------------------------------------------------
    // 紧急地震速报
    // ------------------------------------------------------------------

    /**
     * 中国地震台网 / 四川 / 福建 / 重庆 的预警结构一致，共用一个解析器。
     *
     * 注意 `Magunitude` 是官方文档标注的废弃拼写，这里优先读 `Magnitude`，
     * 读不到再回退，保证旧接口也能用。
     */
    fun parseChinaEew(raw: String, source: QuakeSource): EewAlert? {
        val root = asObject(raw) ?: return null
        val eventId = root.string("EventID") ?: return null
        if (eventId.isBlank()) return null

        val magnitude = root.double("Magnitude") ?: root.double("Magunitude")
        val depth = root.double("Depth")?.takeIf { it > 0.0 }
        val intensityRaw = root.string("MaxIntensity")
        val originTime = TimeFormats.parseCenc(root.string("OriginTime"))
        val reportTime = TimeFormats.parseCenc(root.string("ReportTime")) ?: originTime

        return EewAlert(
            id = "${source.name.lowercase()}:$eventId",
            source = source,
            eventId = eventId,
            serial = root.int("ReportNum") ?: root.int("Serial") ?: 1,
            originTime = originTime,
            announceTime = reportTime,
            place = root.string("HypoCenter") ?: "震源调查中",
            latitude = root.double("Latitude")?.takeIf { it != 0.0 },
            longitude = root.double("Longitude")?.takeIf { it != 0.0 },
            magnitude = magnitude?.takeIf { it > 0.0 },
            depth = depth,
            maxIntensity = SeismicIntensity.fromCencIntensity(intensityRaw),
            // 中国的 EEW 接口本身就是预警通道，只要出报即视为预警
            isWarning = true,
            // 注意括号：Kotlin 里 elvis (?:) 的优先级高于比较运算，
            // 写成 `a ?: b >= 3` 会被解析成 `(a ?: b) >= 3`，类型直接对不上。
            isFinal = root.bool("isFinal") ?: ((root.int("ReportNum") ?: 1) >= 3),
            isCancel = root.bool("isCancel") ?: false,
            isTraining = root.bool("isTraining") ?: false,
            isSea = root.bool("isSea") ?: false,
            areas = emptyList(),
            text = root.string("Text").orEmpty(),
        )
    }

    /** jma_eew.json：字段最丰富，也最容易踩坑（训练报/取消报/假定震源） */
    fun parseJmaEew(raw: String): EewAlert? {
        val root = asObject(raw) ?: return null
        val eventId = root.string("EventID") ?: return null
        if (eventId.isBlank()) return null

        val originTime = TimeFormats.parseJma(root.string("OriginTime"))
        val announceTime = TimeFormats.parseJma(root.string("AnnouncedTime")) ?: originTime

        // Magnitude 是推荐字段；Magunitude 是废弃拼写，仅做回退
        val magnitude = root.double("Magnitude") ?: root.double("Magunitude")
        // 未知值会写成 0，不能当成真实震级展示
        val depth = root.double("Depth")?.takeIf { it > 0.0 }

        return EewAlert(
            id = "jma:$eventId",
            source = QuakeSource.JMA,
            eventId = eventId,
            serial = root.int("Serial") ?: 1,
            originTime = originTime,
            announceTime = announceTime,
            place = root.string("Hypocenter") ?: "震源調査中",
            latitude = root.double("Latitude")?.takeIf { it != 0.0 },
            longitude = root.double("Longitude")?.takeIf { it != 0.0 },
            magnitude = magnitude?.takeIf { it > 0.0 },
            depth = depth,
            maxIntensity = SeismicIntensity.fromJmaShindo(root.string("MaxIntensity")),
            isWarning = root.bool("isWarn") ?: false,
            isFinal = root.bool("isFinal") ?: false,
            isCancel = root.bool("isCancel") ?: false,
            isTraining = root.bool("isTraining") ?: false,
            isSea = root.bool("isSea") ?: false,
            areas = parseEewAreas(root),
            text = root.string("OriginalText").orEmpty(),
        )
    }

    /** WarnArea 有时是 JSON 数组，有时被序列化成字符串，两种都要能读 */
    private fun parseEewAreas(root: JsonObject): List<EewArea> {
        val array: JsonArray = root.array("WarnArea")
            ?: root.string("WarnArea")?.let { text ->
                runCatching { WolfxJson.parseToJsonElement(text) as? JsonArray }.getOrNull()
            }
            ?: return emptyList()

        return array.mapNotNull { element ->
            val area = element as? JsonObject ?: return@mapNotNull null
            val name = area.string("Chiiki") ?: return@mapNotNull null
            EewArea(
                name = name,
                intensityHigh = area.string("Shindo1").orEmpty(),
                intensityLow = area.string("Shindo2").orEmpty(),
                expectedTime = area.string("Time").orEmpty(),
                type = area.string("Type").orEmpty(),
            )
        }
    }

    // ------------------------------------------------------------------
    // 津波 / 特别情报
    // ------------------------------------------------------------------

    fun parseTsunami(raw: String): TsunamiStatus {
        val root = asObject(raw) ?: return TsunamiStatus.None
        val report = root.obj("report")
        val areas = root.array("areas")?.mapNotNull { element ->
            val area = element as? JsonObject ?: return@mapNotNull null
            val name = area.string("name") ?: return@mapNotNull null
            TsunamiArea(
                name = name,
                level = area.string("level") ?: "none",
                maxWaveHeight = area.obj("maxWave")?.double("height"),
                firstWaveTime = area.obj("firstWave")?.string("time")?.let(TimeFormats::parseIso),
            )
        } ?: emptyList()

        return TsunamiStatus(
            // 没有 status 字段说明接口还没给出有效数据，落到 None 的状态值，
            // 不要写成 "unknown" —— UI 靠这个值判断"暂无数据"还是"状态未知"。
            status = root.string("status") ?: TsunamiStatus.None.status,
            reason = root.string("reason").orEmpty(),
            areas = areas,
            text = root.string("text").orEmpty(),
            updatedAt = report?.string("time")?.let(TimeFormats::parseIso),
        )
    }

    fun parseSpecialEq(raw: String): List<SpecialReport> {
        val root = asObject(raw) ?: return emptyList()
        return root.array("reports")?.mapNotNull { element ->
            val report = element as? JsonObject ?: return@mapNotNull null
            val product = report.string("product") ?: return@mapNotNull null
            SpecialReport(
                product = product,
                title = report.string("title") ?: report.string("label") ?: product,
                label = report.string("label").orEmpty(),
                status = report.string("status") ?: "issued",
                time = report.string("time")?.let(TimeFormats::parseIso),
                text = report.string("text").orEmpty(),
            )
        } ?: emptyList()
    }

    // ------------------------------------------------------------------
    // 定位 / 标准时间
    // ------------------------------------------------------------------

    /**
     * geoip.php：按请求源 IP 反查的粗略位置。
     * 经纬度有时是 null（境外 IP 也可能给），安全取 null。
     */
    fun parseGeoip(raw: String): UserLocation? {
        val root = asObject(raw) ?: return null
        val ip = root.string("ip") ?: return null
        return UserLocation(
            ip = ip,
            countryNameZh = root.string("country_name_zh").orEmpty(),
            provinceNameZh = root.string("province_name_zh").orEmpty(),
            cityZh = root.string("city_zh").orEmpty(),
            // double() 内部走 string()：JsonPrimitive 数字的 content 就是数字文本，能正确解析
            latitude = root.double("latitude")?.takeIf { it != 0.0 },
            longitude = root.double("longitude")?.takeIf { it != 0.0 },
            // geoip 是出口 IP 反查，城市级精度，明确标注避免被误当 GPS
            source = com.zhenzhi.quakesense.core.common.LocationSource.IP,
        )
    }

    /**
     * ntp.json：服务器标准时间。
     * JST/CST 是 {"str": "...", "int": ...} 嵌套对象，timestamp 是顶层毫秒数。
     */
    fun parseNtp(raw: String): ServerTime? {
        val root = asObject(raw) ?: return null
        val timestamp = root.long("timestamp") ?: return null
        return ServerTime(
            timestampMs = timestamp,
            cstText = root.obj("CST")?.string("str").orEmpty(),
            jstText = root.obj("JST")?.string("str").orEmpty(),
        )
    }

    // ------------------------------------------------------------------

    private fun asObject(raw: String): JsonObject? =
        runCatching { WolfxJson.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    /** 便捷方法：给 UI 用的震级文案 */
    fun magnitudeText(earthquake: Earthquake): String = Formatters.magnitude(earthquake.magnitudeRaw)

    /** 供 WebSocket 层复用的时间戳解析（毫秒字符串） */
    fun parseEpochMillis(raw: String?): Instant? =
        raw?.toLongOrNull()?.let { Instant.ofEpochMilli(it) }
}
