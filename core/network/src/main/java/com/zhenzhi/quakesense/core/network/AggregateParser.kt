package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.TsunamiAreaInfo
import com.zhenzhi.quakesense.core.network.model.TsunamiAlert
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * 聚合源解析器（v0.2.0）。
 *
 * 把 CAPQHT 与 WHEWS 两个 API 的帧统一解析成 App 的领域模型。
 * 两个 API 的外壳/字段/时间格式都不同，但都遵循「Data 外壳 + md5」的约定：
 *  - CAPQHT 帧：`{"type":"usgs","Data":{…},"md5":"…"}`
 *  - WHEWS  帧：`{"Data":{…},"md5":"…","source":"usgs"}`，首连是这些帧的数组
 *
 * 设计原则（与现有解析器一致）：
 *  - 纯函数、无副作用，便于单测；
 *  - 任何字段缺失/类型不符都返回 null 或空，绝不抛异常崩 App；
 *  - 时间统一到 [Instant]；CAPQHT 给毫秒戳，WHEWS 给本地时间字符串（多数 UTC+8，JMA 系 UTC+9）。
 */
class AggregateParser {

    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** 解析结果：一条帧可能对应地震情报 / 预警 / 海啸 / 心跳 / 无关源。 */
    sealed interface Parsed {
        data class Info(val quake: Earthquake) : Parsed
        data class Eew(val alert: EewAlert) : Parsed
        data class Tsunami(val alert: TsunamiAlert) : Parsed
        data class Mention(val md5: String) : Parsed
        data object Heartbeat : Parsed
        data object Ignored : Parsed
    }

    // ------------------------------------------------------------------
    // CAPQHT：{"type":"usgs","Data":{…},"md5":"…"}
    // ------------------------------------------------------------------

    /**
     * 解析 CAPQHT 的一帧。
     * @param frame 单帧 JSON 文本
     * @param enabled 当前启用的源集合；关闭的源解析后丢弃（省电、避免无用写库）
     */
    fun parseCapquake(frame: String, enabled: Set<QuakeSource>): Parsed = runCatching {
        val root = json.parseToJsonElement(frame) as? JsonObject ?: return@runCatching Parsed.Ignored
        val type = root.string("type") ?: return@runCatching Parsed.Ignored
        if (type == "heartbeat") return@runCatching Parsed.Heartbeat
        val source = QuakeSource.fromKey(type)
        if (source == QuakeSource.UNKNOWN) return@runCatching Parsed.Ignored
        val data = root.obj("Data") ?: return@runCatching Parsed.Ignored
        val md5 = root.string("md5").orEmpty()
        parseBySource(source, data, md5, enabled, ApiFamily.CAPQUAKE) ?: Parsed.Ignored
    }.getOrElse { t ->
        AppLog.w("CAPQHT 帧解析失败: ${t.message}")
        Parsed.Ignored
    }

    /**
     * 解析 CAPQHT `/v3/all` 快照：顶层是 `{"type":"all","usgs":{"Data":{…},"md5":"…"},…}`。
     * 返回各源最新一条的解析结果（已按启用源过滤）。
     */
    fun parseCapquakeSnapshot(body: String, enabled: Set<QuakeSource>): List<Parsed> = runCatching {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching emptyList()
        root.entries.mapNotNull { (key, value) ->
            if (key == "type" || value !is JsonObject) return@mapNotNull null
            val source = QuakeSource.fromKey(key)
            if (source == QuakeSource.UNKNOWN) return@mapNotNull null
            val data = value.obj("Data") ?: return@mapNotNull null
            val md5 = value.string("md5").orEmpty()
            parseBySource(source, data, md5, enabled, ApiFamily.CAPQUAKE)
        }
    }.getOrElse { emptyList() }

    // ------------------------------------------------------------------
    // WHEWS：{"Data":{…},"md5":"…","source":"usgs"}，首连为数组
    // ------------------------------------------------------------------

    /** 解析 WHEWS 的一帧（对象或数组）。数组时返回多条。 */
    fun parseWhews(frame: String, enabled: Set<QuakeSource>): List<Parsed> = runCatching {
        val element = json.parseToJsonElement(frame)
        val frames = when (element) {
            is JsonArray -> element
            is JsonObject -> listOf(element)
            else -> return@runCatching emptyList()
        }
        frames.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val key = obj.string("source") ?: return@mapNotNull null
            val source = QuakeSource.fromKey(key)
            if (source == QuakeSource.UNKNOWN) return@mapNotNull null
            val data = obj.obj("Data") ?: return@mapNotNull null
            val md5 = obj.string("md5").orEmpty()
            parseBySource(source, data, md5, enabled, ApiFamily.WHEWS)
        }
    }.getOrElse { t ->
        AppLog.w("WHEWS 帧解析失败: ${t.message}")
        emptyList()
    }

    // ------------------------------------------------------------------
    // 按源分类解析
    // ------------------------------------------------------------------

    private enum class ApiFamily { CAPQUAKE, WHEWS }

    private fun parseBySource(
        source: QuakeSource,
        data: JsonObject,
        md5: String,
        enabled: Set<QuakeSource>,
        family: ApiFamily,
    ): Parsed? {
        if (source !in enabled) return null
        return when (source.category) {
            com.zhenzhi.quakesense.core.network.model.SourceCategory.INFO ->
                parseInfo(source, data, md5, family)?.let { Parsed.Info(it) }
            com.zhenzhi.quakesense.core.network.model.SourceCategory.EEW ->
                parseEew(source, data, md5, family)?.let { Parsed.Eew(it) }
            com.zhenzhi.quakesense.core.network.model.SourceCategory.TSUNAMI ->
                parseTsunami(source, data, md5, family)?.let { Parsed.Tsunami(it) }
        }
    }

    // ---------------- 情报（地震列表） ----------------

    private fun parseInfo(source: QuakeSource, d: JsonObject, md5: String, family: ApiFamily): Earthquake? {
        val (id, place, magRaw, depthRaw, intensity, origin, report, lat, lon) = when (family) {
            ApiFamily.CAPQUAKE -> {
                val id = d.string("id") ?: d.string("event_id") ?: return null
                val place = d.string("location").orEmpty()
                val magRaw = d.string("magnitude").orEmpty()
                val depthRaw = d.string("depth").orEmpty()
                val intensity = when (source) {
                    QuakeSource.JMA, QuakeSource.JMA_REPORT -> SeismicIntensity.fromJmaShindo(d.string("max_intensity") ?: d.string("intensity"))
                    QuakeSource.CENC -> SeismicIntensity.fromCencIntensity(d.string("intensity"))
                    else -> d.double("mmi")?.let { SeismicIntensity.fromMmi(it) }
                        ?: SeismicIntensity.fromMmi(d.string("max_intensity")?.toDoubleOrNull())
                }
                val origin = d.long("OriginTime")?.let { Instant.ofEpochMilli(it) }
                    ?: parseFlexibleTime(d.string("originTime"), source)
                val report = d.long("Recvtime")?.let { Instant.ofEpochMilli(it) }
                    ?: parseFlexibleTime(d.string("recvtime"), source)
                InfoFields(id, place, magRaw, depthRaw, intensity, origin, report, d.double("latitude"), d.double("longitude"))
            }
            ApiFamily.WHEWS -> {
                val id = d.string("id") ?: d.string("eventId") ?: return null
                val place = d.string("placeName") ?: d.string("location").orEmpty()
                val magRaw = d.string("magnitude").orEmpty()
                val depthRaw = d.string("depth").orEmpty()
                val intensity = when (source) {
                    QuakeSource.JMA, QuakeSource.JMA_REPORT -> SeismicIntensity.fromJmaShindo(d.string("epiIntensity"))
                    QuakeSource.CENC -> SeismicIntensity.fromCencIntensity(d.string("intensity"))
                    else -> SeismicIntensity.fromMmi(d.string("epiIntensity")?.toDoubleOrNull())
                }
                val origin = parseFlexibleTime(d.string("shockTime"), source)
                    ?: d.long("OriginTime")?.let { Instant.ofEpochMilli(it) }
                val report = parseFlexibleTime(d.string("updateTime") ?: d.string("createTime"), source)
                    ?: d.long("Recvtime")?.let { Instant.ofEpochMilli(it) }
                InfoFields(id, place, magRaw, depthRaw, intensity, origin, report, d.double("latitude"), d.double("longitude"))
            }
        }

        if (place.isBlank() && origin == null) return null
        val magValue = magRaw.toDoubleOrNull()
        val reviewed = d.string("type")?.equals("reviewed", true) == true ||
            d.string("infoTypeName")?.contains("正式") == true ||
            d.string("infoTypeName")?.equals("reviewed", true) == true
        return Earthquake(
            // 加来源前缀避免跨台网 eventId 撞车；md5 作为额外去重键写进 title 之外的 info
            id = "${source.name}:$id",
            source = source,
            eventId = id,
            title = place.ifBlank { source.displayName },
            place = place.ifBlank { source.displayName },
            magnitudeRaw = magRaw,
            magnitudeValue = magValue,
            depthRaw = formatDepth(depthRaw),
            intensity = intensity,
            latitude = lat,
            longitude = lon,
            originTime = origin,
            reportTime = report,
            info = buildInfo(md5, d.string("infoTypeName")),
            isReviewed = reviewed,
        )
    }

    private data class InfoFields(
        val id: String, val place: String, val magRaw: String, val depthRaw: String,
        val intensity: SeismicIntensity, val origin: Instant?, val report: Instant?,
        val lat: Double?, val lon: Double?,
    )

    // ---------------- 紧急地震速报 ----------------

    private fun parseEew(source: QuakeSource, d: JsonObject, md5: String, family: ApiFamily): EewAlert? {
        val id = d.string("id") ?: d.string("event_id") ?: return null
        val place = when (family) {
            ApiFamily.CAPQUAKE -> d.string("location").orEmpty()
            ApiFamily.WHEWS -> d.string("placeName") ?: d.string("epicenter_name").orEmpty()
        }
        val magRaw = d.string("magnitude").orEmpty()
        val origin = when (family) {
            ApiFamily.CAPQUAKE -> d.long("OriginTime")?.let { Instant.ofEpochMilli(it) }
                ?: parseFlexibleTime(d.string("originTime"), source)
            ApiFamily.WHEWS -> parseFlexibleTime(d.string("shockTime"), source)
        }
        val announce = when (family) {
            ApiFamily.CAPQUAKE -> d.long("AnnouncedTime")?.let { Instant.ofEpochMilli(it) }
                ?: parseFlexibleTime(d.string("announcedTime"), source)
            ApiFamily.WHEWS -> parseFlexibleTime(d.string("createTime"), source)
        }
        val serialRaw = d.string("serial") ?: d.string("updates") ?: "1"
        val maxIntensity = when (family) {
            ApiFamily.CAPQUAKE -> SeismicIntensity.fromJmaShindo(d.string("max_intensity"))
            ApiFamily.WHEWS -> SeismicIntensity.fromJmaShindo(d.string("epiIntensity"))
        }
        val cancel = d.bool("is_cancel") == true || d.bool("cancel") == true ||
            d.bool("cancelled") == true || d.string("status")?.contains("取消") == true
        val training = d.bool("is_training") == true || d.string("title")?.contains("訓練") == true ||
            d.string("title")?.contains("演练") == true || d.string("info_type")?.contains("訓練") == true
        val final = d.bool("isFinal") == true || d.bool("final") == true ||
            d.string("info_type")?.contains("最終") == true
        return EewAlert(
            id = "eew:${source.name}:$id",
            source = source,
            eventId = id,
            serial = serialRaw.toIntOrNull() ?: 1,
            originTime = origin,
            announceTime = announce,
            place = place,
            latitude = d.double("latitude"),
            longitude = d.double("longitude"),
            magnitude = magRaw.toDoubleOrNull(),
            depth = d.double("depth"),
            maxIntensity = maxIntensity,
            isWarning = d.string("title")?.contains("警報") == true || d.bool("isWarning") == true,
            isFinal = final,
            isCancel = cancel,
            isTraining = training,
            isSea = d.bool("isSea") == true,
            text = d.string("headline") ?: d.string("title").orEmpty(),
        )
    }

    // ---------------- 海啸 ----------------

    private fun parseTsunami(source: QuakeSource, d: JsonObject, md5: String, family: ApiFamily): TsunamiAlert? {
        val id = d.string("id") ?: d.string("event_id") ?: return null
        // 级别：优先归一数字字段，其次从文案推断
        val levelNum = d.int("level")
        val levelText = d.string("level_text") ?: d.string("level_name") ?: d.string("reportColor").orEmpty()
        val level = normalizeTsunamiLevel(levelNum, levelText, d.string("headline"), d.string("title"))
        val cancelled = d.bool("cancelled") == true || d.bool("is_cancel") == true ||
            d.bool("cancel") == true || d.bool("cleared") == true ||
            d.string("headline")?.contains("解除") == true || d.string("headline")?.contains("過ぎた") == true
        val areas = mutableListOf<TsunamiAreaInfo>()
        val areasArr = d.array("areas")
        if (areasArr != null) {
            for (el in areasArr) {
                val a = el as? JsonObject ?: continue
                val name = a.string("name") ?: a.string("area").orEmpty()
                if (name.isBlank()) continue
                val aLevel = normalizeTsunamiLevel(a.int("level"), a.string("kind"), a.string("kindCode"))
                areas += TsunamiAreaInfo(
                    name = name,
                    level = aLevel,
                    maxWaveHeight = a.double("maxHeight") ?: a.double("max_height"),
                    arrivalText = a.string("arrivalTime") ?: a.string("arrival").orEmpty(),
                )
            }
        }
        // 触发地震震中：各源字段不一，尽力取
        val place = when (family) {
            ApiFamily.CAPQUAKE -> d.string("location").orEmpty()
            ApiFamily.WHEWS -> d.string("placeName") ?: d.obj("shockInfo")?.string("placeName").orEmpty()
        }
        val announce = when (family) {
            ApiFamily.CAPQUAKE -> d.long("AnnouncedTime")?.let { Instant.ofEpochMilli(it) }
                ?: parseFlexibleTime(d.string("announcedTime"), source)
            ApiFamily.WHEWS -> parseFlexibleTime(d.string("issueTime") ?: d.string("createTime"), source)
        }
        val target = when (family) {
            ApiFamily.CAPQUAKE -> d.string("time")?.let { parseFlexibleTime(it, source) }
                ?: d.double("time_ts")?.let { Instant.ofEpochMilli((it * 1000).toLong()) }
            ApiFamily.WHEWS -> parseFlexibleTime(d.string("targetDateTime") ?: d.string("expires"), source)
        }
        return TsunamiAlert(
            id = "tsunami:${source.name}:$id",
            source = source,
            eventId = id,
            serial = d.int("serial") ?: d.int("updates") ?: d.int("batch") ?: 1,
            level = level,
            levelText = levelText.ifBlank { level.toString() },
            announceTime = announce,
            targetTime = target,
            place = place,
            magnitude = d.double("magnitude") ?: d.obj("shockInfo")?.double("magnitude"),
            latitude = d.double("latitude") ?: d.obj("shockInfo")?.double("latitude"),
            longitude = d.double("longitude") ?: d.obj("shockInfo")?.double("longitude"),
            areas = areas,
            headline = d.string("headline") ?: d.string("title") ?: d.string("level_text").orEmpty(),
            detailUrl = d.string("html_url") ?: d.string("detailUrl").orEmpty(),
            isCancelled = cancelled,
        )
    }

    /** 把各家的海啸等级归一到 0~4。纯函数，便于单测。 */
    internal fun normalizeTsunamiLevel(num: Int?, vararg texts: String?): Int {
        if (num != null && num in 0..4) return num
        // 上游繁简混用（JMA 给「津波警報」，中国源给「海啸警报」），统一成简体再匹配
        val all = texts.filter { !it.isNullOrBlank() }.joinToString(" ").lowercase(Locale.US)
            .replace('報', '报').replace('緊', '紧')
        return when {
            all.contains("大津波") || all.contains("major") || all.contains("red") -> 4
            all.contains("津波警报") || all.contains("tsunami warning") || all.contains("warning") -> 3
            all.contains("注意报") || all.contains("advisory") || all.contains("黄色") || all.contains("orange") -> 2
            all.contains("津波予报") || all.contains("forecast") || all.contains("信息") || all.contains("information") -> 1
            all.contains("解除") || all.contains(" cleared") || all.contains("なし") -> 0
            else -> 0
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private fun buildInfo(md5: String, infoType: String?): String = buildString {
        if (!infoType.isNullOrBlank()) append(infoType)
        if (md5.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append("md5:")
            append(md5.take(8))
        }
    }

    private fun formatDepth(raw: String): String {
        if (raw.isBlank()) return ""
        val v = raw.toDoubleOrNull() ?: return raw
        return "${v.toInt()}km"
    }

    /**
     * 解析上游时间字符串。
     *  - CAPQHT 给 "2026/12/20 11:27:17.361"（UTC+8，毫秒）
     *  - WHEWS 给 "2026-12-20T12:02:19+08:00" 或 "2026-12-19 12:12:38"（后者按源时区）
     * JMA 系用 UTC+9，其余默认 UTC+8。解析失败返回 null，绝不编造。
     */
    internal fun parseFlexibleTime(raw: String?, source: QuakeSource): Instant? {
        if (raw.isNullOrBlank()) return null
        val zone = if (source.name.startsWith("JMA")) ZoneOffset.ofHours(9) else ZoneOffset.ofHours(8)
        // 1) 带偏移量的 ISO
        runCatching { return Instant.from(DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(raw)) }
        // 2) 带毫秒的点分秒（CAPQHT）
        for (pattern in listOf(
            "yyyy/MM/dd HH:mm:ss.SSS", "yyyy/MM/dd HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
        )) {
            runCatching {
                val ldt = LocalDateTime.parse(raw, DateTimeFormatter.ofPattern(pattern, Locale.US))
                return ldt.atZone(zone).toInstant()
            }
        }
        // 3) WHEWS 的 "+08:00" 变体已由 ISO_OFFSET 覆盖；纯 "HH:mm" 的到达时刻不解析（交给 UI 原样展示）
        return null
    }

    // 容错取值（本文件内私有，避免改动 JsonExt 的可见性）
    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.double(key: String): Double? = string(key)?.toDoubleOrNull()
    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()
    private fun JsonObject.long(key: String): Long? = string(key)?.toLongOrNull()
    private fun JsonObject.bool(key: String): Boolean? = when (string(key)?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
}
