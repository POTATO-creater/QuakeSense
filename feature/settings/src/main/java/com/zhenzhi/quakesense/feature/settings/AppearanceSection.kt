package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zhenzhi.quakesense.core.common.AccentColor
import com.zhenzhi.quakesense.core.database.ThemeMode
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard

/**
 * 设置页「外观」分组（v0.1.5 从 SettingsScreen 拆出）。
 *
 * 兼容性修复：原来用 `Row` 横排 4 个强调色 chip，窄屏（如 360dp 学习机）上
 * 第 4 个「紫罗兰」会被裁切到屏幕外。改用 [FlowRow] 自动换行，任何宽度都能完整显示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSection(
    themeMode: ThemeMode,
    accentColor: AccentColor,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (AccentColor) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = "外观", icon = QuakeIcons.Epicenter, modifier = modifier) {
        Text(
            text = "深浅模式",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = themeMode == mode,
                    onClick = { onThemeChange(mode) },
                    label = {
                        Text(
                            when (mode) {
                                ThemeMode.SYSTEM -> "跟随系统"
                                ThemeMode.LIGHT -> "浅色"
                                ThemeMode.DARK -> "深色"
                            },
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "主题强调色",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "只改变按钮、选中态等强调色；震度色阶全 App 恒定，不随主题变化。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AccentColor.entries.forEach { color ->
                FilterChip(
                    selected = accentColor == color,
                    onClick = { onAccentColorChange(color) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(color.lightPrimary)),
                        )
                    },
                    label = { Text(color.label) },
                )
            }
        }
    }
}
