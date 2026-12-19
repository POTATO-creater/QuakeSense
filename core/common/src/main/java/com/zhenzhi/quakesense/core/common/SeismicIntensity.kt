package com.zhenzhi.quakesense.core.common

/**
 * 震度 / 烈度统一模型。
 *
 * 三套体系必须分清，不能混算：
 *  - 中国地震台网（CENC）用「烈度」：Ⅰ~Ⅻ 度，接口里常给 "3"、"5" 这样的数字字符串
 *  - 日本气象厅（JMA）用「震度」：1~7，其中 5、6 各有强弱（5弱/5强/6弱/6强）
 *  - 美国地质调查局（USGS）用「MMI」（修订麦加利烈度）：1~12 度，接口里是小数如 3.732
 *
 * 数值含义不同，不能互相比较。所以这里保留 [scale] 字段，
 * 只把「视觉强度」归一化成 [tier]（0~6）用于配色和排序。
 */
enum class IntensityScale { CENC, JMA, MMI, UNKNOWN }

data class SeismicIntensity(
    /** 接口返回的原始字符串，例如 "5-"、"5"、"不明" */
    val raw: String,
    /** 归一化等级：CENC 为 1~12，JMA 为 1~9；0 表示不明 */
    val level: Int,
    val scale: IntensityScale,
) {

    val isKnown: Boolean get() = level > 0

    /** 视觉档位 0~6：0=不明/无感，6=剧烈 */
    val tier: Int get() = tierOf(level, scale)

    /** 展示文案，例如 "烈度5"、"震度5弱"、"MMI 3.7" */
    val displayName: String
        get() = when {
            !isKnown -> "不明"
            scale == IntensityScale.JMA -> "震度${jmaLabel(raw)}"
            scale == IntensityScale.CENC -> "烈度${level}"
            scale == IntensityScale.MMI -> "MMI $raw"
            else -> level.toString()
        }

    /** 列表里的紧凑标签，例如 "5弱"、"5"、"3.7" */
    val shortLabel: String
        get() = if (!isKnown) "—" else when (scale) {
            IntensityScale.JMA -> jmaLabel(raw)
            IntensityScale.MMI -> raw
            else -> level.toString()
        }

    companion object {
        val Unknown = SeismicIntensity("不明", 0, IntensityScale.UNKNOWN)

        fun tierOf(level: Int, scale: IntensityScale): Int = when {
            level <= 0 -> 0
            else -> when (scale) {
                IntensityScale.JMA -> when (level) {
                    1, 2 -> 1
                    3 -> 2
                    4 -> 3
                    5 -> 4
                    6 -> 5
                    else -> 6
                }
                IntensityScale.CENC, IntensityScale.MMI -> when (level) {
                    1, 2 -> 1
                    3 -> 2
                    4 -> 3
                    5 -> 4
                    6 -> 5
                    else -> 6
                }
                IntensityScale.UNKNOWN -> 0
            }
        }

        /** 把 "5-" / "6+" 转成 "5弱" / "6强" */
        private fun jmaLabel(raw: String): String = when (raw.trim()) {
            "5-" -> "5弱"
            "5+" -> "5强"
            "6-" -> "6弱"
            "6+" -> "6强"
            else -> raw.trim()
        }

        /**
         * 解析日本气象厅震度。容忍 null、空串、"不明"、以及 "5-" 这类强弱写法。
         */
        fun fromJmaShindo(rawValue: String?): SeismicIntensity {
            val raw = rawValue?.trim().orEmpty()
            if (raw.isEmpty() || raw == "不明" || raw.contains("不明") || raw.startsWith("-")) {
                return SeismicIntensity(raw.ifEmpty { "不明" }, 0, IntensityScale.JMA)
            }
            // 接口偶尔给中文写法，统一成 5- / 5+ 再判断
            val normalized = raw.replace("弱", "-").replace("強", "+").replace("强", "+")
            // JMA 震度共 9 档：1 2 3 4 5弱 5強 6弱 6強 7 → level 1..9
            val level = when {
                normalized.startsWith("5+") -> 6
                normalized.startsWith("6+") -> 8
                normalized.startsWith("5") -> 5
                normalized.startsWith("6") -> 7
                normalized.startsWith("7") -> 9
                else -> when (raw.firstOrNull()?.digitToIntOrNull()) {
                    1, 2, 3, 4 -> raw.first().digitToInt()
                    else -> 0   // 0 是「无感」，无法识别的一律 0
                }
            }
            return SeismicIntensity(raw, level, IntensityScale.JMA)
        }

        /**
         * 解析中国地震台网烈度。容忍 "5"、"3.2"、"≤3"、"3～4" 这类写法，
         * 取其中第一个 1~12 的整数。
         */
        fun fromCencIntensity(rawValue: String?): SeismicIntensity {
            val raw = rawValue?.trim().orEmpty()
            if (raw.isEmpty()) return SeismicIntensity("不明", 0, IntensityScale.CENC)
            val match = Regex("""\d{1,2}""").find(raw)
            val level = match?.value?.toIntOrNull()?.coerceIn(0, 12) ?: 0
            return SeismicIntensity(raw, level, IntensityScale.CENC)
        }

        /**
         * 解析 USGS 的 MMI（修订麦加利烈度，1~12 度，接口给小数如 3.732）。
         * 缺失 / 非正数 / NaN 一律回落 [Unknown]，绝不编造。
         */
        fun fromMmi(value: Double?): SeismicIntensity {
            if (value == null || value.isNaN() || value <= 0.0) return Unknown
            val clamped = value.coerceIn(1.0, 12.0)
            val raw = "%.1f".format(java.util.Locale.US, clamped)
            val level = kotlin.math.round(clamped).toInt().coerceIn(1, 12)
            return SeismicIntensity(raw, level, IntensityScale.MMI)
        }
    }
}
