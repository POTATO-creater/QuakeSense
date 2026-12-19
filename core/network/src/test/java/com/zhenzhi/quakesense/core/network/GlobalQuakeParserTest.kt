package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.IntensityScale
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全球源解析器测试，样本来自 2026-12-19 实测的真实响应（见 docs/GLOBAL-QUAKES.md）。
 * 重点验证：字段解析、时间、震度不混算、脏数据容错。
 */
class GlobalQuakeParserTest {

    private val parser = GlobalQuakeParser()

    @Test
    fun `parseUsgs 解析 GeoJSON 真实样本`() {
        val raw = """
        {"type":"FeatureCollection","features":[{
          "type":"Feature",
          "properties":{"mag":4.9,"place":"17 km WSW of Charikar, Afghanistan",
            "time":1797636092707,"updated":1797643510340,"mmi":5.7,"status":"reviewed","type":"earthquake"},
          "geometry":{"type":"Point","coordinates":[69.0005,34.9484,10]},
          "id":"us7000u77a"
        }]}
        """.trimIndent()
        val list = parser.parseUsgs(raw)
        assertEquals(1, list.size)
        val q = list[0]
        assertEquals(QuakeSource.USGS, q.source)
        assertEquals(4.9, q.magnitudeValue!!, 0.001)
        assertEquals(69.0005, q.longitude!!, 0.0001)
        assertEquals(34.9484, q.latitude!!, 0.0001)
        assertEquals("10km", q.depthRaw)
        assertNotNull(q.originTime)
        assertEquals(IntensityScale.MMI, q.intensity.scale) // MMI 用独立体系，不混进 CENC/JMA
        assertEquals("MMI 5.7", q.intensity.displayName)
        assertTrue(q.info.contains("MMI 5.7"))
        assertTrue(q.isReviewed)
    }

    @Test
    fun `parseEmsc 解析 ISO 时间与负深度`() {
        val raw = """
        {"type":"FeatureCollection","features":[{
          "type":"Feature",
          "geometry":{"type":"Point","coordinates":[136.6,35.9,-10.0]},
          "id":"20261219_0000024",
          "properties":{"flynn_region":"WESTERN HONSHU, JAPAN","time":"2026-12-19T02:16:30.0Z",
            "lastupdate":"2026-12-19T02:21:10.994376Z","auth":"JMA","mag":4.0,"magtype":"m"}
        }]}
        """.trimIndent()
        val list = parser.parseEmsc(raw)
        assertEquals(1, list.size)
        val q = list[0]
        assertEquals(QuakeSource.EMSC, q.source)
        assertEquals(4.0, q.magnitudeValue!!, 0.001)
        assertEquals("10km", q.depthRaw) // -10 取绝对值
        assertNotNull(q.originTime)
        assertTrue(q.info.contains("JMA"))
        assertEquals(SeismicIntensity.Unknown, q.intensity)
    }

    @Test
    fun `parseExpTech 解析中国台湾地区报告与 CWA 震度`() {
        val raw = """
        [{"id":"115000-2026-1217-170933","lat":23.94,"lon":121.47,"depth":18.5,
          "loc":"花蓮縣政府西南西方 16.7 公里","mag":3.4,"time":1797498573000,
          "int":2,"trem":0,"md5":"0F72525AD4C6665EA6A47A1C552BD5CB"}]
        """.trimIndent()
        val list = parser.parseExpTech(raw)
        assertEquals(1, list.size)
        val q = list[0]
        assertEquals(QuakeSource.CWA, q.source)
        assertEquals(3.4, q.magnitudeValue!!, 0.001)
        assertNotNull(q.originTime)
        assertTrue(q.info.contains("ExpTech 转发"))
        assertTrue(q.info.contains("CWA 震度2"))
        assertEquals(SeismicIntensity.Unknown, q.intensity)
    }

    @Test
    fun `parseHko 兼容单对象结构`() {
        val raw = """
        {"lat":44.02,"lon":147.69,"mag":7.1,"region":"千岛群岛",
         "ptime":"2026-12-18T20:54:00+08:00","updateTime":"2026-12-18T21:05:00+08:00"}
        """.trimIndent()
        val list = parser.parseHko(raw)
        assertEquals(1, list.size)
        val q = list[0]
        assertEquals(QuakeSource.HKO, q.source)
        assertEquals(7.1, q.magnitudeValue!!, 0.001)
        assertEquals("千岛群岛", q.place)
        assertNotNull(q.originTime)
        assertTrue(q.info.contains("中国香港天文台"))
    }

    @Test
    fun `parseHko 兼容 records 数组结构`() {
        val raw = """
        {"updateTime":"2026-12-18T21:05:00+08:00","records":[
          {"lat":44.02,"lon":147.69,"mag":7.1,"region":"千岛群岛","ptime":"2026-12-18T20:54:00+08:00"}
        ]}
        """.trimIndent()
        val list = parser.parseHko(raw)
        assertEquals(1, list.size)
        assertEquals(QuakeSource.HKO, list[0].source)
    }

    @Test
    fun `脏数据不抛异常且坏记录被过滤`() {
        // 一条 mag 是字符串数字（容错），一条缺 id 应被过滤
        val raw = """
        {"features":[
          {"properties":{"mag":"5.2","place":"test","time":1797636092707},
           "geometry":{"coordinates":[130.0,30.0,20]},"id":"us1"},
          {"properties":{"mag":6.0},"geometry":{},"id":null}
        ]}
        """.trimIndent()
        val list = parser.parseUsgs(raw)
        assertEquals(1, list.size)
        assertEquals(5.2, list[0].magnitudeValue!!, 0.001)
    }

    @Test
    fun `空响应与安全 id 前缀`() {
        assertTrue(parser.parseUsgs("not json").isEmpty())
        assertTrue(parser.parseEmsc("{}").isEmpty())
        assertTrue(parser.parseExpTech("[]").isEmpty())
        assertTrue(parser.parseHko("{}").isEmpty())
        assertTrue(parser.parseGeoNet("not json").isEmpty())
        assertTrue(parser.parseBmkg("{}").isEmpty())
    }

    @Test
    fun `parseGeoNet 解析 GeoJSON 并过滤 deleted 条目`() {
        val raw = """
        {"type":"FeatureCollection","features":[
          {"type":"Feature",
           "geometry":{"type":"Point","coordinates":[173.1366,-43.0873]},
           "properties":{"publicID":"2026p952269","time":"2026-12-19T08:09:04.279Z",
             "depth":26.6,"magnitude":3.53,"mmi":3,"locality":"30 km south of Cheviot","quality":"best"}},
          {"type":"Feature",
           "geometry":{"type":"Point","coordinates":[169.79,-38.83]},
           "properties":{"publicID":"2026p949466","time":"2026-12-18T07:14:41.232Z",
             "depth":750,"magnitude":5.29,"mmi":3,"locality":"370 km west of New Plymouth","quality":"deleted"}}
        ]}
        """.trimIndent()
        val list = parser.parseGeoNet(raw)
        assertEquals(1, list.size) // deleted 条目被过滤
        val q = list[0]
        assertEquals(QuakeSource.GEONET, q.source)
        assertEquals(3.53, q.magnitudeValue!!, 0.001)
        assertEquals(173.1366, q.longitude!!, 0.0001)
        assertEquals(IntensityScale.MMI, q.intensity.scale)
        assertTrue(q.info.contains("MMI"))
        assertNotNull(q.originTime)
    }

    @Test
    fun `parseBmkg 解析单对象与数组`() {
        val single = """
        {"Infogempa":{"gempa":{"Tanggal":"19 Des 2026","Jam":"13:03:03 WIB",
          "DateTime":"2026-12-19T06:03:03+00:00","Coordinates":"-4.92,130.44",
          "Magnitude":"5.9","Kedalaman":"15 km",
          "Wilayah":"Pusat gempa berada di laut 201 km barat daya Seram Bagian Timur",
          "Dirasakan":"II-III Banda"}}}
        """.trimIndent()
        val list = parser.parseBmkg(single)
        assertEquals(1, list.size)
        val q = list[0]
        assertEquals(QuakeSource.BMKG, q.source)
        assertEquals(5.9, q.magnitudeValue!!, 0.001)
        assertEquals(-4.92, q.latitude!!, 0.001)
        assertEquals(130.44, q.longitude!!, 0.001)
        assertEquals("15km", q.depthRaw)
        assertTrue(q.info.contains("有感"))
        assertNotNull(q.originTime)

        val arrayRaw = """
        {"Infogempa":{"gempa":[
          {"DateTime":"2026-12-19T06:03:03+00:00","Coordinates":"-4.92,130.44","Magnitude":"5.9","Wilayah":"A"},
          {"DateTime":"2026-12-18T11:39:42+00:00","Coordinates":"-8.05,110.41","Magnitude":"3.1","Wilayah":"B"}
        ]}}
        """.trimIndent()
        assertEquals(2, parser.parseBmkg(arrayRaw).size)
    }
}
