package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WolfxDtosParserTest {

    private val parser = WolfxDtosParser()

    // ==================================================================
    // 中国地震台网地震列表
    // ==================================================================

    private val cencListJson = """
        {
          "No1": {
            "type": "reviewed",
            "EventID": "20261124154548",
            "ReportTime": "2026-11-24 15:52:10",
            "time": "2026-11-24 15:45:48",
            "location": "四川省雅安市芦山县",
            "placeName": "四川雅安",
            "magnitude": "4.2",
            "depth": "14km",
            "latitude": "30.3",
            "longitude": "103.0",
            "intensity": "5",
            "md5": "aaa"
          },
          "No2": "",
          "No3": {
            "type": "automatic",
            "EventID": "20261124120000",
            "time": "2026-11-24 12:00:00",
            "location": "震源 调查中",
            "magnitude": "不明",
            "depth": "不明",
            "latitude": "",
            "longitude": "",
            "intensity": "不明"
          }
        }
    """.trimIndent()

    @Test
    fun `CENC 列表应跳过空字符串槽位`() {
        val list = parser.parseCencEqList(cencListJson)
        // No2 是空字符串，必须被跳过，否则会得到一条没有 id 的幽灵记录
        assertEquals(2, list.size)
        assertTrue(list.all { it.eventId.isNotBlank() })
    }

    @Test
    fun `CENC 时间按 UTC+8 解析并带来源标记`() {
        val first = parser.parseCencEqList(cencListJson).first()
        assertEquals(Instant.parse("2026-11-24T07:45:48Z"), first.originTime)
        assertEquals(QuakeSource.CENC, first.source)
        assertEquals("cenc:20261124154548", first.id)
        assertEquals(5, first.intensity.level)
        assertTrue(first.isReviewed)
    }

    @Test
    fun `CENC 脏字段不应导致崩溃`() {
        val dirty = parser.parseCencEqList(cencListJson)[1]
        assertEquals("震源 调查中", dirty.place)
        assertFalse(dirty.intensity.isKnown)
        assertNull(dirty.latitude) // 空字符串坐标必须变成 null，不能是 0.0
        assertFalse(dirty.isReviewed)
    }

    @Test
    fun `CENC 整体 JSON 非法时返回空表而不是抛异常`() {
        assertTrue(parser.parseCencEqList("not json at all").isEmpty())
        assertTrue(parser.parseCencEqList("[]").isEmpty())
        assertTrue(parser.parseCencEqList("{}").isEmpty())
    }

    // ==================================================================
    // 日本气象厅紧急地震速报
    // ==================================================================

    private val jmaEewJson = """
        {
          "Title": "緊急地震速報（警報）",
          "CodeType": "通常",
          "Issue": { "Source": "気象庁", "Status": "通常" },
          "EventID": "20261124154500",
          "Serial": 3,
          "AnnouncedTime": "2026/11/24 15:45:20",
          "OriginTime": "2026/11/24 15:45:00",
          "Hypocenter": "千葉県東方沖",
          "Latitude": 35.5,
          "Longitude": 140.9,
          "Magnitude": 5.8,
          "Depth": 30,
          "MaxIntensity": "5弱",
          "WarnArea": [
            { "Chiiki": "千葉県北東部", "Shindo1": "5弱", "Shindo2": "4", "Time": "154530", "Type": "警報" },
            { "Chiiki": "茨城県南部", "Shindo1": "4", "Shindo2": "3", "Time": "154540", "Type": "予報" }
          ],
          "isSea": true,
          "isTraining": false,
          "isWarn": true,
          "isFinal": false,
          "isCancel": false,
          "OriginalText": "緊急地震速報"
        }
    """.trimIndent()

    @Test
    fun `JMA EEW 应解析出各区域预测震度`() {
        val eew = parser.parseJmaEew(jmaEewJson)
        assertNotNull(eew)
        eew!!
        assertEquals(2, eew.areas.size)
        assertEquals("千葉県北東部", eew.areas[0].name)
        assertEquals(5, eew.maxIntensity.level) // 5弱 → level 5
        assertEquals("5弱", eew.maxIntensity.shortLabel)
        assertTrue(eew.isWarning)
        assertTrue(eew.isSea)
        assertEquals(3, eew.serial)
    }

    @Test
    fun `JMA EEW 时间按 UTC+9 解析`() {
        val eew = parser.parseJmaEew(jmaEewJson)!!
        assertEquals(Instant.parse("2026-11-24T06:45:00Z"), eew.originTime)
        assertEquals(Instant.parse("2026-11-24T06:45:20Z"), eew.announceTime)
    }

    @Test
    fun `JMA EEW 训练报必须被标记且不可推送`() {
        val trainingJson = jmaEewJson.replace("\"isTraining\": false", "\"isTraining\": true")
        val eew = parser.parseJmaEew(trainingJson)!!
        assertTrue(eew.isTraining)
        assertFalse("训练报绝不能推送给用户", eew.shouldNotify)
    }

    @Test
    fun `JMA EEW 取消报不可推送`() {
        val cancelJson = jmaEewJson.replace("\"isCancel\": false", "\"isCancel\": true")
        assertFalse(parser.parseJmaEew(cancelJson)!!.shouldNotify)
    }

    @Test
    fun `JMA EEW 深度为 0 应视为未知`() {
        val unknownDepth = jmaEewJson.replace("\"Depth\": 30", "\"Depth\": 0")
        assertNull(parser.parseJmaEew(unknownDepth)!!.depth)
    }

    @Test
    fun `JMA EEW WarnArea 被序列化成字符串时也要能解析`() {
        val stringified = """
            {
              "EventID": "X1",
              "Hypocenter": "テスト",
              "MaxIntensity": "4",
              "WarnArea": "[{\"Chiiki\":\"区域A\",\"Shindo1\":\"4\",\"Shindo2\":\"3\",\"Time\":\"120000\",\"Type\":\"予報\"}]",
              "isWarn": false
            }
        """.trimIndent()
        val eew = parser.parseJmaEew(stringified)!!
        assertEquals(1, eew.areas.size)
        assertEquals("区域A", eew.areas[0].name)
    }

    // ==================================================================
    // 中国地震预警
    // ==================================================================

    private val cencEewJson = """
        {
          "ID": 12345,
          "EventID": "20261124154548",
          "ReportTime": "2026-11-24 15:45:20",
          "ReportNum": 2,
          "OriginTime": "2026-11-24 15:45:00",
          "HypoCenter": "四川省雅安市芦山县",
          "Latitude": 30.3,
          "Longitude": 103.0,
          "Magnitude": 4.2,
          "Magunitude": 4.2,
          "Depth": 14,
          "MaxIntensity": 5
        }
    """.trimIndent()

    @Test
    fun `中国预警应读取 Magnitude 并忽略废弃拼写`() {
        val eew = parser.parseChinaEew(cencEewJson, QuakeSource.CENC)!!
        assertEquals(4.2, eew.magnitude!!, 0.001)
        assertEquals(5, eew.maxIntensity.level)
        assertEquals(2, eew.serial)
        assertEquals(14.0, eew.depth!!, 0.001)
        assertTrue(eew.shouldNotify)
    }

    @Test
    fun `中国预警 Depth 为 null 时不崩`() {
        val json = cencEewJson.replace("\"Depth\": 14", "\"Depth\": null")
        assertNull(parser.parseChinaEew(json, QuakeSource.SC)!!.depth)
    }

    @Test
    fun `空 EventID 视为无预警`() {
        val empty = """{"EventID":"","HypoCenter":""}"""
        assertNull(parser.parseChinaEew(empty, QuakeSource.CENC))
    }

    // ==================================================================
    // 津波 / 特别情报
    // ==================================================================

    @Test
    fun `津波情报应解析出警报区域`() {
        val json = """
            {
              "status": "active",
              "reason": "津波警報発表",
              "report": { "id": "V1", "time": "2026-11-24T07:00:00Z" },
              "areas": [
                { "name": "宮城県", "level": "warning", "maxWave": { "height": 3.0 }, "firstWave": { "time": "2026-11-24T07:20:00Z" } },
                { "name": "千葉県", "level": "none" }
              ],
              "text": "津波警報"
            }
        """.trimIndent()
        val tsunami = parser.parseTsunami(json)
        assertTrue(tsunami.isActive)
        assertEquals(2, tsunami.areas.size)
        assertEquals(1, tsunami.alarmingAreas.size)
        assertEquals("津波警报", tsunami.alarmingAreas[0].levelLabel)
        assertEquals(3.0, tsunami.alarmingAreas[0].maxWaveHeight!!, 0.001)
        assertEquals(Instant.parse("2026-11-24T07:00:00Z"), tsunami.updatedAt)
    }

    @Test
    fun `津波空数据返回 None 状态`() {
        assertEquals(TsunamiStatus.None.status, parser.parseTsunami("{}").status)
        assertFalse(parser.parseTsunami("{}").isActive)
    }

    @Test
    fun `特别情报应解析出报告列表`() {
        val json = """
            {
              "reports": [
                { "id": "A1", "product": "VYSE50", "time": "2026-11-24T06:00:00Z", "status": "issued",
                  "kind": "临时情报", "label": "南海トラフ地震临时情报", "title": "調査中", "text": "本文" }
              ]
            }
        """.trimIndent()
        val reports = parser.parseSpecialEq(json)
        assertEquals(1, reports.size)
        assertEquals("VYSE50", reports[0].product)
        assertFalse(reports[0].isCancelled)
    }

    // ==================================================================
    // 定位（geoip.php）与标准时间（ntp.json）
    // ==================================================================

    @Test
    fun `geoip 应解析出城市与经纬度`() {
        val json = """
            {"ip":"1.2.3.4","country_code":"CN","country_name_zh":"中国",
             "province_name_zh":"江苏","city_zh":"南京","latitude":32.0589,"longitude":118.7738}
        """.trimIndent()
        val loc = parser.parseGeoip(json)!!
        assertTrue(loc.hasCoordinate)
        assertEquals("江苏南京", loc.displayName)
        assertEquals(32.0589, loc.latitude!!, 0.0001)
        assertEquals(118.7738, loc.longitude!!, 0.0001)
    }

    @Test
    fun `geoip 经纬度为 null 时不应崩溃`() {
        val json = """{"ip":"8.8.8.8","country_name_zh":"美国","latitude":null,"longitude":null}"""
        val loc = parser.parseGeoip(json)!!
        assertFalse(loc.hasCoordinate)
        assertEquals("美国", loc.displayName)
    }

    @Test
    fun `ntp 应解析出毫秒时间戳与两地时间`() {
        val json = """
            {"JST":{"str":"2026-12-19 10:38:20","int":20261219103820},
             "CST":{"str":"2026-12-19 09:38:20","int":20261219093820},
             "timestamp":1797644300558}
        """.trimIndent()
        val t = parser.parseNtp(json)!!
        assertEquals(1797644300558L, t.timestampMs)
        assertEquals("2026-12-19 09:38:20", t.cstText)
        assertEquals("2026-12-19 10:38:20", t.jstText)
    }

    @Test
    fun `ntp 缺时间戳返回 null`() {
        assertNull(parser.parseNtp("{}"))
    }

    // ==================================================================
    // 地方 EEW → 列表条目
    // ==================================================================

    @Test
    fun `地方预警可转成带 eew 前缀的地震条目并过滤训练报`() {
        val json = """
            {"EventID":"SC202612190930","ReportTime":"2026-12-19 09:30:00",
             "OriginTime":"2026-12-19 09:29:00","HypoCenter":"四川省宜宾市",
             "Latitude":28.5,"Longitude":104.6,"Magnitude":5.1,"Depth":10.0,"MaxIntensity":6}
        """.trimIndent()
        val eew = parser.parseChinaEew(json, QuakeSource.SC)!!
        assertTrue(eew.shouldNotify)
        val quake = eew.toEarthquake()
        assertTrue(quake.id.startsWith("eew:SC:"))
        assertEquals(QuakeSource.SC, quake.source)
        assertEquals(5.1, quake.magnitudeValue!!, 0.001)
        assertEquals("四川省宜宾市", quake.place)
        assertTrue(quake.hasLocation)

        // 训练报不应进入列表
        val training = parser.parseChinaEew(
            json.replace("\"MaxIntensity\":6", "\"MaxIntensity\":6,\"isTraining\":true"),
            QuakeSource.SC,
        )!!
        assertFalse(training.shouldNotify)
    }
}
