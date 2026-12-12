package com.zhenzhi.quakesense.core.network.model

import com.zhenzhi.quakesense.core.common.SeismicIntensity
import java.time.Instant

/** 数据来源。列表/详情/预警都要标清楚是哪家台网发的，否则时区与震度体系会混乱。 */
enum class QuakeSource(val displayName: String, val shortName: String) {
    CENC("中国地震台网", "中国"),
    JMA("日本气象厅", "日本"),
    SC("四川省地震局", "四川"),
    FJ("福建省地震局", "福建"),
    CQ("重庆市地震局", "重庆"),
    UNKNOWN("未知来源", "未知");

    companion object {
        fun fromKey(key: String?): QuakeSource = when (key?.lowercase()) {
            "cenc" -> CENC
            "jma" -> JMA
            "sc" -> SC
            "fj" -> FJ
            "cq" -> CQ
            else -> UNKNOWN
        }
    }
}

/**
 * 统一的地震条目模型（列表 + 详情共用一个）。
 *
 * 设计取舍：保留 [magnitudeRaw] / [depthRaw] 这类原始字符串，
 * 因为接口经常给 "不明"、"30km"、"5.2" 三种形态，
 * 直接转成数值会丢信息。展示时统一走 core:common 的 Formatters。
 */
data class Earthquake(
    /** 全局唯一 id，加来源前缀避免 CENC 与 JMA 的 EventID 撞车 */
    val id: String,
    val source: QuakeSource,
    val eventId: String,
    val title: String,
    /** 震源地名称，如 "四川省雅安市" */
    val place: String,
    val magnitudeRaw: String,
    val magnitudeValue: Double?,
    val depthRaw: String,
    val intensity: SeismicIntensity,
    val latitude: Double?,
    val longitude: Double?,
    /** 发震时刻（已统一为 Instant） */
    val originTime: Instant?,
    /** 发布时刻 */
    val reportTime: Instant?,
    /** 津波/海啸等补充说明，可能为空 */
    val info: String = "",
    /** CENC 专有：true 表示人工确认（reviewed），false 表示自动测定（automatic） */
    val isReviewed: Boolean = true,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
}

/**
 * 紧急地震速报（EEW）。
 *
 * ⚠️ 必须过滤的三类消息（漏了会误报，见 docs/API-MAP.md）：
 *  - [isTraining] 训练报：日本气象厅定期演练，不是真地震
 *  - [isCancel]   取消报：之前发错了
 *  - [hasContent] 为 false：占位/空报
 */
data class EewAlert(
    val id: String,
    val source: QuakeSource,
    val eventId: String,
    /** 第几报。同一 eventId 的后续报会更新本对象的字段 */
    val serial: Int,
    val originTime: Instant?,
    val announceTime: Instant?,
    val place: String,
    val latitude: Double?,
    val longitude: Double?,
    val magnitude: Double?,
    val depth: Double?,
    val maxIntensity: SeismicIntensity,
    val isWarning: Boolean,
    val isFinal: Boolean,
    val isCancel: Boolean,
    val isTraining: Boolean,
    val isSea: Boolean,
    val areas: List<EewArea> = emptyList(),
    val text: String = "",
) {
    /** 可以真正推送给用户的条件 */
    val shouldNotify: Boolean get() = !isTraining && !isCancel && place.isNotBlank() && place != "不明"
}

data class EewArea(
    val name: String,
    /** 预测震度上限/下限，JMA 给 "5弱" 这类字符串 */
    val intensityHigh: String,
    val intensityLow: String,
    /** 主要动到达预测时刻，JMA 给 "HHMMSS"，不明为 "//////" */
    val expectedTime: String,
    /** "予報" 或 "警報" */
    val type: String,
)

/** 津波（海啸）状态。v0.0.1 只做展示，不做推送。 */
data class TsunamiStatus(
    val status: String,
    val reason: String,
    val areas: List<TsunamiArea>,
    val text: String,
    val updatedAt: Instant?,
) {
    /** 是否处于需要提醒的状态 */
    val isActive: Boolean
        get() = status == "active" || status == "forecast_only"

    /** 有明确危险等级的区域 */
    val alarmingAreas: List<TsunamiArea>
        get() = areas.filter { it.level in setOf("major_warning", "warning", "advisory") }

    companion object {
        val None = TsunamiStatus("uninitialized", "暂无数据", emptyList(), "", null)
    }
}

data class TsunamiArea(
    val name: String,
    /** major_warning / warning / advisory / forecast / cleared / none */
    val level: String,
    val maxWaveHeight: Double?,
    val firstWaveTime: Instant?,
) {
    val levelLabel: String
        get() = when (level) {
            "major_warning" -> "大津波警报"
            "warning" -> "津波警报"
            "advisory" -> "津波注意报"
            "forecast" -> "津波预报"
            "cleared" -> "已解除"
            "none" -> "无津波"
            else -> level
        }
}

/** 特别情报（南海トラフ临时情报 / 北海道・三陸沖后续地震注意情报） */
data class SpecialReport(
    val product: String,
    val title: String,
    val label: String,
    val status: String,
    val time: Instant?,
    val text: String,
) {
    val isCancelled: Boolean get() = status == "cancelled"
}
