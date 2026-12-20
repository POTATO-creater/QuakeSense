package com.zhenzhi.quakesense

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.data.AggregateAlertBus
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons

/**
 * 全局海啸预警横幅（v0.2.0）。
 *
 * 挂在导航宿主的顶部，任何页面都能看到：收到活跃海啸预警时显示一条醒目提示，
 * 点击进入海啸预警页。已解除 / 无预警时不占位。
 */
@Composable
fun TsunamiBanner(onClick: () -> Unit) {
    val latest by AggregateAlertBus.tsunami.collectAsStateWithLifecycle(initialValue = null)
    val alert = latest
    if (alert == null || !alert.isActive) return

    val color = when (alert.level) {
        4 -> Color(0xFFD32F2F)
        3 -> Color(0xFFF57C00)
        2 -> Color(0xFFFBC02D)
        else -> Color(0xFF1976D2)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(QuakeIcons.WaveMark, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.padding(horizontal = 5.dp))
        Text(
            "海啸${alert.levelLabel}",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text("查看详情 ›", color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
