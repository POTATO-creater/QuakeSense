package com.zhenzhi.quakesense.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.EmptyWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard

/** 统计页入口（有状态） */
@Composable
fun StatsRoute(
    viewModel: StatsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.stats.collectAsStateWithLifecycle()
    StatsScreen(state = state, onBack = onBack, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: QuakeStats,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("地震统计", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconActionButton(icon = QuakeIcons.ArrowBack, contentDescription = "返回", onClick = onBack)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        if (!state.hasData) {
            EmptyState(
                title = "暂无统计数据",
                description = "回到列表下拉刷新同步地震数据后，再来查看统计。",
                illustration = { EmptyWaveIllustration() },
                modifier = Modifier.padding(innerPadding).fillMaxSize(),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // 概览
            SectionCard(title = "概览（当前已同步记录）", icon = QuakeIcons.Magnitude) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile("总次数", state.totalCount.toString(), Modifier.weight(1f))
                    StatTile(
                        "平均震级",
                        if (state.magnitudeSampleCount > 0) "M%.1f".format(state.averageMagnitude) else "M—",
                        Modifier.weight(1f),
                    )
                    StatTile(
                        "最大震级",
                        if (state.maxMagnitude > 0) "M%.1f".format(state.maxMagnitude) else "M—",
                        Modifier.weight(1f),
                    )
                }
                if (state.maxMagnitudePlace.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "最强：${state.maxMagnitudePlace}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.magnitudeSampleCount < state.totalCount) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "平均震级基于 ${state.magnitudeSampleCount} 条有震级数据的记录",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 近 7 天频次
            SectionCard(title = "近 7 天频次", icon = QuakeIcons.Clock) {
                BarChart(
                    items = state.dailyCounts.map { it.dayLabel to it.count },
                    description = state.dailyCounts.joinToString("，") { "${it.dayLabel} ${it.count} 次" },
                    barColor = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(12.dp))

            // 震级分布
            SectionCard(title = "震级分布", icon = QuakeIcons.Magnitude) {
                BarChart(
                    items = state.magnitudeBuckets.map { it.label to it.count },
                    description = state.magnitudeBuckets.joinToString("，") { "${it.label} ${it.count} 次" },
                    barColor = MaterialTheme.colorScheme.secondary,
                )
            }

            Spacer(Modifier.height(12.dp))

            // 来源占比
            SectionCard(title = "来源占比", icon = QuakeIcons.Shield) {
                state.sourceShares.forEach { share ->
                    SourceShareRow(share = share)
                    Spacer(Modifier.height(10.dp))
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 轻量柱状图：用 Box 按比例画柱子，不用 Canvas、不引第三方库。
 * 每根柱子有语义描述，TalkBack 能读出"X月X日 N 次"。
 */
@Composable
private fun BarChart(
    items: List<Pair<String, Int>>,
    description: String,
    barColor: Color,
) {
    val max = (items.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items.forEach { (label, value) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((value.toFloat() / max) * 100f).dp.coerceAtLeast(2.dp))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(barColor),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SourceShareRow(share: SourceShare) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = share.source.displayName,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "${share.count} 次 · ${"%.0f".format(share.percent)}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(share.percent / 100f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
