package com.zhenzhi.quakesense.core.common

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 时间解析与格式化。
 *
 * ⚠️ 三个数据源的时区都不一样，混用会显示成错误时间：
 *  - 中国地震台网 CENC      → UTC+8，格式 "2026-11-24 15:45:48"
 *  - 日本气象厅 JMA 列表/速报 → UTC+9，格式 "2026/11/24 15:45"
 *  - JMA 地震详细（jma_earthquake_detail）→ RFC3339 UTC，形如 "2026-11-24T06:45:00Z"
 */
object TimeFormats {

    val CENC_OFFSET: ZoneOffset = ZoneOffset.ofHours(8)
    val JMA_OFFSET: ZoneOffset = ZoneOffset.ofHours(9)

    private val DATE_TIME_SECONDS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val DATE_TIME_MINUTES = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val DATE_ONLY = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    private val DISPLAY_PATTERN = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    private val DISPLAY_PATTERN_FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** 把 "2026/11/24 15:45" 的斜杠统一成横线，避免维护多套 pattern */
    private fun normalize(raw: String): String = raw.trim().replace('/', '-')

    /**
     * 解析中国地震台网时间（UTC+8）。
     * 例："2026-11-24 15:45:48"、"2026/11/24 15:45"
     */
    fun parseCenc(raw: String?): Instant? {
        val s = raw?.takeIf { it.isNotBlank() }?.let(::normalize) ?: return null
        val local = parseLocal(s) ?: return null
        return local.toInstant(CENC_OFFSET)
    }

    /**
     * 解析日本气象厅时间（UTC+9）。
     * 例："2026/11/24 15:45"、"2026/11/24 15:45:12"
     */
    fun parseJma(raw: String?): Instant? {
        val s = raw?.takeIf { it.isNotBlank() }?.let(::normalize) ?: return null
        val local = parseLocal(s) ?: return null
        return local.toInstant(JMA_OFFSET)
    }

    /**
     * 解析 RFC3339 / ISO-8601 UTC 时间。
     * 例："2026-11-24T06:45:00Z"、"2026-11-24T06:45:00+00:00"
     */
    fun parseIso(raw: String?): Instant? {
        val s = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { Instant.parse(s) }
            .recoverCatching { java.time.OffsetDateTime.parse(s).toInstant() }
            .getOrNull()
    }

    private fun parseLocal(normalized: String): LocalDateTime? {
        for (formatter in listOf(DATE_TIME_SECONDS, DATE_TIME_MINUTES, DATE_ONLY)) {
            runCatching { return LocalDateTime.parse(normalized, formatter) }
        }
        return null
    }

    /** "11-24 15:45"（设备本地时区） */
    fun toDisplay(instant: Instant?, zone: ZoneId = ZoneId.systemDefault()): String =
        instant?.atZone(zone)?.format(DISPLAY_PATTERN) ?: "—"

    /** "2026-11-24 15:45:38"（设备本地时区） */
    fun toDisplayFull(instant: Instant?, zone: ZoneId = ZoneId.systemDefault()): String =
        instant?.atZone(zone)?.format(DISPLAY_PATTERN_FULL) ?: "—"

    /**
     * 相对时间："刚刚" / "12 分钟前" / "3 小时前" / "2 天前"；超过 7 天回退成日期。
     */
    fun toRelative(instant: Instant?, now: Instant = Instant.now()): String {
        if (instant == null) return "—"
        val seconds = ChronoUnit.SECONDS.between(instant, now)
        // 未来时间（时钟偏差）也当作刚刚
        if (seconds < 60) return "刚刚"
        val minutes = seconds / 60
        if (minutes < 60) return "$minutes 分钟前"
        val hours = minutes / 60
        if (hours < 24) return "$hours 小时前"
        val days = hours / 24
        if (days <= 7) return "$days 天前"
        return toDisplay(instant)
    }
}
