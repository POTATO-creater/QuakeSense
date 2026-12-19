package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 关注区域模型单测：序列化往返、距离计算、最近点。 */
class WatchAreaTest {

    @Test
    fun `序列化往返`() {
        val area = WatchArea("北京", 39.9042, 116.4074)
        val parsed = parseWatchArea(area.serialize())
        assertNotNull(parsed)
        assertEquals("北京", parsed!!.name)
        assertEquals(39.9042, parsed.latitude, 0.0001)
        assertEquals(116.4074, parsed.longitude, 0.0001)
    }

    @Test
    fun `非法序列化返回null`() {
        assertNull(parseWatchArea("bad"))
        assertNull(parseWatchArea("x|abc|123"))
        assertNull(parseWatchArea("|39.0|116.0"))
        assertNull(parseWatchArea("x|39.0|116.0|extra"))
    }

    @Test
    fun `集合解析过滤非法项`() {
        val parsed = parseWatchAreas(setOf("北京|39.9|116.4", "bad", "上海|31.2|121.5"))
        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.name == "北京" })
    }

    @Test
    fun `距离计算：北京到上海约1060公里`() {
        val d = distanceKm(39.9042, 116.4074, 31.2304, 121.4737)
        assertNotNull(d)
        assertTrue(d!! in 1000.0..1200.0)
    }

    @Test
    fun `坐标缺失距离返回null`() {
        assertNull(distanceKm(null, null, 31.2, 121.5))
    }

    @Test
    fun `最近关注点距离`() {
        val areas = setOf(WatchArea("北京", 39.9, 116.4), WatchArea("上海", 31.2, 121.5))
        // 震中靠近上海
        val d = nearestWatchDistanceKm(31.3, 121.6, areas)
        assertNotNull(d)
        assertTrue(d!! < 50.0)
    }
}
