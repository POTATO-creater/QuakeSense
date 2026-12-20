package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预警音效/震动选项的纯函数测试 —— 不需要真机 */
class AlertOptionsTest {

    // ---------- 音效 ----------

    @Test
    fun `音效类型按名称解析`() {
        assertEquals(AlertSoundType.JAPAN_EEW, AlertSoundType.fromKey("JAPAN_EEW"))
        assertEquals(AlertSoundType.SIREN, AlertSoundType.fromKey("SIREN"))
        assertEquals(AlertSoundType.BEEP, AlertSoundType.fromKey("BEEP"))
        assertEquals(AlertSoundType.SYSTEM_ALARM, AlertSoundType.fromKey("SYSTEM_ALARM"))
        assertEquals(AlertSoundType.NONE, AlertSoundType.fromKey("NONE"))
    }

    @Test
    fun `音效未知值与空值回退到默认预警音`() {
        assertEquals(AlertSoundType.JAPAN_EEW, AlertSoundType.fromKey(null))
        assertEquals(AlertSoundType.JAPAN_EEW, AlertSoundType.fromKey(""))
        assertEquals(AlertSoundType.JAPAN_EEW, AlertSoundType.fromKey("vibration_only"))
    }

    @Test
    fun `所有音效类型都有展示文案`() {
        AlertSoundType.entries.forEach {
            assertTrue(it.label.isNotBlank())
            assertTrue(it.description.isNotBlank())
        }
    }

    // ---------- 震动 ----------

    @Test
    fun `震动模式按名称解析`() {
        assertEquals(AlertVibrationPattern.SHORT, AlertVibrationPattern.fromKey("SHORT"))
        assertEquals(AlertVibrationPattern.LONG, AlertVibrationPattern.fromKey("LONG"))
        assertEquals(AlertVibrationPattern.SOS, AlertVibrationPattern.fromKey("SOS"))
    }

    @Test
    fun `震动未知值与空值回退到长震`() {
        assertEquals(AlertVibrationPattern.LONG, AlertVibrationPattern.fromKey(null))
        assertEquals(AlertVibrationPattern.LONG, AlertVibrationPattern.fromKey(""))
        assertEquals(AlertVibrationPattern.LONG, AlertVibrationPattern.fromKey("strong"))
    }

    @Test
    fun `震动序列首项必须为0且长度至少2`() {
        AlertVibrationPattern.entries.forEach {
            assertEquals("${it.name} 首项应为等待 0ms", 0L, it.pattern.first())
            assertTrue("${it.name} 至少含一次震动", it.pattern.size >= 2)
            assertTrue("${it.name} 震动时长应为正", it.pattern[1] > 0)
        }
    }

    @Test
    fun `SOS 节奏比短震更长`() {
        assertTrue(AlertVibrationPattern.SOS.pattern.size > AlertVibrationPattern.SHORT.pattern.size)
    }

    @Test
    fun `所有震动模式都有展示文案`() {
        AlertVibrationPattern.entries.forEach {
            assertTrue(it.label.isNotBlank())
            assertTrue(it.description.isNotBlank())
        }
    }
}
