package com.zhenzhi.quakesense.core.common

/**
 * 主题强调色（v0.1.4）。
 *
 * 为什么放在 core:common 而不是 designsystem：
 *  - database 层要把选择持久化到 DataStore，designsystem 层要按它生成配色，
 *    两边都依赖 common，放这里不会出现 database → designsystem 的反向依赖。
 *  - 色值用 ARGB Long 存，common 不依赖 Compose，保持底层纯净。
 *
 * 每套色都给「深色模式主色 / 浅色模式主色 / 容器底色 / 容器上文字」四个值，
 * 由 designsystem 的 QuakeSenseTheme 组装成完整 ColorScheme。
 * 强调色只改 primary/secondary 系列，背景/表面/文字色仍由明暗模式统一决定，
 * 这样切换强调色不会破坏已验证过的对比度与震度色阶。
 */
enum class AccentColor(
    val label: String,
    val description: String,
    /** 深色模式下的 primary（亮一点，在深背景上清晰） */
    val darkPrimary: Long,
    val darkOnPrimary: Long,
    val darkPrimaryContainer: Long,
    val darkOnPrimaryContainer: Long,
    /** 深色模式 secondary */
    val darkSecondary: Long,
    val darkOnSecondary: Long,
    /** 浅色模式 primary（暗一点，在浅背景上清晰） */
    val lightPrimary: Long,
    val lightOnPrimary: Long,
    val lightPrimaryContainer: Long,
    val lightOnPrimaryContainer: Long,
    /** 浅色模式 secondary */
    val lightSecondary: Long,
    val lightOnSecondary: Long,
) {
    /** 品牌红：默认，和 App 图标、波形 Logo 一致 */
    CRIMSON(
        "警戒红", "默认强调色，与图标一致",
        0xFFFF6B6E, 0xFF3A0A0C, 0xFF5C1518, 0xFFFFDAD9,
        0xFFFFB020, 0xFF3D2A00,
        0xFFC2292E, 0xFFFFFFFF, 0xFFFFDAD9, 0xFF410005,
        0xFF8A5A00, 0xFFFFFFFF,
    ),
    /** 海蓝：冷静、科技感 */
    OCEAN(
        "深海蓝", "冷静的蓝色调",
        0xFF6CB6FF, 0xFF082F49, 0xFF123E5C, 0xFFD6EBFF,
        0xFF4DD0E1, 0xFF00343F,
        0xFF1565C0, 0xFFFFFFFF, 0xFFD7E9FF, 0xFF001B36,
        0xFF00695C, 0xFFFFFFFF,
    ),
    /** 森林绿：低刺激、长时间注视友好 */
    FOREST(
        "森林绿", "柔和护眼的绿色调",
        0xFF81C784, 0xFF0A2E0F, 0xFF1B4332, 0xFFC8E6C9,
        0xFFAED581, 0xFF1B3100,
        0xFF2E7D32, 0xFFFFFFFF, 0xFFC8E6C9, 0xFF00220B,
        0xFF558B2F, 0xFFFFFFFF,
    ),
    /** 紫罗兰：沉稳、区分度高 */
    VIOLET(
        "紫罗兰", "沉稳的紫色调",
        0xFFB39DDB, 0xFF2E1A4B, 0xFF4A3568, 0xFFEADDFF,
        0xFFFFB74D, 0xFF3D2600,
        0xFF6A1B9A, 0xFFFFFFFF, 0xFFEADDFF, 0xFF21005D,
        0xFF8A4B00, 0xFFFFFFFF,
    );

    companion object {
        /** 容错解析：存储值损坏/旧版本无此字段时回退到默认品牌红 */
        fun fromKey(key: String?): AccentColor =
            entries.firstOrNull { it.name == key } ?: CRIMSON
    }
}
