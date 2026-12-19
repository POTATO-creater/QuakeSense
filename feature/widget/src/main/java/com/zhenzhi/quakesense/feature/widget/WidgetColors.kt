package com.zhenzhi.quakesense.feature.widget

/**
 * 小组件用的震度色值（ARGB int）。
 *
 * 与 designsystem 的 `IntensityTierColors` 保持同一套色阶——用户靠颜色判断危险程度，
 * 全 App 必须一致。这里用 Android 的 int 色值而非 Compose Color，是为了让
 * feature:widget 不依赖 Compose（RemoteViews 走的是框架渲染，用不到 Compose）。
 */
internal object WidgetColors {
    /** 震度档位 0~6 的底色 */
    private val TIER_BG = intArrayOf(
        0xFF5A6570.toInt(), // 0 不明
        0xFF7DD3FC.toInt(), // 1 微震
        0xFF38BDF8.toInt(), // 2 轻震
        0xFFFACC15.toInt(), // 3 中震
        0xFFFB923C.toInt(), // 4 强震
        0xFFEF4444.toInt(), // 5 甚强
        0xFF9F1239.toInt(), // 6 剧烈
    )

    /** 灰底、黄底用深色字，其余白字（保证对比度） */
    private val TIER_FG = intArrayOf(
        0xFF101418.toInt(), 0xFF101418.toInt(), 0xFF101418.toInt(),
        0xFF101418.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(),
    )

    fun bg(tier: Int): Int = TIER_BG[tier.coerceIn(0, 6)]
    fun fg(tier: Int): Int = TIER_FG[tier.coerceIn(0, 6)]
}
