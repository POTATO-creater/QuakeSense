package com.zhenzhi.quakesense.feature.eew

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
}
