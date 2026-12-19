package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 无障碍语义文案单测。 */
class AccessibilityLabelsTest {

    @Test
    fun `完整字段拼成一句`() {
        val text = AccessibilityLabels.quakeRow(
            place = "四川省雅安市",
            intensityLabel = "烈度5",
            magnitudeText = "M5.2",
            depthText = "12 km",
            sourceName = "中国地震台网",
            timeText = "3小时前",
            distanceKm = 50,
            autoMeasured = true,
        )
        assertTrue(text.contains("四川省雅安市"))
        assertTrue(text.contains("烈度5"))
        assertTrue(text.contains("震级M5.2"))
        assertTrue(text.contains("深度12 km"))
        assertTrue(text.contains("中国地震台网"))
        assertTrue(text.contains("距关注点50千米"))
        assertTrue(text.endsWith("自动测定"))
    }

    @Test
    fun `未知与不明星号被跳过`() {
        val text = AccessibilityLabels.quakeRow(
            place = "",
            intensityLabel = "—",
            magnitudeText = "M—",
            depthText = "深度不明",
            sourceName = "USGS",
            timeText = "刚刚",
        )
        assertTrue(text.startsWith("未知地点"))
        assertEquals(false, text.contains("震级M—"))
        assertEquals(false, text.contains("深度"))
        assertTrue(text.contains("USGS"))
    }

    @Test
    fun `图表柱文案`() {
        assertEquals("M5-6：3次", AccessibilityLabels.chartBar("M5-6", 3))
        assertEquals("1/1：12次", AccessibilityLabels.chartBar("1/1", 12))
    }
}
