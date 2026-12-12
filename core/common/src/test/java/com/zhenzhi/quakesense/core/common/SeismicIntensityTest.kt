package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeismicIntensityTest {

    @Test
    fun `JMA 强弱震度映射到正确的归一化等级`() {
        assertEquals(5, SeismicIntensity.fromJmaShindo("5-").level)
        assertEquals(6, SeismicIntensity.fromJmaShindo("5+").level)
        assertEquals(7, SeismicIntensity.fromJmaShindo("6-").level)
        assertEquals(8, SeismicIntensity.fromJmaShindo("6+").level)
        assertEquals(9, SeismicIntensity.fromJmaShindo("7").level)
    }

    @Test
    fun `JMA 强弱震度展示为 5弱 5强`() {
        assertEquals("5弱", SeismicIntensity.fromJmaShindo("5-").shortLabel)
        assertEquals("6强", SeismicIntensity.fromJmaShindo("6+").shortLabel)
        assertEquals("震度4", SeismicIntensity.fromJmaShindo("4").displayName)
    }

    @Test
    fun `JMA 不明值不应崩溃`() {
        val i = SeismicIntensity.fromJmaShindo("不明")
        assertFalse(i.isKnown)
        assertEquals("不明", i.displayName)
        assertFalse(SeismicIntensity.fromJmaShindo(null).isKnown)
        assertFalse(SeismicIntensity.fromJmaShindo("").isKnown)
    }

    @Test
    fun `CENC 烈度容忍小数与范围写法`() {
        assertEquals(5, SeismicIntensity.fromCencIntensity("5").level)
        assertEquals(3, SeismicIntensity.fromCencIntensity("3.2").level)
        assertEquals(3, SeismicIntensity.fromCencIntensity("≤3").level)
        // "3～4" 这种区间写法取区间下限，避免把上限当成本次烈度
        assertEquals(3, SeismicIntensity.fromCencIntensity("3～4").level)
    }

    @Test
    fun `CENC 烈度超范围时收敛到 12`() {
        assertEquals(12, SeismicIntensity.fromCencIntensity("99").level)
    }

    @Test
    fun `配色档位随等级递增且封顶 6`() {
        assertEquals(0, SeismicIntensity.Unknown.tier)
        assertEquals(1, SeismicIntensity.fromJmaShindo("2").tier)
        assertEquals(3, SeismicIntensity.fromJmaShindo("4").tier)
        assertEquals(4, SeismicIntensity.fromJmaShindo("5-").tier)
        assertEquals(5, SeismicIntensity.fromJmaShindo("5+").tier)
        assertEquals(6, SeismicIntensity.fromJmaShindo("7").tier)
        assertTrue(SeismicIntensity.fromCencIntensity("12").tier == 6)
    }
}
