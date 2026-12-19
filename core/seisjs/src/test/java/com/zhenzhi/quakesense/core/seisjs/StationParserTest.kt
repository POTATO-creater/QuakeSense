package com.zhenzhi.quakesense.core.seisjs

import com.zhenzhi.quakesense.core.common.IntensityScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 解析器单测。样本来自 2026-12-19 对 wss://seisjs.wolfx.jp/all_seis 的实测抓取，
 * 覆盖：正常测站、控制帧、脏数据、坐标不公开、JMA 震度强弱档。
 */
class StationParserTest {

    /** 实测抓取的一条完整测站数据（含 private=true、坐标 0/0） */
    private val realStation = """
        {
          "type": "aaebc47d-4d0d-41f3-b620-d1621e4ced62",
          "region": "d1621e4ced62",
          "latitude": 0.0,
          "longitude": 0.0,
          "version": 32,
          "PGA": 0.04428519167128336,
          "PGV": 0.0009570821572139433,
          "PGD": 0.0004552719978333294,
          "Max_PGA": 0.04428519167128336,
          "Shindo": "0",
          "Max_Shindo": "0",
          "CalcShindo": -3.0,
          "Max_CalcShindo": -3.0,
          "Intensity": 1.0,
          "Max_Intensity": 1.0,
          "LPGM": 0,
          "Sva30": 0.0019361453410205415,
          "private": true,
          "error_code": [],
          "is_desktop": false,
          "High_Precision": true,
          "update_at": "2026-12-19 10:55:06",
          "create_at": "2026-12-19 11:55:09"
        }
    """.trimIndent()

    @Test
    fun `解析真实测站数据 - 字段口径正确`() {
        val station = StationParser.parse(realStation, receivedAtMs = 1000L)
        assertNotNull(station)
        station!!
        assertEquals("aaebc47d-4d0d-41f3-b620-d1621e4ced62", station.id)
        assertEquals("d1621e4ced62", station.region)
        assertEquals(32, station.version)
        assertEquals(0.04428519167128336, station.pga, 0.0)
        assertEquals("0", station.shindo.raw)
        assertEquals(IntensityScale.JMA, station.shindo.scale)
        // CSIS 烈度 1.0 → 1 度（无感档）
        assertEquals(1, station.intensity.level)
        assertEquals(IntensityScale.CENC, station.intensity.scale)
        assertTrue(station.private)
        assertTrue(station.errorCodes.isEmpty())
        assertEquals("2026-12-19 10:55:06", station.observedAt)
        assertEquals(1000L, station.receivedAtMs)
    }

    @Test
    fun `坐标不公开时不标记可用位置`() {
        val station = StationParser.parse(realStation)!!
        assertFalse(station.hasPublicLocation)
        assertFalse(station.hasFeltShaking) // 震度0 + 烈度1 都属无感
    }

    @Test
    fun `控制帧 heartbeat 与 pong 返回 null`() {
        assertNull(StationParser.parse("""{"type":"heartbeat","ver":15,"id":"abc","timestamp":1797648908297}"""))
        assertNull(StationParser.parse("""{"type":"pong","timestamp":1797648908297}"""))
    }

    @Test
    fun `脏数据与缺字段容错 - 不抛异常`() {
        assertNull(StationParser.parse("not a json"))
        assertNull(StationParser.parse("[]"))
        assertNull(StationParser.parse("""{"region":"无 type 字段"}"""))
        // 缺 PGA 等字段用默认值兜底
        val minimal = StationParser.parse("""{"type":"uuid-1","Shindo":"5弱","Max_Shindo":"6+"}""")
        assertNotNull(minimal)
        minimal!!
        assertEquals(0.0, minimal.pga, 0.0)
        assertEquals("5弱", minimal.shindo.raw)
        assertEquals(5, minimal.shindo.level)
        assertEquals(8, minimal.maxShindo.level) // 6+ → 8
        assertFalse(minimal.hasPublicLocation)
    }

    @Test
    fun `公开坐标的测站标记可用位置`() {
        val json = realStation.replace("\"private\": true", "\"private\": false")
            .replace("\"latitude\": 0.0", "\"latitude\": 35.68")
            .replace("\"longitude\": 0.0", "\"longitude\": 139.69")
        val station = StationParser.parse(json)!!
        assertTrue(station.hasPublicLocation)
    }

    @Test
    fun `error_code 数组解析`() {
        val json = realStation.replace("\"error_code\": []", "\"error_code\": [1, 2, 3]")
        val station = StationParser.parse(json)!!
        assertEquals(listOf(1, 2, 3), station.errorCodes)
    }
}
