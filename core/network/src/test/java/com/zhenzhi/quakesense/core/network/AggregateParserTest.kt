package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.SourceCategory
import org.junit.Assert.*
import org.junit.Test

/** 聚合解析器单测：全部使用从两个 API 实测抓取的真实帧，防止解析逻辑想当然。 */
class AggregateParserTest {

    private val parser = AggregateParser()
    private val allEnabled = QuakeSource.entries.toSet()

    private val capUsgs = """{"type": "usgs", "Data": {"OriginTime": 1797739339316, "AnnouncedTime": 1797739430915, "Recvtime": 1797739430916, "originTime": "2026/12/20 12:02:19.316", "announcedTime": "2026/12/20 12:03:50.915", "recvtime": "2026/12/20 12:03:50.916", "location": "106 km SSE of Perryville, Alaska", "latitude": 54.983, "longitude": -158.711, "magnitude": 2.6, "id": "aka2026zchutl", "depth": 5.0, "mmi": null, "infoTypeName": "Automatic"}, "md5": "52301f0260d004b423f075f0a56a2511"}"""
    private val capCenc = """{"type": "cenc", "Data": {"OriginTime": 1797716160000, "AnnouncedTime": 1797717870000, "Recvtime": 1797717871371, "originTime": "2026/12/20 05:36:00.000", "announcedTime": "2026/12/20 06:04:30.000", "recvtime": "2026/12/20 06:04:31.371", "location": "土耳其", "latitude": 38.95, "longitude": 43.75, "magnitude": "5.5", "type": "reviewed", "depth": "10", "intensity": "0", "id": "CC.20261220060430.789"}, "md5": "843c05d99c42ffd09ebcc163f9195c2b"}"""
    private val capJmaReport = """{"type": "jma_report", "Data": {"OriginTime": 1797715800000, "AnnouncedTime": 1797716040000, "Recvtime": 1797716095737, "originTime": "2026/12/20 06:30:00", "announcedTime": "2026/12/20 06:34:00", "recvtime": "2026/12/20 05:34:55.737", "location": "熊本県天草?芦北地方", "latitude": 32.5, "longitude": 130.5, "magnitude": 2.4, "id": "jma-report-20261220063028-1", "event_id": "20261220063028", "serial": "1", "title": "震源・震度情報", "headline": "２０日０６時３０分ころ、地震がありました。", "info_type": "発表", "info_kind": "地震情報", "report_time": "2026/12/20 06:34:00", "report_time_ts": 1797716040.0, "origin_ts": 1797715800.0, "target_time": "2026/12/20 06:34:00", "arrival_time": "2026/12/20 06:30:00", "magnitude_text": "Ｍ２．４", "max_intensity": "1", "intensity": [{"name": "熊本県", "code": "43", "max_int": "1", "areas": [{"name": "熊本県熊本", "code": "741", "max_int": "1", "cities": [{"name": "八代市", "code": "4320200", "int": "1", "stations": [{"name": "八代市平山新町", "code": "4320200", "int": "1"}]}]}]}], "comments": "この地震による津波の心配はありません。", "hypocenter": {"name": "熊本県天草?芦北地方", "code": "743", "lat": 32.5, "lon": 130.5, "depth_km": 0.0, "coordinate": "+32.5+130.5+0/"}, "control": {"status": "通常", "title": "震源・震度に関する情報", "date_time": "2026/12/20 06:34:33", "editorial_office": "大阪管区気象台", "publishing_office": "気象庁"}, "training": false, "json_url": "1797716074720_20261220063028_VXSE53_1.json"}, "md5": "ce808ea16b558cfba592fa7750edd789"}"""
    private val capCea = """{"type": "cea", "Data": {"OriginTime": 1797360850000, "AnnouncedTime": 1797360856385, "Recvtime": 1797360856385, "originTime": "2026/12/16 02:54:10.000", "announcedTime": "2026/12/16 02:54:16.385", "recvtime": "2026/12/16 02:54:16.385", "location": "新疆克孜勒苏州乌恰县", "latitude": 39.673, "longitude": 74.084, "magnitude": "4.0", "event_id": "cenc_202612160254", "depth": 5.0, "max_intensity": 5.1, "serial": 1, "is_cancel": false}, "md5": "4405b98d26b609be32125f434ffd01a6"}"""
    private val capJmaEew = """{"type": "jma_eew", "Data": {"OriginTime": 1797649958000, "AnnouncedTime": 1797649967000, "Recvtime": 1797649967444, "originTime": "2026/12/19 12:12:38", "announcedTime": "2026/12/19 12:12:47", "recvtime": "2026/12/19 11:12:47.444", "location": "駿河湾", "latitude": 34.7, "longitude": 138.4, "magnitude": "3.7", "id": "20261219121242", "serial": "1", "title": "緊急地震速報（地震動予報）", "status": "通常", "info_type": "発表", "depth": "20", "max_intensity": "2", "max_lg_int": "0", "accuracy": {"Epicenter": "IPF 法 (5 点以上)", "Depth": "IPF 法 (5 点以上)", "Magnitude": "全点全相"}, "warn_area": [], "is_sea": "true", "is_assumption": "false", "is_warn": "false", "is_final": "false", "is_cancel": "false"}, "md5": "d0e235f9205381035b5e43f62ed8ea2f"}"""
    private val capJmaTsunami = """{"type": "jma_tsunami", "Data": {"OriginTime": 1797645600000, "AnnouncedTime": 1797645600000, "Recvtime": 1797645620912, "originTime": "2026/12/19 10:00:00.000", "announcedTime": "2026/12/19 10:00:00.000", "recvtime": "2026/12/19 10:00:20.912", "location": "", "latitude": null, "longitude": null, "magnitude": null, "id": "jma-tsunami-20261218215508", "event_id": "20261218215508", "serial": 1, "time": "2026/12/19 11:00:00", "time_ts": 1797645600.0, "register": "2026/12/19 11:00:00", "cancelled": true, "expires_at": null, "is_training": false, "level": 0, "level_name": "无", "area_count": 0, "areas": [], "hypocenter": null}, "md5": "132cf0f6cd9272d6d40225fde4ed3248"}"""
    private val capNoaaTsunami = """{"type": "noaa_tsunami", "Data": {"OriginTime": 1797632892000, "AnnouncedTime": 1797633752000, "Recvtime": 1797739450928, "originTime": "2026/12/19 06:28:12.000", "announcedTime": "2026/12/19 06:42:32.000", "recvtime": "2026/12/20 12:04:10.928", "location": "ABOUT 16 MILES EAST OF GUGUAN", "latitude": 17.34, "longitude": 146.1, "magnitude": 5.6, "id": "PHEB-1-26352050", "source": "NOAA", "center": "PTWC", "center_info": {"code": "PTWC", "wmo_center_id": "PHEB", "name_zh": "太平洋海啸预警中心", "name_en": "Pacific Tsunami Warning Center", "issuer_zh": "美国国家气象局 太平洋海啸预警中心（夏威夷檀香山）", "issuer_en": "NWS Pacific Tsunami Warning Center, Honolulu HI", "org": "NOAA / NWS", "country": "US", "country_zh": "美国", "timezone": "Pacific/Honolulu", "kind_zh": "区域海啸预警中心（RTWC）", "web": "https://www.tsunami.gov/", "cap_url": "https://www.tsunami.gov/events/xml/PHEBCAP.xml", "tex_url": "https://www.tsunami.gov/events/xml/PHEBTEX.xml"}, "awips": "WEGM42", "wmo_id": "WEGM42", "awips_id": "TIBGUM", "product": {"wmo_id": "WEGM42", "awips_id": "TIBGUM", "region_zh": "关岛、北马里亚纳群岛", "region_en": "Guam, CNMI", "kind_zh": "信息说明", "kind_en": "Tsunami Information Statements", "lang": "en", "title_zh": "关岛和北马里亚纳群岛海啸信息说明"}, "title": "关岛和北马里亚纳群岛海啸信息说明", "region": "关岛、北马里亚纳群岛", "region_zh": "关岛、北马里亚纳群岛", "region_en": "Guam, CNMI", "revision": 1, "invalidated_ts": "2026-12-18T23:42:32Z", "invalidated_at": 1797637352.0, "segments": [{"event": "Tsunami Information", "category": "Information", "level": 1, "awips": "WEGM42", "areas": ["ABOUT 16 MILES EAST OF GUGUAN"], "expires": "2026-12-18T23:42:32-00:00", "expires_ts": 1797637352.0, "severity": "Minor", "urgency": "Unknown", "certainty": "Unlikely", "headline": null, "responseType": ["None"], "height": null}], "tsunami_height": null, "geometry": {"mode": "coastline", "coastlines": [], "polygons": [], "sites": []}, "arrival": null, "depth": "115 kilometers", "depth_km": 115.0, "tex": {"event_id": "26352050", "wmo_id": "WEGM42", "awips": "TIBGUM", "bulletin_number": "1", "bulletin_name": "TSUNAMI INFORMATION STATEMENT NUMBER   1", "issuing_center": "NWS PACIFIC TSUNAMI WARNING CENTER HONOLULU HI", "issue_time": "2026-12-18T22:42:32Z", "issue_time_string": "842 AM CHST SAT DEC 19 2026", "valid_minutes": 120, "depth": "115", "body": "ZCZC\nWEGM42 PHEB 182242\nTIBGUM\n\nGUZ001-MPZ001>003-190042-\n\nTSUNAMI INFORMATION STATEMENT NUMBER 1\nNWS PACIFIC TSUNAMI WARNING CENTER HONOLULU HI\n842 AM CHST SAT DEC 19 2026\n\n...NO TSUNAMI THREAT TO GUAM/CNMI FROM A NEARBY EARTHQUAKE...\n\n\nAUDIENCE\n--------\nEMERGENCY MANAGERS... MEDIA... GENERAL PUBLIC\n\n\nEVALUATION\n----------\n\n  * AN EARTHQUAKE WITH A PRELIMINARY MAGNITUDE OF 5.6 OCCURRED\n    ABOUT 16 MILES EAST OF GUGUAN AT 828 AM CHST ON SATURDAY\n    DECEMBER 19 2026.\n\n  * BASED ON ALL AVAILABLE DATA... THERE IS NO TSUNAMI THREAT TO\n    GUAM... ROTA... TINIAN OR SAIPAN FROM THIS EARTHQUAKE.\n\n  * SOME AREAS MAY HAVE EXPERIENCED SHAKING.\n\n\nRECOMMENDED ACTIONS\n-------------------\n\n  * NO ACTION IS REQUIRED.\n\n\nPOTENTIAL IMPACTS\n-----------------\n\n  * NO TSUNAMI IMPACTS ARE EXPECTED.\n\n\nPRELIMINARY EARTHQUAKE PARAMETERS\n---------------------------------\n\n  * MAGNITUDE      5.6\n  * ORIGIN TIME    828 AM CHST DEC 19 2026\n  * COORDINATES    17.3 NORTH  146.1 EAST\n  * DEPTH          71 MILES\n  * LOCATION       ABOUT 16 MILES EAST OF GUGUAN\n\n\nNEXT UPDATE AND ADDITIONAL INFORMATION\n--------------------------------------\n\n  * THIS WILL BE THE ONLY STATEMENT ISSUED FOR THIS EVENT UNLESS\n    ADDITIONAL DATA ARE RECEIVED OR THE SITUATION CHANGES.\n\n  * FURTHER INFORMATION ABOUT THIS EVENT MAY BE FOUND ON THE\n    INTERNET AT WWW.TSUNAMI.GOV.\n\n  * AUTHORITATIVE INFORMATION ABOUT THE EARTHQUAKE FROM THE U.S.\n    GEOLOGICAL SURVEY CAN BE FOUND ON THE INTERNET AT\n    EARTHQUAKE.USGS.GOV.\n\n$$\n\n\n\nNNNN", "body_public": null, "body_spanish": null, "segments": [{"id": "1", "event": "Information", "category": "Information", "level": 1, "region": "Guam and CNMI", "zones": ["Guam", "CNMI"], "headline": ""}], "counts": {"coastlines": 0, "polygons": 0, "sites": 0}}, "msg_type": "Alert", "sent": "2026-12-18T22:42:32-00:00", "sent_ts": 1797633752.0, "origin": "2026-12-18T22:28:12-00:00", "origin_ts": 1797632892.0, "category": "Information", "level": 1, "magnitude_type": "Mwp", "narration": "暂定震级 5.6 级地震（Mwp），震源深度 115 千米。\n本次地震对关岛、北马里亚纳群岛没有海啸威胁。", "cap": {"identifier": "PHEB-1-26352050", "sender": "ntwc@noaa.gov", "senderName": "NWS PACIFIC TSUNAMI WARNING CENTER HONOLULU HI", "sent": "2026-12-18T22:42:32-00:00", "status": "Actual", "msgType": "Alert", "scope": "Public", "restriction": "", "addresses": "", "references": "", "incidents": "26352050", "note": "", "infos": [{"language": "", "category": "Geo", "event": "Tsunami Information", "responseType": ["None"], "urgency": "Unknown", "severity": "Minor", "certainty": "Unlikely", "effective": null, "onset": "2026-12-18T22:42:32-00:00", "expires": "2026-12-18T23:42:32-00:00", "senderName": "NWS PACIFIC TSUNAMI WARNING CENTER HONOLULU HI", "headline": "", "description": "- Event details: Preliminary magnitude 5.6 (Mwp) earthquake / Lat: 17.340, Lon: 146.100 at 2026-12-18T22:28:12Z", "instruction": "N/A", "web": "http://www.tsunami.gov/events/PHEB/2026/12/18/26352050/1/WEGM42/WEGM42.txt", "contact": "", "parameters": {"EventLocationName": "ABOUT 16 MILES EAST OF GUGUAN", "EventPreliminaryMagnitude": "5.6", "EventPreliminaryMagnitudeType": "Mwp", "EventOriginTime": "2026-12-18T22:28:12-00:00", "EventDepth": "115 kilometers", "EventLatLon": "17.340,146.100 0.000", "NWSUGC": "GUZ001-MPZ001>003-190042-", "ProductDefinition": "", "EAS-ORG": "WXR"}, "eventCodes": [], "areas": [{"areaDesc": "ABOUT 16 MILES EAST OF GUGUAN", "circle": {"lat": 17.34, "lon": 146.1, "radius_km": 0.0}, "geocodes": {}, "altitude": null, "ceiling": null}]}]}, "counts": {"infos": 1, "segments": 1, "cap_areas": 1, "coastlines": 0, "polygons": 0, "sites": 0, "units": 1}, "report_units": [{"report_unit_key": "PHEB-1-26352050#1", "event_id": null, "segment_id": "1", "category": "Information", "level": 1, "name": "ABOUT 16 MILES EAST OF GUGUAN", "headline": null, "definition": null, "actions": null, "zones": [], "height": null, "arrival": null, "arrival_ts": null, "arrival_site": null, "sites": 0, "coastline_segments": 0, "polygons": 0, "revision": 1, "invalidated_ts": "2026-12-18T23:42:32-00:00"}]}, "md5": "ddd20bda6839b0eb6adc947a3b10ea10"}"""
    private val capNmefcTsunami = """{"type": "nmefc_tsunami", "Data": {"OriginTime": 1797607980000, "AnnouncedTime": 1797607980000, "Recvtime": 1797608027705, "originTime": "2026/12/18 23:33:00.000", "announcedTime": "2026/12/18 23:33:00.000", "recvtime": "2026/12/18 23:33:47.705", "location": "千岛群岛海域", "latitude": 43.7, "longitude": 147.75, "magnitude": 7.0, "id": "202612182054_3", "code": "202612182054", "batch": 3, "title": "海啸信息", "level_text": "信息", "level": 1, "color": "#9e9e9e", "org": "自然资源部海啸预警中心", "alarm_time": "2026-12-19 00:05:46", "html_url": "https://obs.nmefc.cn/Warning/TsunamiAdvice/202612182054_3_file/202612182054_3.html", "icon": "http://obs.nmefc.cn/CMS/warnLogo/海啸消息灰.png", "depth_km": 80.0, "detail": true}, "md5": "fbe1d621603f855effb5b4f47966fa3c"}"""
    private val heartbeat = """{"type":"heartbeat"}"""
    private val whewsArray = """[{"Data": {"id": "CC.20261220060430.7", "shockTime": "2026-12-20 05:36:22", "createTime": "2026-12-20 06:04:30", "latitude": 38.95, "longitude": 43.75, "depth": 10.0, "magnitude": 5.5, "placeName": "土耳其", "infoTypeName": "正式测定"}, "md5": "ffd4b09d0603f04e3e0888e40d77df67", "source": "cenc"}, {"Data": {"id": "aka2026zchutl", "shockTime": "2026-12-20 12:02:19", "updateTime": "2026-12-20 12:03:42", "latitude": 54.983, "longitude": -158.711, "depth": 5, "magnitude": 2.6, "placeName": "阿拉斯加州以南", "auth": "ak", "infoTypeName": "automatic"}, "md5": "b8b8bef4dde4328c14dae88dd2fb6afa", "source": "usgs"}, {"Data": {"id": "20261219121242", "updates": 4, "shockTime": "2026-12-19 12:12:37", "createTime": "2026-12-19 12:13:20", "latitude": 34.7, "longitude": 138.3, "depth": 30, "magnitude": 3.8, "placeName": "駿河湾", "epiIntensity": "2", "cancel": false, "editorialOffice": "気象庁本庁", "final": true, "infoTypeName": "予報", "isIPF": false, "isPLUM": false, "isSea": true, "landOrSea": "海域", "maxLgInt": "0", "warningAreas": []}, "md5": "79fa76965baaa844626663c94b9f4562", "source": "jma_eew"}, {"Data": {"id": "202612160254.0001", "updates": 1, "shockTime": "2026-12-16 02:54:10", "createTime": "2026-12-16 02:54:10", "latitude": 39.673, "longitude": 74.084, "depth": 5.0, "magnitude": 4.0, "placeName": "新疆克孜勒苏州乌恰县", "epiIntensity": 5.1, "eventId": "202612160254.0001"}, "md5": "8493f91d2664a12b2a3b33f6f4229b39", "source": "cea"}]"""

    @Test fun `CAPQHT heartbeat 识别为心跳`() {
        assertTrue(parser.parseCapquake(heartbeat, allEnabled) is AggregateParser.Parsed.Heartbeat)
    }

    @Test fun `CAPQHT USGS 情报解析正确`() {
        val p = parser.parseCapquake(capUsgs, allEnabled) as AggregateParser.Parsed.Info
        val q = p.quake
        assertEquals(QuakeSource.USGS, q.source)
        assertEquals("aka2026zchutl", q.eventId)
        assertEquals(2.6, q.magnitudeValue!!, 0.01)
        assertEquals(54.983, q.latitude!!, 0.001)
        assertNotNull(q.originTime)
        assertEquals("USGS:aka2026zchutl", q.id)
    }

    @Test fun `CAPQHT CENC 情报解析 字符串震级与 reviewed`() {
        val p = parser.parseCapquake(capCenc, allEnabled) as AggregateParser.Parsed.Info
        val q = p.quake
        assertEquals(QuakeSource.CENC, q.source)
        assertEquals("5.5", q.magnitudeRaw)
        assertEquals(5.5, q.magnitudeValue!!, 0.01)
        assertTrue(q.isReviewed)
        assertEquals("10km", q.depthRaw)
    }

    @Test fun `CAPQHT JMA 情报解析震度`() {
        val p = parser.parseCapquake(capJmaReport, allEnabled) as AggregateParser.Parsed.Info
        assertEquals(QuakeSource.JMA_REPORT, p.quake.source)
        assertTrue(p.quake.intensity.isKnown)
    }

    @Test fun `CAPQHT CEA 预警解析`() {
        val p = parser.parseCapquake(capCea, allEnabled) as AggregateParser.Parsed.Eew
        val a = p.alert
        assertEquals(QuakeSource.CEA, a.source)
        assertEquals(1, a.serial)
        assertFalse(a.isTraining)
        assertFalse(a.isCancel)
        assertNotNull(a.originTime)
    }

    @Test fun `CAPQHT JMA 预警解析`() {
        val p = parser.parseCapquake(capJmaEew, allEnabled) as AggregateParser.Parsed.Eew
        assertEquals(QuakeSource.JMA_EEW, p.alert.source)
        assertTrue(p.alert.maxIntensity.isKnown)
    }

    @Test fun `CAPQHT 海啸三类解析`() {
        val jma = parser.parseCapquake(capJmaTsunami, allEnabled) as AggregateParser.Parsed.Tsunami
        assertEquals(QuakeSource.JMA_TSUNAMI, jma.alert.source)
        assertTrue(jma.alert.isCancelled)

        val noaa = parser.parseCapquake(capNoaaTsunami, allEnabled) as AggregateParser.Parsed.Tsunami
        assertEquals(QuakeSource.NOAA_TSUNAMI, noaa.alert.source)
        assertNotNull(noaa.alert.latitude)

        val nmefc = parser.parseCapquake(capNmefcTsunami, allEnabled) as AggregateParser.Parsed.Tsunami
        assertEquals(QuakeSource.NMEFC_TSUNAMI, nmefc.alert.source)
        assertTrue(nmefc.alert.levelText.isNotBlank())
    }

    @Test fun `关闭的源被过滤`() {
        assertTrue(parser.parseCapquake(capUsgs, setOf(QuakeSource.CENC)) is AggregateParser.Parsed.Ignored)
    }

    @Test fun `WHEWS 首连数组解析多源`() {
        val results = parser.parseWhews(whewsArray, allEnabled)
        val sources = results.mapNotNull {
            when (it) {
                is AggregateParser.Parsed.Info -> it.quake.source
                is AggregateParser.Parsed.Eew -> it.alert.source
                is AggregateParser.Parsed.Tsunami -> it.alert.source
                else -> null
            }
        }
        assertTrue(sources.contains(QuakeSource.CENC))
        assertTrue(sources.contains(QuakeSource.USGS))
        assertTrue(sources.contains(QuakeSource.JMA_EEW))
    }

    @Test fun `海啸级别归一`() {
        assertEquals(4, parser.normalizeTsunamiLevel(null, "大津波警報"))
        assertEquals(3, parser.normalizeTsunamiLevel(null, "津波警報"))
        assertEquals(2, parser.normalizeTsunamiLevel(null, "津波注意報"))
        assertEquals(1, parser.normalizeTsunamiLevel(null, "津波予報"))
        assertEquals(3, parser.normalizeTsunamiLevel(3, null))
    }

    @Test fun `时间解析 CAPQHT 毫秒戳与字符串`() {
        val ms = parser.parseFlexibleTime("2026/12/20 12:02:19.316", QuakeSource.USGS)
        assertNotNull(ms)
        val iso = parser.parseFlexibleTime("2026-12-20T12:02:19.316+08:00", QuakeSource.USGS)
        assertNotNull(iso)
        assertEquals(ms!!.toEpochMilli(), iso!!.toEpochMilli())
    }

    @Test fun `源分类正确`() {
        assertEquals(SourceCategory.INFO, QuakeSource.USGS.category)
        assertEquals(SourceCategory.EEW, QuakeSource.CEA.category)
        assertEquals(SourceCategory.TSUNAMI, QuakeSource.JMA_TSUNAMI.category)
    }


    private val whewsCenc = """{"Data": {"id": "CC.20261220060430.7", "shockTime": "2026-12-20 05:36:22", "createTime": "2026-12-20 06:04:30", "latitude": 38.95, "longitude": 43.75, "depth": 10.0, "magnitude": 5.5, "placeName": "土耳其", "infoTypeName": "正式测定"}, "md5": "ffd4b09d0603f04e3e0888e40d77df67", "source": "cenc"}"""

    @Test fun `WHEWS 空格时间格式解析成功`() {
        val p = parser.parseWhews(whewsCenc, allEnabled).firstOrNull() as? AggregateParser.Parsed.Info
        assertNotNull(p)
        assertEquals(QuakeSource.CENC, p!!.quake.source)
        assertNotNull("WHEWS shockTime 应解析出 originTime", p.quake.originTime)
        assertEquals("5.5", p.quake.magnitudeRaw)
    }

    @Test fun `WHEWS 纯空格时间与CAPQHT斜杠时间一致`() {
        val a = parser.parseFlexibleTime("2026-12-20 12:02:19", QuakeSource.USGS)
        val b = parser.parseFlexibleTime("2026/12/20 12:02:19", QuakeSource.USGS)
        assertNotNull(a)
        assertEquals(a!!.toEpochMilli(), b!!.toEpochMilli())
    }
}
