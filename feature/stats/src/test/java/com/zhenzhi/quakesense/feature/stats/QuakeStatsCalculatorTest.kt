package com.zhenzhi.quakesense.feature.stats

import com.zhenzhi.quakesense.core.common.IntensityScale
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 统计聚合纯函数单测 —— 固定 nowMs，结果确定。 */
class QuakeStatsCalculatorTest {

    private val nowMs = Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()

    private fun quake(
        id: String,
        magnitude: Double?,
        source: QuakeSource = QuakeSource.CENC,
        timeMs: Long = nowMs,
        place: String = "测试地点",
    ) = Earthquake(
        id = id,
        source = source,
        eventId = id,
        title = "地震",
        place = place,
        magnitudeRaw = magnitude?.toString().orEmpty(),
        magnitudeValue = magnitude,
        depthRaw = "",
        intensity = SeismicIntensity("", 0, IntensityScale.UNKNOWN),
        latitude = null,
        longitude = null,
        originTime = Instant.ofEpochMilli(timeMs),
        reportTime = Instant.ofEpochMilli(timeMs),
        info = "",
    )

    @Test
    fun `空列表返回零统计`() {
        val s = QuakeStatsCalculator.compute(emptyList(), nowMs)
        assertEquals(0, s.totalCount)
        assertEquals(0f, s.averageMagnitude, 0.001f)
        assertEquals(false, s.hasData)
        assertEquals(7, s.dailyCounts.size)
    }

    @Test
    fun `平均与最大震级正确`() {
        val list = listOf(
            quake("1", 4.0, place = "A"),
            quake("2", 6.0, place = "B"),
            quake("3", 5.0, place = "C"),
        )
        val s = QuakeStatsCalculator.compute(list, nowMs)
        assertEquals(3, s.totalCount)
        assertEquals(5.0f, s.averageMagnitude, 0.001f)
        assertEquals(6.0f, s.maxMagnitude, 0.001f)
        assertEquals("B", s.maxMagnitudePlace)
        assertEquals(3, s.magnitudeSampleCount)
    }

    @Test
    fun `无震级记录不参与平均`() {
        val list = listOf(quake("1", 4.0), quake("2", null))
        val s = QuakeStatsCalculator.compute(list, nowMs)
        assertEquals(2, s.totalCount)
        assertEquals(4.0f, s.averageMagnitude, 0.001f)
        assertEquals(1, s.magnitudeSampleCount)
    }

    @Test
    fun `震级分桶正确`() {
        val list = listOf(
            quake("1", 3.5), // M<4
            quake("2", 4.5), // M4-5
            quake("3", 5.5), // M5-6
            quake("4", 6.5), // M6-7
            quake("5", 7.2), // M>=7
        )
        val s = QuakeStatsCalculator.compute(list, nowMs)
        val counts = s.magnitudeBuckets.associate { it.label to it.count }
        assertEquals(1, counts["M<4"])
        assertEquals(1, counts["M4-5"])
        assertEquals(1, counts["M5-6"])
        assertEquals(1, counts["M6-7"])
        assertEquals(1, counts["M≥7"])
    }

    @Test
    fun `近7天频次按天分桶且今天在最后`() {
        val dayMs = 24L * 60 * 60 * 1000
        val list = listOf(
            quake("today1", 5.0, timeMs = nowMs),
            quake("today2", 4.0, timeMs = nowMs),
            quake("yesterday", 4.0, timeMs = nowMs - dayMs),
            quake("old", 4.0, timeMs = nowMs - 30 * dayMs), // 超出 7 天，不计入
        )
        val s = QuakeStatsCalculator.compute(list, nowMs)
        assertEquals(2, s.dailyCounts.last().count) // daysAgo=0 今天
        assertEquals(1, s.dailyCounts[s.dailyCounts.size - 2].count) // 昨天
        assertEquals(0, s.dailyCounts.first().count) // 6 天前
        assertEquals(4, s.totalCount) // 总数仍含超范围的
    }

    @Test
    fun `来源占比按数量降序且百分比合计约100`() {
        val list = listOf(
            quake("1", 5.0, QuakeSource.CENC),
            quake("2", 5.0, QuakeSource.CENC),
            quake("3", 5.0, QuakeSource.JMA),
        )
        val s = QuakeStatsCalculator.compute(list, nowMs)
        assertEquals(QuakeSource.CENC, s.sourceShares.first().source)
        assertEquals(2, s.sourceShares.first().count)
        val sum = s.sourceShares.fold(0.0) { acc, share -> acc + share.percent.toDouble() }
        assertEquals(100.0, sum, 0.01)
    }
}
