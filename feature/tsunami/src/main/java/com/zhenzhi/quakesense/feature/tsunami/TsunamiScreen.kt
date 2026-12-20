package com.zhenzhi.quakesense.feature.tsunami

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.network.model.TsunamiAlert

/**
 * 海啸预警页入口（有状态）。
 */
@Composable
fun TsunamiRoute(viewModel: TsunamiViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TsunamiScreen(state = state)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TsunamiScreen(state: TsunamiViewModel.UiState) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("海啸预警", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        if (state.alerts.isEmpty()) {
            EmptyTsunamiState(Modifier.padding(innerPadding).fillMaxSize())
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.alerts, key = { it.id }) { alert ->
                TsunamiCard(alert)
            }
        }
    }
}

@Composable
private fun EmptyTsunamiState(modifier: Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            QuakeIcons.WaveMark,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text("暂无海啸预警", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "已接入 JMA / NOAA / 中国海啸预警中心等源，收到预警后会自动出现在这里。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TsunamiCard(alert: TsunamiAlert) {
    val color = levelColor(alert.level, alert.isCancelled)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(QuakeIcons.WaveMark, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
                Spacer(Modifier.padding(horizontal = 6.dp))
                Text(
                    alert.levelLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                Spacer(Modifier.weight(1f))
                Text(alert.source.displayName, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            if (alert.headline.isNotBlank()) {
                Text(alert.headline, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
            }
            if (alert.place.isNotBlank()) {
                InfoLine("震中", alert.place)
                alert.magnitude?.let { InfoLine("震级", "$it") }
            }
            alert.targetTime?.let { InfoLine("预报时刻", it.toString()) }
            alert.areas.take(3).forEach { area ->
                InfoLine("区域", "${area.name}${area.maxWaveHeight?.let { " · 浪高 $it m" } ?: ""}")
            }
            if (alert.areas.size > 3) {
                Text("另有 ${alert.areas.size - 3} 个区域…", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            alert.announceTime?.let {
                Spacer(Modifier.height(6.dp))
                Text("发布：$it", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text("$label：", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

/** 级别配色：0=解除(灰) 1=预报(蓝) 2=注意报(黄) 3=警报(橙) 4=大警报(红)。 */
private fun levelColor(level: Int, cancelled: Boolean): Color {
    if (cancelled) return Color(0xFF9E9E9E)
    return when (level) {
        4 -> Color(0xFFD32F2F)
        3 -> Color(0xFFF57C00)
        2 -> Color(0xFFFBC02D)
        1 -> Color(0xFF1976D2)
        else -> Color(0xFF757575)
    }
}
