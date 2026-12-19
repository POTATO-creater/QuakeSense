package com.zhenzhi.quakesense.feature.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.AccessibilityLabels
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.EmptyWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.ErrorWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.IntensityBadge
import com.zhenzhi.quakesense.core.designsystem.LoadingState
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.QuakeSenseTheme
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource

/**
 * 列表页入口（有状态）。
 * 只负责把 ViewModel 和回调接起来，具体 UI 在 [EarthquakeListScreen]，
 * 这样 Preview 和 UI 测试都不需要构造 ViewModel。
 */
@Composable
fun EarthquakeListRoute(
    viewModel: EarthquakeListViewModel,
    onItemClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EarthquakeListScreen(
        state = state,
        onRefresh = { viewModel.refresh() },
        onFilterChange = viewModel::setSourceFilter,
        onNearbyFilterChange = viewModel::setNearbyFilter,
        onItemClick = onItemClick,
        onOpenSettings = onOpenSettings,
        onOpenMap = onOpenMap,
        onOpenStations = onOpenStations,
        onOpenHistory = onOpenHistory,
        onOpenStats = onOpenStats,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarthquakeListScreen(
    state: EarthquakeListUiState,
    onRefresh: () -> Unit,
    onFilterChange: (QuakeSource?) -> Unit,
    onNearbyFilterChange: (Int) -> Unit,
    onItemClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 品牌标记：和启动图标是同一条波形折线
                        Icon(
                            imageVector = QuakeIcons.WaveMark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("震知", fontWeight = FontWeight.Bold)
                            Text(
                                text = buildString {
                                    append("共 ${state.totalCount} 条")
                                    state.lastUpdated?.let {
                                        append(" · ${TimeFormats.toRelative(it)}更新")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconActionButton(
                        icon = QuakeIcons.Clock,
                        contentDescription = "历史查询",
                        onClick = onOpenHistory,
                    )
                    IconActionButton(
                        icon = QuakeIcons.Chart,
                        contentDescription = "地震统计",
                        onClick = onOpenStats,
                    )
                    IconActionButton(
                        icon = QuakeIcons.Magnitude,
                        contentDescription = "测站监测",
                        onClick = onOpenStations,
                    )
                    IconActionButton(
                        icon = QuakeIcons.Location,
                        contentDescription = "震中地图",
                        onClick = onOpenMap,
                    )
                    if (state.isRefreshing) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        IconActionButton(
                            icon = QuakeIcons.Refresh,
                            contentDescription = "刷新",
                            onClick = onRefresh,
                        )
                    }
                    IconActionButton(
                        icon = QuakeIcons.Settings,
                        contentDescription = "设置",
                        onClick = onOpenSettings,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            SourceFilterRow(filter = state.filter, onSelect = onFilterChange, onNearby = onNearbyFilterChange)
            if (state.filter is ListFilter.Nearby) {
                NearbyDistanceRow(current = (state.filter as ListFilter.Nearby).maxKm, onSelect = onNearbyFilterChange)
            }

            if (state.hasError) {
                ErrorBanner(message = state.errorMessage!!)
            }

            when {
                state.isLoading -> LoadingState(message = "正在获取地震数据…")

                state.isEmpty -> EmptyState(
                    title = if (state.hasError) "加载失败" else "暂无地震记录",
                    description = if (state.hasError) {
                        "请检查网络连接后重试。已缓存的记录会在恢复网络后显示。"
                    } else {
                        "所选数据源近期没有地震记录，或数据尚未同步。"
                    },
                    actionLabel = "重新加载",
                    onAction = onRefresh,
                    illustration = if (state.hasError) {
                        { ErrorWaveIllustration() }
                    } else {
                        { EmptyWaveIllustration() }
                    },
                )

                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(items = state.items, key = { it.id }) { quake ->
                        EarthquakeRow(
                            quake = quake,
                            distanceKm = state.distanceByItem[quake.id],
                            onClick = { onItemClick(quake.id) },
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 78.dp),
                        )
                    }
                    item { DisclaimerFooter() }
                }
            }
        }
    }
}

/** 筛选 chip 的显示名：全部 + 各个台网，地方源与全球源用短名 */
private val FILTER_SOURCES = listOf(
    QuakeSource.CENC to "中国台网",
    QuakeSource.JMA to "日本气象厅",
    QuakeSource.USGS to "USGS",
    QuakeSource.EMSC to "EMSC",
    QuakeSource.CWA to "中国台湾",
    QuakeSource.HKO to "中国香港",
    QuakeSource.GEONET to "新西兰",
    QuakeSource.BMKG to "印尼",
    QuakeSource.SC to "四川",
    QuakeSource.FJ to "福建",
    QuakeSource.CQ to "重庆",
)

@Composable
private fun SourceFilterRow(
    filter: ListFilter,
    onSelect: (QuakeSource?) -> Unit,
    onNearby: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = filter is ListFilter.All,
            onClick = { onSelect(null) },
            label = { Text("全部") },
        )
        FilterChip(
            selected = filter is ListFilter.Nearby,
            onClick = { onNearby(200) },
            label = { Text("附近") },
        )
        FILTER_SOURCES.forEach { (source, label) ->
            FilterChip(
                selected = filter is ListFilter.BySource && filter.source == source,
                onClick = { onSelect(source) },
                label = { Text(label) },
            )
        }
    }
}

/** 附近筛选的距离档位 */
@Composable
private fun NearbyDistanceRow(current: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(100, 200, 500, 1000).forEach { km ->
            FilterChip(
                selected = current == km,
                onClick = { onSelect(km) },
                label = { Text("${km}km 内") },
            )
        }
    }
}

@Composable
private fun EarthquakeRow(quake: Earthquake, distanceKm: Double? = null, onClick: () -> Unit) {
    // TalkBack 一次读完一整条，而不是逐字段蹦碎片（v0.1.4 无障碍）
    val rowDescription = AccessibilityLabels.quakeRow(
        place = quake.place,
        intensityLabel = if (quake.intensity.isKnown) quake.intensity.displayName else "",
        magnitudeText = Formatters.magnitude(quake.magnitudeRaw),
        depthText = Formatters.depth(quake.depthRaw),
        sourceName = quake.source.displayName,
        timeText = TimeFormats.toRelative(quake.originTime),
        distanceKm = distanceKm?.toInt(),
        autoMeasured = !quake.isReviewed,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // clear 必须在 clickable 之前，这样 clickable 的 Button role 不被清除
            .clearAndSetSemantics { contentDescription = rowDescription }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IntensityBadge(intensity = quake.intensity, size = 50.dp)

        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = quake.place,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = Formatters.magnitude(quake.magnitudeRaw),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = " · ${Formatters.depth(quake.depthRaw)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = " · ${quake.source.shortName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (distanceKm != null) {
                    Text(
                        text = " · 距关注点 ${distanceKm.toInt()}km",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = TimeFormats.toRelative(quake.originTime),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!quake.isReviewed) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "自动测定",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QuakeIcons.Alert,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/**
 * 免责声明 —— 不是可选项。
 * 地震预警涉及人身安全，必须明确告知"以官方发布为准"，否则应用商店审核会驳回。
 */
@Composable
private fun DisclaimerFooter() {
    Column(Modifier.padding(20.dp)) {
        Text(
            text = "数据来自 Wolfx Open API（中国地震台网 / 日本气象厅）。" +
                "本应用为个人学习项目，预警信息仅供参考，请以官方发布为准。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EarthquakeRowPreview() {
    QuakeSenseTheme {
        EarthquakeRow(
            quake = Earthquake(
                id = "cenc:1",
                source = QuakeSource.CENC,
                eventId = "1",
                title = "地震情报",
                place = "四川省雅安市芦山县",
                magnitudeRaw = "4.2",
                magnitudeValue = 4.2,
                depthRaw = "14km",
                intensity = SeismicIntensity.fromCencIntensity("5"),
                latitude = 30.3,
                longitude = 103.0,
                originTime = null,
                reportTime = null,
            ),
            onClick = {},
        )
    }
}
