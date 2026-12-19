package com.zhenzhi.quakesense.core.common

/**
 * 无障碍语义文案（v0.1.4）。
 *
 * 把列表里分散的多个 Text 合成一句完整描述，让 TalkBack 一次读清一条地震，
 * 而不是逐字段蹦出"四川"、"M5.2"、"12km"、"3小时前"这种没有上下文的碎片。
 *
 * 纯函数、只吃基础类型，放在 core:common 便于单测，且不让 common 反向依赖 network。
 */
object AccessibilityLabels {

    /**
     * 生成一条地震的完整朗读文案。
     * 例："四川省雅安市，震度5，震级5.2，深度12千米，中国地震台网，3小时前，距关注点50千米"
     */
    fun quakeRow(
        place: String,
        intensityLabel: String,
        magnitudeText: String,
        depthText: String,
        sourceName: String,
        timeText: String,
        distanceKm: Int? = null,
        autoMeasured: Boolean = false,
    ): String = buildString {
        append(place.ifBlank { "未知地点" })
        if (intensityLabel.isNotBlank() && intensityLabel != "—") append("，$intensityLabel")
        if (magnitudeText.isNotBlank() && magnitudeText != "M—") append("，震级$magnitudeText")
        if (depthText.isNotBlank() && !depthText.contains("不明")) append("，深度$depthText")
        if (sourceName.isNotBlank()) append("，$sourceName")
        if (timeText.isNotBlank()) append("，$timeText")
        if (distanceKm != null) append("，距关注点${distanceKm}千米")
        if (autoMeasured) append("，自动测定")
    }

    /** 图表柱子用的简短朗读文案 */
    fun chartBar(label: String, value: Int, unit: String = "次"): String = "$label：$value$unit"
}
