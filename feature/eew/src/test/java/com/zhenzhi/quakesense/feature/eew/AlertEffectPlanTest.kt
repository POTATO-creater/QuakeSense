package com.zhenzhi.quakesense.feature.eew

import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AlertVibrationPattern
import com.zhenzhi.quakesense.core.database.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预警效果计划纯函数测试 —— 不需要真机 */
class AlertEffectPlanTest {

    @Test
    fun `默认设置播放真实预警音且震动`() {
        val plan = AlertEffectPlan.from(UserSettings())
        assertTrue(plan.playSound)
        assertEquals(AlertSoundType.JAPAN_EEW, plan.soundType)
        assertTrue(plan.beepSequence.isEmpty())
        assertTrue(plan.vibrate)
        assertTrue(plan.vibrationPattern.isNotEmpty())
    }

    @Test
    fun `真实预警音类型不生成蜂鸣序列但仍标记播放`() {
        AlertSoundType.entries.filter {
            it == AlertSoundType.JAPAN_EEW || it == AlertSoundType.SIREN
        }.forEach { type ->
            val plan = AlertEffectPlan.from(
                UserSettings(alertSoundType = type),
            )
            assertTrue(plan.playSound)
            assertEquals(type, plan.soundType)
            assertTrue(plan.beepSequence.isEmpty())
        }
    }

    @Test
    fun `关闭音效后不播放但保留震动`() {
        val plan = AlertEffectPlan.from(UserSettings(alertSoundEnabled = false))
        assertFalse(plan.playSound)
        assertTrue(plan.vibrate)
    }

    @Test
    fun `音效类型为NONE时即使开关打开也不播放`() {
        val plan = AlertEffectPlan.from(
            UserSettings(alertSoundEnabled = true, alertSoundType = AlertSoundType.NONE),
        )
        assertFalse(plan.playSound)
        assertTrue(plan.beepSequence.isEmpty())
    }

    @Test
    fun `系统警报音不生成蜂鸣序列但仍标记播放`() {
        val plan = AlertEffectPlan.from(
            UserSettings(alertSoundType = AlertSoundType.SYSTEM_ALARM),
        )
        assertTrue(plan.playSound)
        assertEquals(AlertSoundType.SYSTEM_ALARM, plan.soundType)
        assertTrue(plan.beepSequence.isEmpty())
    }

    @Test
    fun `关闭震动后不震动但保留音效`() {
        val plan = AlertEffectPlan.from(UserSettings(alertVibrationEnabled = false))
        assertFalse(plan.vibrate)
        assertTrue(plan.playSound)
    }

    @Test
    fun `震动模式原样带入计划`() {
        val plan = AlertEffectPlan.from(
            UserSettings(alertVibrationPattern = AlertVibrationPattern.SOS),
        )
        assertTrue(plan.vibrate)
        assertEquals(AlertVibrationPattern.SOS.pattern.toList(), plan.vibrationPattern.toList())
    }

    @Test
    fun `两者全关时计划为空操作`() {
        val plan = AlertEffectPlan.from(
            UserSettings(alertSoundEnabled = false, alertVibrationEnabled = false),
        )
        assertFalse(plan.playSound)
        assertFalse(plan.vibrate)
    }

    @Test
    fun `蜂鸣序列是三短一长`() {
        assertEquals(4, AlertEffectPlan.BEEP_SEQUENCE.size)
        assertEquals(700L, AlertEffectPlan.BEEP_SEQUENCE.last().first)
    }
}
