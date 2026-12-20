package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.data.AggregateAlertBus
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.SourceCategory

/**
 * 数据源管理页（v0.2.0）。
 *
 * 覆盖全部 11 个旧源 + 新增聚合源（共 50+），按「地震情报 / 紧急预警 / 海啸预警」分组，
 * 支持搜索、逐源开关、显示聚合通道连接状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceManagerScreen(
    enabledSources: Set<QuakeSource>,
    onToggleSource: (QuakeSource, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val connection by AggregateAlertBus.connection.collectAsStateWithLifecycle()
    // 两条聚合通道任意一条连通即视为聚合可用
    val aggregateConnected = connection.values.any { it }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("数据源管理", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            val enabledCount = enabledSources.size
            Text(
                "已开启 $enabledCount / ${QuakeSource.entries.size} 个数据源 · 聚合通道自动去重",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索台网 / 地区") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))

            val groups = buildGroups(query)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                groups.forEach { (category, sources) ->
                    item {
                        Text(
                            categoryTitle(category),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(sources, key = { it.name }) { source ->
                        SourceSwitchRow(
                            source = source,
                            checked = source in enabledSources,
                            aggregateConnected = aggregateConnected,
                            onToggle = { onToggleSource(source, it) },
                        )
                    }
                }
                if (groups.isEmpty()) {
                    item {
                        Text("没有匹配的数据源", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}

/** 按分类分组并搜索（纯函数，便于单测）。 */
internal fun buildGroups(query: String): List<Pair<SourceCategory, List<QuakeSource>>> {
    val q = query.trim().lowercase()
    return SourceCategory.entries.mapNotNull { category ->
        val sources = QuakeSource.entries.filter { source ->
            source.category == category &&
                (q.isBlank() || source.displayName.lowercase().contains(q) ||
                    source.shortName.lowercase().contains(q) || source.name.lowercase().contains(q))
        }
        if (sources.isEmpty()) null else category to sources
    }
}

private fun categoryTitle(category: SourceCategory) = when (category) {
    SourceCategory.INFO -> "地震情报（列表 / 地图 / 统计）"
    SourceCategory.EEW -> "紧急地震速报（全屏预警）"
    SourceCategory.TSUNAMI -> "海啸预警"
}

@Composable
private fun SourceSwitchRow(
    source: QuakeSource,
    checked: Boolean,
    aggregateConnected: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(source.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                val status = when {
                    !source.aggregateOnly -> "独立直连"
                    aggregateConnected -> "聚合通道 · 已连接"
                    else -> "聚合通道 · 重连中"
                }
                Text(status, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onToggle)
        }
    }
}
