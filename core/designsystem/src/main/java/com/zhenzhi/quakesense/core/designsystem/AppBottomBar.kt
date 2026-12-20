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
 * 全局底部操作栏的 5 个入口（v0.1.7）。
 *
 * 5 栏固定：首页 / 地图 / 测站 / 时光机 / 设置。
 * 页面切换完全靠点这一栏，所以取消了各页面顶部的返回/退出箭头。
 * 底部栏挂在导航宿主（QuakeSenseApp）上，所有页面共用同一条，切页时不动、不重建。
 */
enum class BottomBarTab(val label: String) {
    HOME("首页"),
    MAP("地图"),
    STATION("测站"),
    TIMEMACHINE("时光机"),
    SETTINGS("设置"),
}

/**
 * 全局底部栏：一排 5 个等宽按钮，高度 62dp 满足触控目标要求，
 * 通过 [navigationBarsPadding] 避开系统手势条。当前页面的图标和文字以主题强调色高亮。
 *
 * @param selectedTab 当前高亮的一级页面；详情页等非一级页面时为 null
 */
@Composable
fun AppBottomBar(
    selectedTab: BottomBarTab?,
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
                        onClick = { onTabClick(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun BottomBarTab.icon(): ImageVector = when (this) {
    BottomBarTab.HOME -> QuakeIcons.Home
    BottomBarTab.MAP -> QuakeIcons.Location
    BottomBarTab.STATION -> QuakeIcons.Magnitude
    BottomBarTab.TIMEMACHINE -> QuakeIcons.TimeMachine
    BottomBarTab.SETTINGS -> QuakeIcons.Settings
}

@Composable
private fun BottomActionItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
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
            // 让 TalkBack 读出"已选中"状态
            .semantics { this.selected = selected }
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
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
