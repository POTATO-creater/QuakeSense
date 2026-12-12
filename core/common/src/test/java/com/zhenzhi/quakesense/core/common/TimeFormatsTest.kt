package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class TimeFormatsTest {

    @Test
    fun `CENC 时间按 UTC+8 解析`() {
        // 2026-11-24 15:45:48 (UTC+8) == 2026-11-24T07:45:48Z
        val instant = TimeFormats.parseCenc("2026-11-24 15:45:48")
        assertEquals(Instant.parse("2026-11-24T07:45:48Z"), instant)
    }

    @Test
    fun `JMA 时间按 UTC+9 解析`() {
        // 2026/11/24 15:45 (UTC+9) == 2026-11-24T06:45:00Z
        val instant = TimeFormats.parseJma("2026/11/24 15:45")
        assertEquals(Instant.parse("2026-11-24T06:45:00Z"), instant)
    }

    @Test
    fun `同一时刻用两种时区写法解析结果必须一致`() {
        // 这是最容易出错的地方：JMA 15:45(JST) 与 CENC 14:45(CST) 其实是同一时刻
        assertEquals(
            TimeFormats.parseJma("2026/11/24 15:45"),
            TimeFormats.parseCenc("2026-11-24 14:45"),
        )
    }

    @Test
    fun `ISO 时间可解析`() {
        assertEquals(
            Instant.parse("2026-11-24T06:45:00Z"),
            TimeFormats.parseIso("2026-11-24T06:45:00Z"),
        )
        assertEquals(
            Instant.parse("2026-11-24T06:45:00Z"),
            TimeFormats.parseIso("2026-11-24T15:45:00+09:00"),
        )
    }

    @Test
    fun `脏数据返回 null 而不是抛异常`() {
        assertNull(TimeFormats.parseCenc(null))
        assertNull(TimeFormats.parseCenc(""))
        assertNull(TimeFormats.parseJma("不明"))
        assertNull(TimeFormats.parseIso("not-a-date"))
    }

    @Test
    fun `相对时间在边界处正确`() {
        val now = Instant.parse("2026-11-24T12:00:00Z")
        assertEquals("刚刚", TimeFormats.toRelative(now.minusSeconds(30), now))
        assertEquals("5 分钟前", TimeFormats.toRelative(now.minusSeconds(300), now))
        assertEquals("3 小时前", TimeFormats.toRelative(now.minusSeconds(3 * 3600), now))
        assertEquals("2 天前", TimeFormats.toRelative(now.minusSeconds(2 * 86400), now))
        assertEquals("—", TimeFormats.toRelative(null, now))
    }

    @Test
    fun `未来时间不显示负数`() {
        val now = Instant.parse("2026-11-24T12:00:00Z")
        assertEquals("刚刚", TimeFormats.toRelative(now.plusSeconds(120), now))
    }
}
