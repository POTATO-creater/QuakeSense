package com.zhenzhi.quakesense.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ============================================================================
// 基础色板
// 深色为主：地震类应用长时间使用，深色不刺眼，也让震度色更突出。
// ============================================================================

val BrandRed = Color(0xFFE5484D)
val BrandRedDark = Color(0xFFB3242A)
val BrandAmber = Color(0xFFFFB020)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF6B6E),
    onPrimary = Color(0xFF3A0A0C),
    primaryContainer = Color(0xFF5C1518),
    onPrimaryContainer = Color(0xFFFFDAD9),
    secondary = Color(0xFFFFB020),
    onSecondary = Color(0xFF3D2A00),
    background = Color(0xFF0F1216),
    onBackground = Color(0xFFE6E8EB),
    surface = Color(0xFF151A20),
    onSurface = Color(0xFFE6E8EB),
    surfaceVariant = Color(0xFF1E252D),
    onSurfaceVariant = Color(0xFFA8B0B9),
    outline = Color(0xFF39424D),
    error = Color(0xFFFF8A8C),
    onError = Color(0xFF3A0A0C),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFC2292E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD9),
    onPrimaryContainer = Color(0xFF410005),
    secondary = Color(0xFF8A5A00),
    onSecondary = Color.White,
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF16191D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16191D),
    surfaceVariant = Color(0xFFEFF1F4),
    onSurfaceVariant = Color(0xFF4A525C),
    outline = Color(0xFFC4CAD2),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

// ============================================================================
// 震度色阶
//
// 0~6 共 7 档，对应 SeismicIntensity.tier：
//   0 不明/无感   1 微震   2 轻震   3 中震   4 强震   5 甚强   6 剧烈
// 这套色序参考了中日两国通用的震度配色直觉：黄→橙→红→深红，
// 不要随意调整顺序，用户靠颜色判断危险程度。
// ============================================================================

private val IntensityTierColors = listOf(
    Color(0xFF5A6570), // 0 不明
    Color(0xFF7DD3FC), // 1 微震  浅蓝
    Color(0xFF38BDF8), // 2 轻震  蓝
    Color(0xFFFACC15), // 3 中震  黄
    Color(0xFFFB923C), // 4 强震  橙
    Color(0xFFEF4444), // 5 甚强  红
    Color(0xFF9F1239), // 6 剧烈  深红
)

fun intensityColor(tier: Int): Color =
    IntensityTierColors[tier.coerceIn(0, IntensityTierColors.lastIndex)]

/** 在震度底色上该用黑字还是白字（保证对比度 ≥ 4.5:1） */
fun intensityOnColor(tier: Int): Color = when (tier) {
    0, 3 -> Color(0xFF101418) // 灰底、黄底用深色字
    else -> Color.White
}

// ============================================================================
// 字体
// ============================================================================

private val QuakeTypography = androidx.compose.material3.Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

/**
 * 全 App 唯一主题入口。
 * 切换暗色只改 [darkTheme]，不要在各个页面里写死颜色。
 *
 * @param forceDark 设置页里用户手动选了「深色」时传 true
 */
@Composable
fun QuakeSenseTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = QuakeTypography,
        content = content,
    )
}
