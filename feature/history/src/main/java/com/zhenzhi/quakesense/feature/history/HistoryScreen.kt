package com.zhenzhi.quakesense.feature.history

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.EmptyWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.IntensityBadge
import com.zhenzhi.quakesense.core.designsystem.PrimaryButton
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard
import com.zhenzhi.quakesense.core.network.model.Earthquake

/** 历史查询入口（有状态） */
@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryScreen(
        state = state,
        onBack = onBack,
        onStartChange = viewModel::onStartChange,
        onEndChange = viewModel::onEndChange,
        onMinMagnitudeChange = viewModel::onMinMagnitudeChange,
        onRecentDays = viewModel::applyRecentDays,
        onSearch = viewModel::search,
        onDismissError = viewModel::dismissError,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onBack: () -> Unit,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onMinMagnitudeChange: (String) -> Unit,
    onRecentDays: (Long) -> Unit,
    onSearch: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("历史地震查询", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconActionButton(icon = QuakeIcons.ArrowBack, contentDescription = "返回", onClick = onBack)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            item {
                SectionCard(title = "查询条件", icon = QuakeIcons.Clock) {
                    Text(
                        text = "按时间段查询 USGS 全球历史地震（M4.5+ 数据源，免鉴权）。结果仅本次展示，不写入本地缓存。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7L, 30L, 90L).forEach { days ->
                            FilterChip(
                                selected = false,
                                onClick = { onRecentDays(days) },
                                label = { Text("近 $days 天") },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.form.startText,
                        onValueChange = onStartChange,
                        label = { Text("开始日期") },
                        placeholder = { Text("yyyy-MM-dd") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.form.endText,
                        onValueChange = onEndChange,
                        label = { Text("结束日期") },
                        placeholder = { Text("yyyy-MM-dd") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.form.minMagnitudeText,
                        onValueChange = onMinMagnitudeChange,
                        label = { Text("最小震级") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton(
                            text = if (state.isLoading) "查询中…" else "查询",
                            onClick = onSearch,
                            icon = QuakeIcons.Clock,
                            enabled = !state.isLoading,
                        )
                        if (state.isLoading) {
                            Spacer(Modifier.width(12.dp))
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (state.hasError) {
                item {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (state.searched && !state.isLoading && !state.hasError) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = state.resultNote,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (state.items.isEmpty()) {
                    item {
                        EmptyState(
                            title = "该时间段暂无符合条件的地震",
                            description = "试试放宽时间范围或降低最小震级。",
                            illustration = { EmptyWaveIllustration() },
                        )
                    }
                } else {
                    items(items = state.items, key = { it.id }) { quake ->
                        HistoryRow(quake = quake)
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 78.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(quake: Earthquake) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IntensityBadge(intensity = quake.intensity, size = 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = quake.place,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${Formatters.magnitude(quake.magnitudeRaw)} · ${Formatters.depth(quake.depthRaw)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = TimeFormats.toDisplayFull(quake.originTime),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
