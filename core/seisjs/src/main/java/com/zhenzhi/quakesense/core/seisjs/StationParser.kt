package com.zhenzhi.quakesense.core.seisjs

import com.zhenzhi.quakesense.core.common.SeismicIntensity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * SeisJS 测站消息解析器。
 *
 * 与 core:network 的解析器保持同样的"容错取值"哲学：任何字段缺失、为 null、
 * 类型不符，一律返回 null 或默认值，绝不让一条脏消息把 App 打崩。
 *
 * 特别注意：Shindo / Max_Shindo 是**字符串**（"0"、"5弱"、"6+"），Intensity 是
 * **数值**。两套体系分别走 [SeismicIntensity.fromJmaShindo] 与
 * [SeismicIntensity.fromCencIntensity]，不能互相比大小。
 */
object StationParser {

    /** 控制帧类型：heartbeat / pong 不往业务层送 */
    private val CONTROL_TYPES = setOf("heartbeat", "pong")

    /**
     * 解析一条 WebSocket 文本消息。
     * @return 测站观测；控制帧、非对象、缺 type 的消息返回 null。
     */
    fun parse(text: String, receivedAtMs: Long = System.currentTimeMillis()): StationObservation? {
        val root = runCatching { StationJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: return null
        return parse(root, receivedAtMs)
    }

    fun parse(root: JsonObject, receivedAtMs: Long = System.currentTimeMillis()): StationObservation? {
        val type = root.string("type") ?: return null
        if (type in CONTROL_TYPES) return null

        return StationObservation(
            id = type,
            region = root.string("region").orEmpty(),
            latitude = root.double("latitude") ?: 0.0,
            longitude = root.double("longitude") ?: 0.0,
            version = root.int("version"),
            pga = root.double("PGA") ?: 0.0,
            pgv = root.double("PGV") ?: 0.0,
            pgd = root.double("PGD") ?: 0.0,
            shindo = SeismicIntensity.fromJmaShindo(root.string("Shindo")),
            maxShindo = SeismicIntensity.fromJmaShindo(root.string("Max_Shindo")),
            calcShindo = root.double("CalcShindo"),
            // CSIS 烈度在实测里是浮点（如 1.0），先按 double 读再取整数档位
            intensity = SeismicIntensity.fromCencIntensity(root.double("Intensity")?.toInt()?.toString()),
            maxIntensity = SeismicIntensity.fromCencIntensity(root.double("Max_Intensity")?.toInt()?.toString()),
            lpgm = root.int("LPGM"),
            sva30 = root.double("Sva30"),
            errorCodes = root.intList("error_code"),
            private = root.bool("private") ?: false,
            isDesktop = root.bool("is_desktop") ?: false,
            highPrecision = root.bool("High_Precision") ?: false,
            observedAt = root.string("update_at").orEmpty(),
            serverCreatedAt = root.string("create_at").orEmpty(),
            receivedAtMs = receivedAtMs,
        )
    }
}

/** SeisJS 专用 JSON 配置：容忍字段缺失、数字写成字符串、空串当 null。 */
internal val StationJson = kotlinx.serialization.json.Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
}

// ---------------------------------------------------------------------------
// 容错取值扩展（模块内私有，不污染 core:network）
// ---------------------------------------------------------------------------

private fun JsonObject.raw(key: String): JsonElement? = this[key]?.takeIf { it !is JsonNull }

private fun JsonObject.string(key: String): String? {
    val element = raw(key) ?: return null
    val primitive = element as? JsonPrimitive ?: return null
    return primitive.contentOrNull?.takeIf { it.isNotBlank() }
}

private fun JsonObject.double(key: String): Double? =
    string(key)?.trim()?.toDoubleOrNull()

private fun JsonObject.int(key: String): Int? =
    string(key)?.trim()?.toIntOrNull()

private fun JsonObject.bool(key: String): Boolean? = when (string(key)?.trim()?.lowercase()) {
    "true", "1" -> true
    "false", "0" -> false
    else -> null
}

private fun JsonObject.intList(key: String): List<Int> {
    val array = raw(key) as? JsonArray ?: return emptyList()
    return array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
}
