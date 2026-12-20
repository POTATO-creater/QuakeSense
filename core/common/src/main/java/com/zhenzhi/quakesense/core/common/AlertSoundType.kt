package com.zhenzhi.quakesense.core.common

/**
 * 预警音效类型（v0.2.1）。
 *
 * 放在 core:common：database 层要持久化用户选择，eew 层要按它播放，
 * 两边都依赖 common，避免 database → eew 的反向依赖。
 * 这里只存「意图」，不碰 Android 音频 API，保持底层纯净、可单测。
 */
enum class AlertSoundType(
    val label: String,
    val description: String,
) {
    /**
     * v0.2.1 默认：真实的日本紧急地震速报预警音（约 13 秒）。
     * 音频文件 eew_japan.mp3 来自开源项目 earthquakechrome（MIT），随包内置，离线可用。
     */
    JAPAN_EEW("日本预警音", "真实地震速报警报声（约13秒），推荐"),

    /**
     * v0.2.1：真实的紧急警报声（约 6 秒）。
     * 音频文件 eew_siren.mp3 来自开源项目 Earthquake-Alert（MIT）。
     */
    SIREN("紧急警报音", "真实紧急警报声（约6秒），适合强烈预警"),

    /** 应用自生成的蜂鸣序列：不依赖系统铃声、不受静音键影响（走 alarm 通道） */
    BEEP("连续蜂鸣", "应用内置的三短一长警报音，稳定可控"),

    /** 系统默认闹钟铃声：更响亮，但受用户系统铃声音量影响 */
    SYSTEM_ALARM("系统警报音", "使用系统默认的闹钟铃声，音量更大"),

    /** 关闭音效，仅靠震动/弹窗提醒 */
    NONE("关闭", "不播放声音，仅震动与弹窗提醒");

    companion object {
        /** 容错解析：存储值损坏或旧版本无此字段时回退到默认预警音 */
        fun fromKey(key: String?): AlertSoundType =
            entries.firstOrNull { it.name == key } ?: JAPAN_EEW
    }
}
