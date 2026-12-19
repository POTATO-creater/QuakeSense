package com.zhenzhi.quakesense.feature.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons

/**
 * 首页底部一排操作栏（v0.1.5）。
 *
 * 原来 6 个入口挤在 TopAppBar 的 actions 里，窄屏上把标题挤得没地方、按钮也难点。
 * 统一挪到页面最底部：一排 6 个等宽按钮（历史 / 统计 / 测站 / 地图 / 刷新 / 设置），
 * 高度 62dp 满足触控目标要求，并通过 [navigationBarsPadding] 避开系统手势条。
 */
@Composable
internal fun HomeBottomBar(
    isRefreshing: Boolean,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenMap: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.surfaceVariant,
                thickness = 0.5.dp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(62.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomActionItem(
                    icon = QuakeIcons.Clock,
                    label = "历史",
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    icon = QuakeIcons.Chart,
                    label = "统计",
                    onClick = onOpenStats,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    icon = QuakeIcons.Magnitude,
                    label = "测站",
                    onClick = onOpenStations,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    icon = QuakeIcons.Location,
                    label = "地图",
                    onClick = onOpenMap,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    icon = QuakeIcons.Refresh,
                    label = "刷新",
                    onClick = onRefresh,
                    loading = isRefreshing,
                    modifier = Modifier.weight(1f),
                )
                BottomActionItem(
                    icon = QuakeIcons.Settings,
                    label = "设置",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
