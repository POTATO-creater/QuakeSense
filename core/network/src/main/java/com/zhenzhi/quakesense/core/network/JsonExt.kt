package com.zhenzhi.quakesense.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 全局 JSON 配置。
 *
 * Wolfx 的响应有几个「不规矩」的地方，必须靠这些开关兜住：
 *  - 字段时有时无          → ignoreUnknownKeys
 *  - 数字偶尔写成字符串    → isLenient
 *  - 某些字段是 "" 而非 null → coerceInputValues
 */
val WolfxJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
}

// ============================================================================
// 容错取值扩展：任何字段缺失、为 null、类型不符，一律返回 null，绝不抛异常。
// 这是"接口返回脏数据也不能让 App 崩"的第一道防线。
// ============================================================================

internal fun JsonObject.raw(key: String): JsonElement? =
    this[key]?.takeIf { it !is JsonNull }

internal fun JsonObject.string(key: String): String? {
    val element = raw(key) ?: return null
    val primitive = element as? JsonPrimitive ?: return null
    return primitive.contentOrNull?.takeIf { it.isNotBlank() }
}

internal fun JsonObject.double(key: String): Double? =
    string(key)?.trim()?.toDoubleOrNull()

internal fun JsonObject.int(key: String): Int? =
    string(key)?.trim()?.toIntOrNull()

internal fun JsonObject.long(key: String): Long? =
    string(key)?.trim()?.toLongOrNull()

internal fun JsonObject.bool(key: String): Boolean? = when (string(key)?.trim()?.lowercase()) {
    "true", "1" -> true
    "false", "0" -> false
    else -> null
}

internal fun JsonObject.obj(key: String): JsonObject? = raw(key) as? JsonObject

internal fun JsonObject.array(key: String): JsonArray? = raw(key) as? JsonArray

internal fun JsonObject.stringList(key: String): List<String> =
    array(key)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
