package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant

/**
 * 全球/地区免费地震源解析器。
 *
 * 设计原则（与 WolfxDtosParser 一致）：
 *  1. 任何字段缺失/类型不符都返回 null 或用默认值，绝不抛异常拖垮整个源；
 *  2. 每条记录单独 try，坏一条不影响其他条；
 *  3. **震度体系不混算**：USGS 的 MMI、ExpTech 的 CWA 10 级、HKO 的描述都不是
 *     CENC 烈度或 JMA 震度，统一用 Unknown 强度，把原始强度写进 info 让详情如实展示。
 *
 * 时间统一成 Instant：
 *  - USGS / ExpTech：Unix 毫秒；
 *  - EMSC / HKO：ISO-8601 字符串（HKO 带 +08:00 偏移）。
 */
class GlobalQuakeParser(
    private val json: Json = WolfxJson,
) {
    /** 解析根对象；非 JSON / 结构不符一律返回 null，绝不抛异常打断其他源 */
    private fun parseRoot(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    // ------------------------------------------------------------------
    // USGS：GeoJSON FeatureCollection
    // ------------------------------------------------------------------
    /** USGS 一次最多保留的条数（按发震时间倒序取前 50 条），避免一次拉取过多 */
    private val USGS_MAX_ITEMS = 50

    fun parseUsgs(raw: String): List<Earthquake> {
        val root = parseRoot(raw) ?: return emptyList()
        val features = root.array("features") ?: return emptyList()
        return features.mapNotNull { element ->
            runCatching { parseUsgsFeature(element as? JsonObject ?: return@runCatching null) }
                .getOrNull()
        }
            .sortedByDescending { it.originTime }
            .take(USGS_MAX_ITEMS)
    }

    private fun parseUsgsFeature(feature: JsonObject): Earthquake? {
        val props = feature.obj("properties") ?: return null
        val id = feature.string("id") ?: return null
        val mag = props.double("mag")
        val rawPlace = props.string("place") ?: props.string("title") ?: "未知区域"
        // 英文地名用内置离线词典翻译成中文（免费、零额外请求）
        val place = UsgsPlaceTranslator.translate(rawPlace)
        val timeMs = props.long("time")
        val coords = feature.obj("geometry")?.array("coordinates")
        val (lon, lat, depth) = coords?.toFloatTriple() ?: Triple(null, null, null)

        // MMI（修订麦加利烈度）是独立体系，不与 CENC 烈度/JMA 震度混算；
        // 优先取 mmi，缺失时退回 cdi（社区报告烈度）。
        val mmi = props.double("mmi") ?: props.double("cdi")
        val intensity = SeismicIntensity.fromMmi(mmi)
        val intensityNote = mmi?.let { "MMI ${fmt(it)}" }.orEmpty()

        return Earthquake(
            id = "usgs:$id",
            source = QuakeSource.USGS,
            eventId = id,
            title = "M ${fmt(mag)} · $place",
            place = place,
            magnitudeRaw = mag?.let { fmt(it) }.orEmpty(),
            magnitudeValue = mag,
            depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
            intensity = intensity,
            latitude = lat,
            longitude = lon,
            originTime = timeMs?.let { Instant.ofEpochMilli(it) },
            reportTime = props.long("updated")?.let { Instant.ofEpochMilli(it) },
            info = listOf("USGS 全球数据", intensityNote, "原文地名：$rawPlace")
                .filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = props.string("status") == "reviewed",
        )
    }

    // ------------------------------------------------------------------
    // EMSC：GeoJSON FeatureCollection，但 time 是 ISO 字符串、depth 是负数约定
    // ------------------------------------------------------------------
    fun parseEmsc(raw: String): List<Earthquake> {
        val root = parseRoot(raw) ?: return emptyList()
        val features = root.array("features") ?: return emptyList()
        return features.mapNotNull { element ->
            runCatching { parseEmscFeature(element as? JsonObject ?: return@runCatching null) }
                .getOrNull()
        }
    }

    private fun parseEmscFeature(feature: JsonObject): Earthquake? {
        val props = feature.obj("properties") ?: return null
        val id = feature.string("id") ?: return null
        val mag = props.double("mag")
        val region = props.string("flynn_region") ?: "未知区域"
        val coords = feature.obj("geometry")?.array("coordinates")
        val (lon, lat, depthRaw) = coords?.toFloatTriple() ?: Triple(null, null, null)
        // FDSN 约定：GeoJSON 第三分量是负深度（海平面以下为负），取绝对值才是公里数
        val depth = depthRaw?.let { kotlin.math.abs(it) }

        return Earthquake(
            id = "emsc:$id",
            source = QuakeSource.EMSC,
            eventId = id,
            title = "M ${fmt(mag)} · $region",
            place = region,
            magnitudeRaw = mag?.let { fmt(it) }.orEmpty(),
            magnitudeValue = mag,
            depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
            intensity = SeismicIntensity.Unknown,
            latitude = lat,
            longitude = lon,
            originTime = TimeFormats.parseIso(props.string("time")),
            reportTime = TimeFormats.parseIso(props.string("lastupdate")),
            info = listOf("EMSC 全球数据", props.string("auth")?.let { "台网 $it" }.orEmpty())
                .filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = false,
        )
    }

    // ------------------------------------------------------------------
    // ExpTech DPIP：中国台湾地区地震报告（JSON 数组，时间 Unix 毫秒）
    // ------------------------------------------------------------------
    fun parseExpTech(raw: String): List<Earthquake> {
        val array = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return array.mapNotNull { element ->
            runCatching { parseExpTechItem(element as? JsonObject ?: return@runCatching null) }
                .getOrNull()
        }
    }

    private fun parseExpTechItem(item: JsonObject): Earthquake? {
        val id = item.string("id") ?: return null
        val mag = item.double("mag")
        val place = item.string("loc") ?: "未知区域"
        val depth = item.double("depth")
        val timeMs = item.long("time")
        // CWA 10 级震度（0-9），与 CENC/JMA 不同体系——只写 info
        val cwaInt = item.int("int")
        val intensityNote = cwaInt?.let { "CWA 震度${cwaIntLabel(it)}" }.orEmpty()

        return Earthquake(
            id = "cwa:$id",
            source = QuakeSource.CWA,
            eventId = id,
            title = "M ${fmt(mag)} · $place",
            place = place,
            magnitudeRaw = mag?.let { fmt(it) }.orEmpty(),
            magnitudeValue = mag,
            depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
            intensity = SeismicIntensity.Unknown,
            latitude = item.double("lat"),
            longitude = item.double("lon"),
            originTime = timeMs?.let { Instant.ofEpochMilli(it) },
            reportTime = timeMs?.let { Instant.ofEpochMilli(it) },
            info = listOf("中国台湾地区气象部门数据（ExpTech 转发）", intensityNote)
                .filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = true,
        )
    }

    // ------------------------------------------------------------------
    // HKO：中国香港天文台地震速报。
    // 实测 dataType=qem 直接返回单条对象 {lat,lon,mag,region,ptime,updateTime}，
    // 文档另描述 {records:[...]} 结构——两种都兼容。
    // ------------------------------------------------------------------
    fun parseHko(raw: String): List<Earthquake> {
        val root = parseRoot(raw) ?: return emptyList()
        val items: List<JsonObject> = when {
            root.containsKey("lat") || root.containsKey("mag") -> listOf(root)
            else -> root.array("records")?.mapNotNull { it as? JsonObject }.orEmpty()
        }
        return items.mapNotNull { runCatching { parseHkoItem(it) }.getOrNull() }
    }

    private fun parseHkoItem(item: JsonObject): Earthquake? {
        val mag = item.double("mag")
        val region = item.string("region") ?: return null
        val lat = item.double("lat")
        val lon = item.double("lon")
        val origin = TimeFormats.parseIso(item.string("ptime")) ?: TimeFormats.parseCenc(item.string("ptime"))
        // 用 ptime 毫秒做稳定 id：HKO 速报对象没有独立事件 id
        val idKey = origin?.toEpochMilli()?.toString() ?: "$lat-$lon-${mag ?: 0}"
        val intensityNote = item.string("intensity")?.let { "强度 $it" }.orEmpty()

        return Earthquake(
            id = "hko:$idKey",
            source = QuakeSource.HKO,
            eventId = idKey,
            title = "M ${fmt(mag)} · $region",
            place = region,
            magnitudeRaw = mag?.let { fmt(it) }.orEmpty(),
            magnitudeValue = mag,
            depthRaw = "",
            intensity = SeismicIntensity.Unknown,
            latitude = lat,
            longitude = lon,
            originTime = origin,
            reportTime = TimeFormats.parseIso(item.string("updateTime"))
                ?: TimeFormats.parseCenc(item.string("updateTime")),
            info = listOf("中国香港天文台速报", intensityNote).filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = true,
        )
    }

    // ------------------------------------------------------------------
    // GeoNet：新西兰地震目录（GeoJSON FeatureCollection，时间 RFC3339，震度 MMI 整数）
    // ------------------------------------------------------------------
    fun parseGeoNet(raw: String): List<Earthquake> {
        val root = parseRoot(raw) ?: return emptyList()
        val features = root.array("features") ?: return emptyList()
        return features.mapNotNull { element ->
            runCatching { parseGeoNetFeature(element as? JsonObject ?: return@runCatching null) }
                .getOrNull()
        }
            .sortedByDescending { it.originTime }
            .take(USGS_MAX_ITEMS)
    }

    private fun parseGeoNetFeature(feature: JsonObject): Earthquake? {
        val props = feature.obj("properties") ?: return null
        // quality=deleted 是 GeoNet 人工复核后删除的条目，必须过滤，否则会显示假地震
        if (props.string("quality")?.equals("deleted", ignoreCase = true) == true) return null
        val id = props.string("publicID") ?: return null
        val mag = props.double("magnitude")
        val rawPlace = props.string("locality") ?: "新西兰"
        val place = UsgsPlaceTranslator.translate(rawPlace)
        val coords = feature.obj("geometry")?.array("coordinates")
        val (lon, lat, depth) = coords?.toFloatTriple() ?: Triple(null, null, null)
        // GeoNet 的 mmi 是修订麦加利烈度整数，与 USGS 同一体系
        val mmi = props.double("mmi")
        val intensity = SeismicIntensity.fromMmi(mmi)
        val intensityNote = mmi?.let { "MMI ${fmt(it)}" }.orEmpty()

        return Earthquake(
            id = "geonet:$id",
            source = QuakeSource.GEONET,
            eventId = id,
            title = "M ${fmt(mag)} · $place",
            place = place,
            magnitudeRaw = mag?.let { fmt(it) }.orEmpty(),
            magnitudeValue = mag,
            depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
            intensity = intensity,
            latitude = lat,
            longitude = lon,
            originTime = TimeFormats.parseIso(props.string("time")),
            reportTime = null,
            info = listOf("新西兰 GeoNet", intensityNote).filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = props.string("quality") == "best",
        )
    }

    // ------------------------------------------------------------------
    // BMKG：印尼气象地球物理局地震目录（Infogempa.gempa 单对象或数组，印尼语地名）
    // ------------------------------------------------------------------
    fun parseBmkg(raw: String): List<Earthquake> {
        val root = parseRoot(raw) ?: return emptyList()
        val info = root.obj("Infogempa") ?: return emptyList()
        val gempaArray = info.array("gempa")
        val items: List<JsonObject> = if (gempaArray != null) {
            gempaArray.mapNotNull { it as? JsonObject }
        } else {
            listOfNotNull(info.obj("gempa"))
        }
        return items.mapNotNull { runCatching { parseBmkgItem(it) }.getOrNull() }
    }

    private fun parseBmkgItem(item: JsonObject): Earthquake? {
        val mag = item.double("Magnitude") ?: item.double("mag") ?: return null
        // 地名：Wilayah 是印尼语描述（较长），保留原文不做臆造翻译
        val place = item.string("Wilayah") ?: "印度尼西亚"
        // 坐标串："-4.92,130.44" → (lat, lon)；注意顺序是 纬度,经度
        val (lat, lon) = item.string("Coordinates")?.split(",")?.let { parts ->
            if (parts.size == 2) (parts[0].trim().toDoubleOrNull() to parts[1].trim().toDoubleOrNull())
            else null
        } ?: (item.double("lat") to item.double("lon"))
        val depthRaw = item.string("Kedalaman") ?: ""
        val depth = Regex("""-?\d+""").find(depthRaw)?.value?.toDoubleOrNull()
        val origin = TimeFormats.parseIso(item.string("DateTime"))
        // 稳定 id：用发震时刻毫秒
        val idKey = origin?.toEpochMilli()?.toString() ?: "$lat-$lon-${mag}"
        // Dirasakan 是印尼语烈度描述（如 "II-III Banda"），写进 info 不参与混算
        val feltNote = item.string("Dirasakan")?.let { "有感 $it" }.orEmpty()

        return Earthquake(
            id = "bmkg:$idKey",
            source = QuakeSource.BMKG,
            eventId = idKey,
            title = "M ${fmt(mag)} · $place",
            place = place,
            magnitudeRaw = fmt(mag),
            magnitudeValue = mag,
            depthRaw = depth?.let { "${it.toInt()}km" }.orEmpty(),
            intensity = SeismicIntensity.Unknown,
            latitude = lat,
            longitude = lon,
            originTime = origin,
            reportTime = null,
            info = listOf("印尼 BMKG", feltNote).filter { it.isNotBlank() }.joinToString(" · "),
            isReviewed = true,
        )
    }

    // ------------------------------------------------------------------

    /** GeoJSON coordinates [lon, lat, depth] → (lon, lat, depth) */
    private fun JsonArray.toFloatTriple(): Triple<Double?, Double?, Double?> {
        val lon = getOrNull(0)?.asDoubleOrNull()
        val lat = getOrNull(1)?.asDoubleOrNull()
        val depth = getOrNull(2)?.asDoubleOrNull()
        return Triple(lon, lat, depth)
    }

    private fun JsonElement.asDoubleOrNull(): Double? = (this as? JsonPrimitive)
        ?.contentOrNull?.trim()?.toDoubleOrNull()

    private fun fmt(value: Double?): String = value?.let { "%.1f".format(it) } ?: "?"

    /** CWA 震度 0-9 → 人类可读符号；见 docs/GLOBAL-QUAKES.md */
    private fun cwaIntLabel(level: Int): String = when (level) {
        0 -> "0"; 1 -> "1"; 2 -> "2"; 3 -> "3"; 4 -> "4"
        5 -> "5弱"; 6 -> "5强"; 7 -> "6弱"; 8 -> "6强"; 9 -> "7"
        else -> level.toString()
    }
}
