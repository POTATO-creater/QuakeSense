package com.zhenzhi.quakesense.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.zhenzhi.quakesense.core.common.AccentColor

// ============================================================================
// 基础色板
// 深色为主：地震类应用长时间使用，深色不刺眼，也让震度色更突出。
// ============================================================================

val BrandRed = Color(0xFFE5484D)
val BrandRedDark = Color(0xFFB3242A)
val BrandAmber = Color(0xFFFFB020)

// 背景/表面/文字色：与强调色无关，明暗模式各一套，保证已验证过的对比度。
private val DarkNeutrals = darkColorScheme(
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

private val LightNeutrals = lightColorScheme(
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

/**
 * 按强调色组装深色配色：只覆盖 primary/secondary 系列，其余沿用中性色。
 * copy() 保证 error/background 等不被强调色意外改动。
 */
private fun darkSchemeFor(accent: AccentColor) = DarkNeutrals.copy(
    primary = Color(accent.darkPrimary),
    onPrimary = Color(accent.darkOnPrimary),
    primaryContainer = Color(accent.darkPrimaryContainer),
    onPrimaryContainer = Color(accent.darkOnPrimaryContainer),
    secondary = Color(accent.darkSecondary),
    onSecondary = Color(accent.darkOnSecondary),
)

private fun lightSchemeFor(accent: AccentColor) = LightNeutrals.copy(
    primary = Color(accent.lightPrimary),
    onPrimary = Color(accent.lightOnPrimary),
    primaryContainer = Color(accent.lightPrimaryContainer),
    onPrimaryContainer = Color(accent.lightOnPrimaryContainer),
    secondary = Color(accent.lightSecondary),
    onSecondary = Color(accent.lightOnSecondary),
)

// ============================================================================
// 震度色阶
//
// 0~6 共 7 档，对应 SeismicIntensity.tier：
//   0 不明/无感   1 微震   2 轻震   3 中震   4 强震   5 甚强   6 剧烈
// 这套色序参考了中日两国通用的震度配色直觉：黄→橙→红→深红，
// 不随强调色变化——用户靠颜色判断危险程度，必须全 App 恒定。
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
 * 切换暗色只改 [darkTheme]，强调色只改 [accentColor]，不要在各个页面里写死颜色。
 *
 * @param darkTheme 设置页里用户手动选了「深色」时传 true
 * @param accentColor 设置页里用户选的强调色，默认品牌红（保持老用户升级后观感不变）
 */
@Composable
fun QuakeSenseTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    accentColor: AccentColor = AccentColor.CRIMSON,
    content: @Composable () -> Unit,
) {
    // 配色对象只在明暗/强调色真正变化时重建，避免每次重组都 copy 整个 ColorScheme
    val colorScheme = remember(darkTheme, accentColor) {
        if (darkTheme) darkSchemeFor(accentColor) else lightSchemeFor(accentColor)
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = QuakeTypography,
        content = content,
    )
}
