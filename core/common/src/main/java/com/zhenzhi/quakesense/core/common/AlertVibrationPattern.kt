package com.zhenzhi.quakesense.core.common

/**
 * 预警震动模式（v0.2.1）。
 *
 * [pattern] 是 Vibrator 的「开/关毫秒序列」：下标 0 为等待时间，
 * 之后奇数位为震动时长、偶数位为静止时长，最后一个值系统只会等待不会震动。
 * 放 core:common 保持底层纯净，实际震动由 feature:eew 的 AlertEffects 触发。
 */
enum class AlertVibrationPattern(
    val label: String,
    val description: String,
    val pattern: LongArray,
) {
    SHORT("短震", "快速两下，温和提醒", longArrayOf(0, 250, 150, 250)),
    LONG("长震", "持续震动，强烈提醒", longArrayOf(0, 600, 200, 600, 200, 600)),
    SOS("SOS 节奏", "三短三长三短，特征音效", longArrayOf(0, 150, 100, 150, 100, 150, 250, 400, 150, 400, 150, 400, 250, 150, 100, 150, 100, 150));

    companion object {
        /** 容错解析：存储值损坏或旧版本无此字段时回退到长震 */
        fun fromKey(key: String?): AlertVibrationPattern =
            entries.firstOrNull { it.name == key } ?: LONG
    }
}
