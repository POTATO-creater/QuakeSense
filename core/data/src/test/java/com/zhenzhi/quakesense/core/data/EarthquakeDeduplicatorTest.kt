package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/** 跨源去重器单测。 */
class EarthquakeDeduplicatorTest {

    private fun quake(
        id: String, source: QuakeSource, originMs: Long, mag: Double,
        lat: Double, lon: Double, reviewed: Boolean = false,
    ) = Earthquake(
        id = id, source = source, eventId = id, title = "测试", place = "测试地",
        magnitudeRaw = mag.toString(), magnitudeValue = mag, depthRaw = "10km",
        intensity = SeismicIntensity.Unknown, latitude = lat, longitude = lon,
        originTime = Instant.ofEpochMilli(originMs),
        reportTime = Instant.ofEpochMilli(originMs + 60_000),
        isReviewed = reviewed,
    )

    @Test fun `同一地震不同源被合并`() {
        val t = 1_700_000_000_000L
        val a = quake("usgs:x", QuakeSource.USGS, t, 5.5, 30.0, 100.0)
        val b = quake("gfz:y", QuakeSource.GFZ, t + 30_000, 5.6, 30.05, 100.05)
        val result = EarthquakeDeduplicator.deduplicate(listOf(a, b))
        assertEquals(1, result.kept.size)
        // USGS 权威度高于 GFZ，应被选为代表
        assertEquals("usgs:x", result.kept[0].id)
        assertTrue(result.removedIds.contains("gfz:y"))
    }

    @Test fun `人工确认优先于权威度`() {
        val t = 1_700_000_000_000L
        val auto = quake("usgs:x", QuakeSource.USGS, t, 5.5, 30.0, 100.0, reviewed = false)
        val reviewed = quake("gfz:y", QuakeSource.GFZ, t + 10_000, 5.5, 30.0, 100.0, reviewed = true)
        val result = EarthquakeDeduplicator.deduplicate(listOf(auto, reviewed))
        assertEquals("gfz:y", result.kept[0].id)
    }

    @Test fun `时间相差过大不合并`() {
        val t = 1_700_000_000_000L
        val a = quake("usgs:x", QuakeSource.USGS, t, 5.5, 30.0, 100.0)
        val b = quake("gfz:y", QuakeSource.GFZ, t + 300_000, 5.5, 30.0, 100.0)
        assertTrue(EarthquakeDeduplicator.sameEvent(a, b).not())
        assertEquals(2, EarthquakeDeduplicator.deduplicate(listOf(a, b)).kept.size)
    }

    @Test fun `距离过远不合并`() {
        val t = 1_700_000_000_000L
        val a = quake("usgs:x", QuakeSource.USGS, t, 5.5, 30.0, 100.0)
        val b = quake("gfz:y", QuakeSource.GFZ, t, 5.5, 40.0, 120.0)
        assertTrue(EarthquakeDeduplicator.sameEvent(a, b).not())
    }

    @Test fun `震级差过大不合并`() {
        val t = 1_700_000_000_000L
        val a = quake("usgs:x", QuakeSource.USGS, t, 5.0, 30.0, 100.0)
        val b = quake("gfz:y", QuakeSource.GFZ, t, 6.5, 30.0, 100.0)
        assertTrue(EarthquakeDeduplicator.sameEvent(a, b).not())
    }

    @Test fun `无发震时刻不误合并`() {
        val q1 = quake("a", QuakeSource.USGS, 1_700_000_000_000L, 5.0, 30.0, 100.0)
            .copy(originTime = null)
        val q2 = quake("b", QuakeSource.GFZ, 1_700_000_000_000L, 5.0, 30.0, 100.0)
        assertTrue(EarthquakeDeduplicator.sameEvent(q1, q2).not())
    }

    @Test fun `球面距离计算正确`() {
        // 赤道 1 经度 ≈ 111km
        val d = EarthquakeDeduplicator.distanceKm(0.0, 0.0, 0.0, 1.0)
        assertEquals(111.19, d, 1.0)
    }

    @Test fun `空列表与单条`() {
        assertTrue(EarthquakeDeduplicator.deduplicate(emptyList()).kept.isEmpty())
        val one = quake("a", QuakeSource.USGS, 1L, 5.0, 0.0, 0.0)
        assertEquals(1, EarthquakeDeduplicator.deduplicate(listOf(one)).kept.size)
    }
}
