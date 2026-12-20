package com.zhenzhi.quakesense.feature.eew

import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 中文播报文案纯函数测试 —— 不需要真机 */
class VoiceScriptTest {

    private fun alert(
        place: String = "四川省成都市",
        mag: Double? = 6.5,
        lat: Double? = 30.6,
        lon: Double? = 104.0,
        intensity: SeismicIntensity = SeismicIntensity.fromCencIntensity("7"),
        isWarning: Boolean = true,
    ) = EewAlert(
        id = "test", source = QuakeSource.CENC, eventId = "E1", serial = 1,
        originTime = Instant.now(), announceTime = Instant.now(),
        place = place, latitude = lat, longitude = lon,
        magnitude = mag, depth = 10.0, maxIntensity = intensity,
        isWarning = isWarning, isFinal = false, isCancel = false,
        isTraining = false, isSea = false,
    )

    @Test
    fun `紧急预警含紧急字样与避险提示`() {
        val text = VoiceScript.build(alert(isWarning = true), emptySet())
        assertTrue(text.startsWith("紧急地震速报。"))
        assertTrue(text.endsWith("请立即就近避险。"))
    }

    @Test
    fun `普通速报不含紧急字样`() {
        val text = VoiceScript.build(alert(isWarning = false), emptySet())
        assertTrue(text.startsWith("地震速报。"))
        assertFalse(text.contains("紧急"))
    }

    @Test
    fun `播报包含震级震度地点`() {
        val text = VoiceScript.build(alert(), emptySet())
        assertTrue(text.contains("震源位于四川省成都市"))
        assertTrue(text.contains("震级6.5级"))
        assertTrue(text.contains("最大烈度7"))
    }

    @Test
    fun `整数震级不带小数`() {
        val text = VoiceScript.build(alert(mag = 7.0), emptySet())
        assertTrue(text.contains("震级7级"))
        assertFalse(text.contains("震级7.0级"))
    }

    @Test
    fun `有附近关注区域时播报到达时间`() {
        // 震中(30.6,104.0)，关注成都(30.57,104.07) → 距离很近 → 到时数秒
        val near = setOf(WatchArea("成都", 30.57, 104.07))
        val text = VoiceScript.build(alert(), near)
        assertTrue(text.contains("地震波预计约"))
        assertTrue(text.contains("秒后到达"))
    }

    @Test
    fun `无关注区域时省略到达时间`() {
        val text = VoiceScript.build(alert(), emptySet())
        assertFalse(text.contains("地震波预计"))
    }

    @Test
    fun `震中无坐标时到时为null`() {
        assertNull(VoiceScript.arrivalSeconds(alert(lat = null, lon = null), setOf(WatchArea("成都", 30.57, 104.07))))
    }

    @Test
    fun `极远关注区域到时省略`() {
        // 震中在中国，关注点在纽约 → 距离上万公里 → 到时超上限，省略
        val far = setOf(WatchArea("纽约", 40.7128, -74.0060))
        assertNull(VoiceScript.arrivalSeconds(alert(), far))
    }

    @Test
    fun `地点不明时不播报地点`() {
        val text = VoiceScript.build(alert(place = "不明"), emptySet())
        assertFalse(text.contains("震源位于"))
    }

    // ---------------- 离线片段（v0.2.3） ----------------

    @Test
    fun `中文整数读法正确`() {
        assertEquals(listOf("d0"), VoiceScript.numberSegments(0))
        assertEquals(listOf("d7"), VoiceScript.numberSegments(7))
        assertEquals(listOf("ten"), VoiceScript.numberSegments(10))
        assertEquals(listOf("ten", "d8"), VoiceScript.numberSegments(18))
        assertEquals(listOf("d2", "ten"), VoiceScript.numberSegments(20))
        assertEquals(listOf("d2", "ten", "d5"), VoiceScript.numberSegments(25))
        assertEquals(listOf("d1", "hundred"), VoiceScript.numberSegments(100))
        assertEquals(listOf("d1", "hundred", "d0", "d5"), VoiceScript.numberSegments(105))
    }

    @Test
    fun `震级读法带小数点`() {
        assertEquals(listOf("d6", "dot", "d5"), VoiceScript.magnitudeSegments(6.5))
        assertEquals(listOf("d7"), VoiceScript.magnitudeSegments(7.0))
    }

    @Test
    fun `预设城市最长匹配`() {
        // 成都 是预设城市之一，且「四川省成都市」包含它
        val idx = VoiceScript.matchPresetCity("四川省成都市")
        assertTrue(idx >= 0)
        assertEquals(-1, VoiceScript.matchPresetCity("某个完全陌生的地名"))
    }

    @Test
    fun `离线片段序列含紧急开头与避险结尾`() {
        val keys = VoiceScript.buildSegments(alert(), emptySet())
        assertEquals("urgent", keys.first())
        assertEquals("evacuate", keys.last())
        // 地点命中预设城市 → place_prefix + pN
        assertTrue(keys.contains("place_prefix"))
        assertTrue(keys.any { it.startsWith("p") && it.substring(1).toIntOrNull() != null })
        // 震级 6.5 → d6 dot d5
        assertTrue(keys.containsAll(listOf("mag_prefix", "d6", "dot", "d5", "mag_unit")))
    }

    @Test
    fun `普通速报离线片段以normal开头`() {
        val keys = VoiceScript.buildSegments(alert(isWarning = false), emptySet())
        assertEquals("normal", keys.first())
    }

    @Test
    fun `有关注区域时离线片段含到达时间`() {
        val near = setOf(WatchArea("成都", 30.57, 104.07))
        val keys = VoiceScript.buildSegments(alert(), near)
        assertTrue(keys.contains("arrival_prefix"))
        assertTrue(keys.contains("arrival_suffix"))
        // prefix 与 suffix 之间必须有数字片段
        val p = keys.indexOf("arrival_prefix")
        val s = keys.indexOf("arrival_suffix")
        assertTrue(s > p + 1)
    }
}
