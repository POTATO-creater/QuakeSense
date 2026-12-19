package com.zhenzhi.quakesense.feature.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.EmptyWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.IntensityBadge
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.UserLocation

/**
 * 地图页入口（有状态）。
 *
 * @param focusedQuakeId 从详情页「在地图中查看」跳转时带的地震 id；为空表示从列表入口进入的总览。
 */
@Composable
fun MapRoute(
    viewModel: MapViewModel,
    onBack: () -> Unit,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusedQuakeId: String? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    // 时钟单独 collect：每秒只重组时间条，不触发地图 Marker 重建
    val clock by viewModel.clock.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Earthquake?>(null) }

    MapScreen(
        state = state,
        userLocation = userLocation,
        clock = clock,
        selected = selected,
        focusedQuakeId = focusedQuakeId,
        onSelect = { selected = it },
        onDismiss = { selected = null },
        onBack = onBack,
        onItemClick = onItemClick,
        onRecalibrateClock = viewModel::recalibrateClock,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreen(
    state: MapUiState,
    userLocation: UserLocation?,
    clock: ClockState,
    selected: Earthquake?,
    focusedQuakeId: String?,
    onSelect: (Earthquake) -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onItemClick: (String) -> Unit,
    onRecalibrateClock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("震中地图", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (state.isEmpty) "暂无带坐标的记录" else "共 ${state.earthquakes.size} 个震中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconActionButton(
                        icon = QuakeIcons.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            // 标准时间条（每秒独立刷新，不影响地图）
            StandardTimeBar(clock = clock, onRecalibrate = onRecalibrateClock)

            Box(Modifier.fillMaxSize()) {
                // 没有任何震中且也没有定位时，才显示空态；有定位时仍渲染地图让用户看到自己
                if (state.isEmpty && userLocation?.hasCoordinate != true) {
                    EmptyState(
                        title = "暂无可显示的震中",
                        description = "当前缓存的记录没有有效经纬度，或还没有同步数据。请回到列表下拉刷新后重试。",
                        illustration = { EmptyWaveIllustration() },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    QuakeMapView(
                        earthquakes = state.earthquakes,
                        focusedQuakeId = focusedQuakeId,
                        userLocation = userLocation,
                        onMarkerClick = onSelect,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (selected != null) {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            QuakeInfoSheet(
                quake = selected,
                onOpenDetail = {
                    onDismiss()
                    onItemClick(selected.id)
                },
            )
        }
    }
}

@Composable
private fun QuakeInfoSheet(quake: Earthquake, onOpenDetail: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IntensityBadge(intensity = quake.intensity, size = 48.dp, corner = 13.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = quake.place,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${quake.source.displayName} · ${TimeFormats.toRelative(quake.originTime)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoChip(label = "震级", value = Formatters.magnitude(quake.magnitudeRaw))
            InfoChip(label = "深度", value = Formatters.depth(quake.depthRaw))
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "震中坐标：${Formatters.coordinate(quake.latitude, quake.longitude)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(20.dp))

        Button(onClick = onOpenDetail, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = QuakeIcons.Info,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("查看完整详情")
        }
    }
}

/**
 * 标准时间条：显示北京时间(CST)与日本时间(JST)，点一下重新校准。
 * 数据来源 Wolfx ntp.json，服务器校准后本地走秒；断网时用最后校准值继续走。
 */
@Composable
private fun StandardTimeBar(clock: ClockState, onRecalibrate: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onRecalibrate)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QuakeIcons.Clock,
            contentDescription = "标准时间",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "北京时间 ${clock.cstTime}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "${clock.cstDate} · 日本 ${clock.jstTime} · IP 定位精度有限",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = QuakeIcons.Refresh,
            contentDescription = "重新校准时间",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun RowScope.InfoChip(label: String, value: String) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}
