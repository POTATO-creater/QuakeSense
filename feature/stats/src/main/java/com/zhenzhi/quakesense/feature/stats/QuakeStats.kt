package com.zhenzhi.quakesense.feature.stats

import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import java.time.Instant
import java.time.ZoneOffset

/**
 * 统计数据聚合（纯函数层，无 Android/Compose 依赖，便于单测）。
 *
 * 输入是本地缓存的地震列表（已由 Repository 按启用源过滤），输出可直接渲染的统计结果。
 * 所有"最近 N 天"的判定都基于 [nowMs] 传入，测试时可注入固定时间，结果确定。
 */

/** 震级分桶：<4 / 4-5 / 5-6 / 6-7 / >=7 */
data class MagnitudeBucket(val label: String, val count: Int)

/** 单日频次 */
data class DayCount(val dayLabel: String, val count: Int, val daysAgo: Int)

/** 单一数据源占比 */
data class SourceShare(val source: QuakeSource, val count: Int, val percent: Float)

data class QuakeStats(
    val totalCount: Int,
    val averageMagnitude: Float,
    val maxMagnitude: Float,
    val maxMagnitudePlace: String,
    /** 最近 7 天每日频次，按天数从早到晚（daysAgo 6..0） */
    val dailyCounts: List<DayCount>,
    val magnitudeBuckets: List<MagnitudeBucket>,
    val sourceShares: List<SourceShare>,
    /** 有有效震级的记录数，用于说明 average 的样本量 */
    val magnitudeSampleCount: Int,
) {
    val hasData: Boolean get() = totalCount > 0
}

object QuakeStatsCalculator {

    private val MAG_BUCKETS = listOf(
        "M<4" to { m: Double -> m < 4.0 },
        "M4-5" to { m: Double -> m >= 4.0 && m < 5.0 },
        "M5-6" to { m: Double -> m >= 5.0 && m < 6.0 },
        "M6-7" to { m: Double -> m >= 6.0 && m < 7.0 },
        "M≥7" to { m: Double -> m >= 7.0 },
    )

    /**
     * 计算统计。
     * @param quakes 已过滤的地震列表
     * @param nowMs 当前时间毫秒（UTC），用于"最近 N 天"分桶
     * @param maxDays 统计覆盖天数（默认 7）
     */
    fun compute(quakes: List<Earthquake>, nowMs: Long, maxDays: Int = 7): QuakeStats {
        if (quakes.isEmpty()) {
            return QuakeStats(
                totalCount = 0,
                averageMagnitude = 0f,
                maxMagnitude = 0f,
                maxMagnitudePlace = "",
                dailyCounts = emptyDaily(maxDays),
                magnitudeBuckets = MAG_BUCKETS.map { MagnitudeBucket(it.first, 0) },
                sourceShares = emptyList(),
                magnitudeSampleCount = 0,
            )
        }

        val magnitudes = quakes.mapNotNull { it.magnitudeValue?.takeIf { m -> m > 0 } }
        val avg = if (magnitudes.isNotEmpty()) magnitudes.average().toFloat() else 0f
        val strongest = quakes.filter { it.magnitudeValue != null }
            .maxByOrNull { it.magnitudeValue ?: Double.NEGATIVE_INFINITY }
        val maxMag = strongest?.magnitudeValue ?: 0.0
        val maxPlace = strongest?.place.orEmpty()

        // 每日频次：按发震时刻落在 UTC 自然日分桶，daysAgo = 今天 - 该日
        val nowDayEpoch = epochDay(nowMs)
        val dayCounts = IntArray(maxDays) { 0 }
        quakes.forEach { q ->
            val t = q.originTime?.toEpochMilli() ?: return@forEach
            val ago = (nowDayEpoch - epochDay(t)).toInt()
            if (ago in 0 until maxDays) {
                // dayCounts 下标：maxDays-1-ago（0=最早，maxDays-1=今天）
                dayCounts[maxDays - 1 - ago] += 1
            }
        }
        val daily = (maxDays - 1 downTo 0).map { ago ->
            DayCount(dayLabel(nowDayEpoch - ago), dayCounts[maxDays - 1 - ago], ago)
        }

        // 震级分桶
        val buckets = MAG_BUCKETS.map { (label, predicate) ->
            MagnitudeBucket(label, magnitudes.count(predicate))
        }

        // 来源占比
        val bySource = quakes.groupingBy { it.source }.eachCount()
        val total = quakes.size
        val shares = bySource.entries
            .sortedByDescending { it.value }
            .map { (source, count) ->
                SourceShare(source, count, count * 100f / total)
            }

        return QuakeStats(
            totalCount = total,
            averageMagnitude = avg,
            maxMagnitude = maxMag.toFloat(),
            maxMagnitudePlace = maxPlace,
            dailyCounts = daily,
            magnitudeBuckets = buckets,
            sourceShares = shares,
            magnitudeSampleCount = magnitudes.size,
        )
    }

    private fun emptyDaily(maxDays: Int): List<DayCount> {
        val nowDay = epochDay(System.currentTimeMillis())
        return (maxDays - 1 downTo 0).map { ago ->
            DayCount(dayLabel(nowDay - ago), 0, ago)
        }
    }

    private fun epochDay(timeMs: Long): Long =
        Instant.ofEpochMilli(timeMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

    private fun dayLabel(epochDay: Long): String {
        val date = java.time.LocalDate.ofEpochDay(epochDay)
        return "${date.monthValue}/${date.dayOfMonth}"
    }
}
