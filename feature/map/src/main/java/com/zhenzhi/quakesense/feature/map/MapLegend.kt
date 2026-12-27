package com.zhenzhi.quakesense.feature.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zhenzhi.quakesense.core.designsystem.intensityColor
import com.zhenzhi.quakesense.core.designsystem.intensityOnColor

/**
 * 地图震级/震度图例（v0.1.4）。
 *
 * 解释两个视觉维度：
 *  - 颜色 = 震度档位（沿用全 App 恒定色阶，不随强调色变化）
 *  - 圆点大小 = 震级（越大震级越高）
 *
 * 默认折叠成一个小按钮，点开才铺开，避免长期遮挡地图；低端机也少一次持续绘制。
 */
@Composable
internal fun MapLegend(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val collapseDesc = "震中标记图例，点击展开"
    val expandDesc = "收起图例"
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .clickable(onClick = onToggle)
            .semantics { contentDescription = if (expanded) expandDesc else collapseDesc }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (!expanded) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("图例", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            }
        } else {
            Column {
                Text("图例说明", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                Text("颜色 = 震度", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf(1, 3, 5, 6).forEach { tier ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(intensityColor(tier)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tier.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = intensityOnColor(tier),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "P 波（蓝 6.0km/s）先到 · S 波（橙红 3.5km/s）后到",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text("圆点大小 = 震级", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    MagnitudeDot(10.dp)
                    Spacer(Modifier.width(8.dp))
                    MagnitudeDot(16.dp)
                    Spacer(Modifier.width(8.dp))
                    MagnitudeDot(22.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("小 → 大", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MagnitudeDot(size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 2))
            .background(MaterialTheme.colorScheme.primary),
    )
}
