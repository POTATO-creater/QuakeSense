package com.zhenzhi.quakesense.core.network

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * USGS「时光机」查询 URL 构造测试（v0.1.0）。
 *
 * 验证：时间窗为 30 天、服务端按时间倒序截断 50 条、只查 M4.5+，
 * 避免整日 feed 全量返回后再在客户端截断带来的解析开销。
 */
class UsgsQueryUrlTest {

    @Test
    fun `usgsQueryUrl 构造近30天限50条查询`() {
        val now = Instant.parse("2026-12-19T08:55:23Z")
        val url = GlobalQuakeApi.usgsQueryUrl(now)

        assertTrue(url.startsWith("https://earthquake.usgs.gov/fdsnws/event/1/query?"))
        assertTrue(url.contains("format=geojson"))
        assertTrue(url.contains("starttime=2026-11-19T08:55:23"))
        assertTrue(url.contains("endtime=2026-12-19T08:55:23"))
        assertTrue(url.contains("orderby=time"))
        assertTrue(url.contains("limit=50"))
        assertTrue(url.contains("minmagnitude=4.5"))
    }

    @Test
    fun `historyQueryUrl 按用户时间窗与震级构造`() {
        val start = Instant.parse("2026-11-01T00:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T00:00:00Z").toEpochMilli()
        val url = GlobalQuakeApi.historyQueryUrl(start, end, minMagnitude = 5.0, limit = 100)

        assertTrue(url.startsWith("https://earthquake.usgs.gov/fdsnws/event/1/query?"))
        assertTrue(url.contains("starttime=2026-11-01T00:00:00"))
        assertTrue(url.contains("endtime=2026-12-19T00:00:00"))
        assertTrue(url.contains("orderby=time"))
        assertTrue(url.contains("limit=100"))
        assertTrue(url.contains("minmagnitude=5.0"))
    }

    @Test
    fun `historyQueryUrl 对非法参数做钳制`() {
        val start = Instant.parse("2026-12-01T00:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-19T00:00:00Z").toEpochMilli()
        // 震级超范围钳到 0.0~9.9，limit 钳到 1~20000
        val urlLow = GlobalQuakeApi.historyQueryUrl(start, end, -3.0, 0)
        assertTrue(urlLow.contains("minmagnitude=0.0"))
        assertTrue(urlLow.contains("limit=1"))
        val urlHigh = GlobalQuakeApi.historyQueryUrl(start, end, 99.0, 999999)
        assertTrue(urlHigh.contains("minmagnitude=9.9"))
        assertTrue(urlHigh.contains("limit=20000"))
    }
}
