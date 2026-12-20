package com.zhenzhi.quakesense.feature.eew

import com.zhenzhi.quakesense.core.common.IntensityScale
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.common.nearestWatchDistanceKm
import com.zhenzhi.quakesense.core.network.model.EewAlert
import kotlin.math.roundToInt

/**
 * 中文语音播报文案（v0.2.2）——纯函数，无 Android API，可单测。
 *
 * 静态音频播报不了动态数据（每次震级、到达时间都不同），必须用系统 TTS 现场合成。
 * 这里负责把一条 [EewAlert] 变成一段适合朗读的中文，[AlertEffectPlan] 决定要不要播，
 * [VoiceAnnouncer] 负责真正朗读。
 *
 * 地震波到达时间用「震中到最近关注点的距离 ÷ S 波速度」估算——对所有数据源通用，
 * 不依赖某个源专有的到时字段。没有坐标或没设关注区域时，省略到达时间这句。
 */
object VoiceScript {

    /** S 波（造成主要 shaking 的横波）速度，km/s */
    private const val S_WAVE_KM_PER_SEC = 3.5

    /** 超过 10 分钟的到时没有播报意义（太远），省略 */
    private const val MAX_ARRIVAL_SEC = 600

    /**
     * 生成播报文案。
     *
     * @param watchAreas 用户关注区域，用于估算地震波到达时间；空集合则省略到时
     * @return 中文播报文本，末尾带避险提示
     */
    fun build(alert: EewAlert, watchAreas: Set<WatchArea>): String {
        val headline = if (alert.isWarning) "紧急地震速报" else "地震速报"
        val clauses = mutableListOf<String>()

        val place = alert.place.trim()
        if (place.isNotEmpty() && place != "不明") {
            clauses += "震源位于$place"
        }
        alert.magnitude?.let { mag ->
            clauses += "震级${formatMagnitude(mag)}级"
        }
        val intensity = alert.maxIntensity
        if (intensity.isKnown) {
            clauses += "最大${intensity.displayName}"
        }
        val arrivalSec = arrivalSeconds(alert, watchAreas)
        if (arrivalSec != null) {
            clauses += "地震波预计约${arrivalSec}秒后到达"
        }

        val body = clauses.joinToString("，")
        return if (body.isEmpty()) {
            "$headline。请立即就近避险。"
        } else {
            "$headline。$body。请立即就近避险。"
        }
    }

    /**
     * 估算地震波到达最近关注点的秒数；无坐标/无关注区域/过远时返回 null。
     * 单独暴露便于单测。
     */
    fun arrivalSeconds(alert: EewAlert, watchAreas: Set<WatchArea>): Int? {
        if (watchAreas.isEmpty()) return null
        val distance = nearestWatchDistanceKm(alert.latitude, alert.longitude, watchAreas)
            ?: return null
        val seconds = (distance / S_WAVE_KM_PER_SEC).roundToInt()
        if (seconds <= 0 || seconds > MAX_ARRIVAL_SEC) return null
        return seconds
    }

    /** 震级读法：整数不带小数（7.0→"7"），否则保留一位（7.2→"7.2"） */
    private fun formatMagnitude(mag: Double): String =
        if (mag % 1.0 == 0.0) mag.toInt().toString()
        else String.format(java.util.Locale.US, "%.1f", mag)

    // ------------------------------------------------------------------
    // 离线语音片段（v0.2.3）：把播报拆成随包内置的中文音频片段 key，
    // 由 OfflineVoicePlayer 顺序拼接播放，彻底不依赖系统 TTS 语音包。
    // key 与 res/raw/v_*.mp3 一一对应。

    /**
     * 生成离线播报的片段 key 序列。纯函数、无 Android API，可单测。
     *
     * 每个 key 对应一个随包内置的中文语音片段（如 "d6"→六、"p55"→成都），
     * 播放端按顺序拼接即可读出完整句子，无需系统语音包、无需联网。
     */
    fun buildSegments(alert: EewAlert, watchAreas: Set<WatchArea>): List<String> {
        val keys = mutableListOf<String>()

        keys += if (alert.isWarning) "urgent" else "normal"

        val place = alert.place.trim()
        if (place.isNotEmpty() && place != "不明") {
            val cityIndex = matchPresetCity(place)
            if (cityIndex >= 0) {
                keys += "place_prefix"
                keys += "p$cityIndex"
            } else {
                // 地名不在内置片段里，退化为「震源附近」，不读没有的音节
                keys += "place_unknown"
            }
        }

        alert.magnitude?.let { mag ->
            keys += "mag_prefix"
            keys += magnitudeSegments(mag)
            keys += "mag_unit"
        }

        val intensity = alert.maxIntensity
        if (intensity.isKnown) {
            keys += intensitySegments(intensity)
        }

        val arrivalSec = arrivalSeconds(alert, watchAreas)
        if (arrivalSec != null) {
            keys += "arrival_prefix"
            keys += numberSegments(arrivalSec)
            keys += "arrival_suffix"
        }

        keys += "evacuate"
        return keys
    }

    /**
     * 在预设城市里做最长匹配，返回 [WatchArea.PRESET_CITIES] 下标；未命中返回 -1。
     * 最长匹配避免「西安」被「西」之类短名抢占（当前无此情况，但留保险）。
     */
    internal fun matchPresetCity(place: String): Int {
        var best = -1
        var bestLen = 0
        for (i in WatchArea.PRESET_CITIES.indices) {
            val name = WatchArea.PRESET_CITIES[i].name
            if (place.contains(name) && name.length > bestLen) {
                best = i
                bestLen = name.length
            }
        }
        return best
    }

    /** 中文整数读法：18→[d1,ten,d8]，20→[d2,ten]，105→[d1,hundred,d0,d5] */
    internal fun numberSegments(n: Int): List<String> {
        if (n <= 0) return listOf("d0")
        if (n < 10) return listOf("d$n")
        if (n == 10) return listOf("ten")
        if (n < 20) return listOf("ten", "d${n - 10}")
        if (n < 100) {
            val r = mutableListOf("d${n / 10}", "ten")
            if (n % 10 > 0) r += "d${n % 10}"
            return r
        }
        if (n < 1000) {
            val r = mutableListOf("d${n / 100}", "hundred")
            val rest = n % 100
            if (rest == 0) return r
            if (rest < 10) r += "d0" // 一百零五
            r += numberSegments(rest)
            return r
        }
        return emptyList() // 约 10 分钟以上没有播报意义，交给上层省略
    }

    /** 震级读法：6.5→[d6,dot,d5]，7.0→[d7] */
    internal fun magnitudeSegments(mag: Double): List<String> {
        val r = numberSegments(mag.toInt()).toMutableList()
        val tenth = ((mag - mag.toInt()) * 10).roundToInt()
        if (tenth > 0) {
            r += "dot"
            r += "d$tenth"
        }
        return r
    }

    /** 震度读法：日本震度带「强弱」，其余按烈度数字读 */
    internal fun intensitySegments(intensity: com.zhenzhi.quakesense.core.common.SeismicIntensity): List<String> {
        if (!intensity.isKnown) return emptyList()
        return when (intensity.scale) {
            IntensityScale.JMA -> {
                val label = intensity.shortLabel // "5弱" / "5强" / "7"
                val r = mutableListOf("intensity_jp")
                label.firstOrNull()?.digitToIntOrNull()?.let { r += "d$it" }
                when {
                    label.contains("弱") -> r += "weak"
                    label.contains("强") || label.contains("強") -> r += "strong"
                }
                r
            }
            IntensityScale.CENC, IntensityScale.MMI ->
                listOf("intensity_cn") + numberSegments(intensity.level)
            else -> emptyList()
        }
    }
}
