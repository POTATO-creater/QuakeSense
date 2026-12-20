package com.zhenzhi.quakesense.feature.eew

import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AlertVibrationPattern
import com.zhenzhi.quakesense.core.database.UserSettings

/**
 * 一次预警提醒要执行的「效果计划」——纯数据，无 Android API，可单测。
 *
 * 把「按用户设置决定怎么响/怎么震」和「真正调用系统播放」拆开：
 * 前者在这里做成纯函数，后者由 [AlertEffects] 执行。这样设置映射逻辑
 * 不需要真机就能覆盖，也避免播放代码里堆 if-else。
 */
data class AlertEffectPlan(
    val playSound: Boolean,
    val soundType: AlertSoundType,
    /** 蜂鸣序列：每对是 (响毫秒, 停毫秒)；SYSTEM_ALARM/NONE 时为空 */
    val beepSequence: List<Pair<Long, Long>>,
    val vibrate: Boolean,
    val vibrationPattern: LongArray,
    /** 是否中文语音播报震级/到达时间（v0.2.2） */
    val voice: Boolean,
) {
    companion object {
        /** 内置蜂鸣：三短一长，节奏明显区别于系统通知 */
        val BEEP_SEQUENCE: List<Pair<Long, Long>> = listOf(
            200L to 120L,
            200L to 120L,
            200L to 200L,
            700L to 0L,
        )

        /**
         * 按当前设置生成效果计划。
         * 音效关闭或类型为 NONE 时不播放；震动同理。
         */
        fun from(settings: UserSettings): AlertEffectPlan {
            val soundOn = settings.alertSoundEnabled && settings.alertSoundType != AlertSoundType.NONE
            val beep = if (soundOn && settings.alertSoundType == AlertSoundType.BEEP) BEEP_SEQUENCE else emptyList()
            return AlertEffectPlan(
                playSound = soundOn,
                soundType = settings.alertSoundType,
                beepSequence = beep,
                vibrate = settings.alertVibrationEnabled,
                vibrationPattern = settings.alertVibrationPattern.pattern.copyOf(),
                voice = settings.alertVoiceEnabled,
            )
        }
    }
}
