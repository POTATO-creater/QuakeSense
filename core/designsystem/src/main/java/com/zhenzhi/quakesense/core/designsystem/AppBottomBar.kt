package com.zhenzhi.quakesense.core.designsystem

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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 全局底部操作栏的 6 个入口（v0.1.6）。
 *
 * 之前 v0.1.5 只挂在首页 Scaffold 的 bottomBar 上，切到历史/统计/测站/地图/设置后这条栏就消失了。
 * 现在它属于整个导航宿主（QuakeSenseApp），所有页面共用同一条栏，页面切换时栏本身不重建、不位移。
 */
enum class BottomBarTab(val label: String) {
    HISTORY("历史"),
    STATS("统计"),
    STATION("测站"),
    MAP("地图"),
    REFRESH("刷新"),
    SETTINGS("设置"),
}

/**
 * 全局底部栏（v0.1.6 从 feature:list 的 HomeBottomBar 提升而来）。
 *
 * 一排 6 个等宽按钮（历史 / 统计 / 测站 / 地图 / 刷新 / 设置），
 * 高度 62dp 满足触控目标要求，并通过 [navigationBarsPadding] 避开系统手势条。
 * 当前所在的页面会以主题强调色高亮，让用户知道自己在哪一页。
 *
 * @param selectedTab 当前高亮的一级页面；在首页/详情页等非一级页面时为 null
 * @param isRefreshing 列表是否正在刷新（刷新按钮显示转圈）
 */
@Composable
fun AppBottomBar(
    selectedTab: BottomBarTab?,
    isRefreshing: Boolean,
    onTabClick: (BottomBarTab) -> Unit,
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
                BottomBarTab.entries.forEach { tab ->
                    BottomActionItem(
                        icon = tab.icon(),
                        label = tab.label,
                        selected = tab == selectedTab,
                        loading = tab == BottomBarTab.REFRESH && isRefreshing,
                        onClick = { onTabClick(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun BottomBarTab.icon(): ImageVector = when (this) {
    BottomBarTab.HISTORY -> QuakeIcons.Clock
    BottomBarTab.STATS -> QuakeIcons.Chart
    BottomBarTab.STATION -> QuakeIcons.Magnitude
    BottomBarTab.MAP -> QuakeIcons.Location
    BottomBarTab.REFRESH -> QuakeIcons.Refresh
    BottomBarTab.SETTINGS -> QuakeIcons.Settings
}

@Composable
private fun BottomActionItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .fillMaxHeight()
            // 让 TalkBack 读出“已选中”状态
            .semantics { this.selected = selected }
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = tint,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
