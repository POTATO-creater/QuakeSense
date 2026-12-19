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
}
