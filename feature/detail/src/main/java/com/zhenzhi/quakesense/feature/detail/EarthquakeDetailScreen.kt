package com.zhenzhi.quakesense.feature.detail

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.IntensityBadge
import com.zhenzhi.quakesense.core.designsystem.LoadingState
import com.zhenzhi.quakesense.core.designsystem.SectionCard
import com.zhenzhi.quakesense.core.network.model.Earthquake

@Composable
fun EarthquakeDetailRoute(
    viewModel: EarthquakeDetailViewModel,
    onBack: () -> Unit,
    onOpenMap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EarthquakeDetailScreen(
        state = state,
        onBack = onBack,
        onOpenMap = onOpenMap,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarthquakeDetailScreen(
    state: EarthquakeDetailUiState,
    onBack: () -> Unit,
    onOpenMap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("地震详情") },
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
        when {
            state.isLoading -> LoadingState(
                message = "读取中…",
                modifier = Modifier.padding(innerPadding),
            )

            state.notFound || state.earthquake == null -> EmptyState(
                title = "找不到这条记录",
                description = "可能已被新数据覆盖，请返回列表刷新后重试。",
                actionLabel = "返回",
                onAction = onBack,
                modifier = Modifier.padding(innerPadding),
            )

            else -> DetailContent(
                earthquake = state.earthquake,
                onOpenMap = onOpenMap,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun DetailContent(
    earthquake: Earthquake,
    onOpenMap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        // ---------- 头部：震度 + 地点 ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IntensityBadge(intensity = earthquake.intensity, size = 88.dp, corner = 24.dp)
            Spacer(Modifier.width(18.dp))
            Column {
                Text(
                    text = earthquake.place,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${earthquake.intensity.displayName} · ${Formatters.magnitude(earthquake.magnitudeRaw)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---------- 关键参数 ----------
        SectionCard(title = "地震参数", icon = QuakeIcons.WaveMark) {
            InfoRow("震级", Formatters.magnitude(earthquake.magnitudeRaw), icon = QuakeIcons.Magnitude)
            Divider()
            InfoRow("深度", Formatters.depth(earthquake.depthRaw), icon = QuakeIcons.Depth)
            Divider()
            InfoRow(
                "最大${if (earthquake.source.name == "JMA") "震度" else "烈度"}",
                earthquake.intensity.displayName,
                icon = QuakeIcons.Epicenter,
            )
            Divider()
            InfoRow("震中坐标", Formatters.coordinate(earthquake.latitude, earthquake.longitude), icon = QuakeIcons.Location)
            if (earthquake.hasLocation) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onOpenMap(earthquake.id) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = QuakeIcons.Location,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("在地图中查看震中")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "时间", icon = QuakeIcons.Clock) {
            InfoRow("发震时刻", TimeFormats.toDisplayFull(earthquake.originTime), icon = QuakeIcons.Clock)
            Divider()
            InfoRow("发布时刻", TimeFormats.toDisplayFull(earthquake.reportTime), icon = QuakeIcons.Clock)
        }

        Spacer(Modifier.height(12.dp))

        SectionCard(title = "数据来源", icon = QuakeIcons.Shield) {
            InfoRow("发布机构", earthquake.source.displayName, icon = QuakeIcons.Shield)
            Divider()
            InfoRow("事件编号", earthquake.eventId, icon = QuakeIcons.Info)
            Divider()
            InfoRow(
                "测定状态",
                if (earthquake.isReviewed) "已确认" else "自动测定（可能修订）",
                icon = QuakeIcons.Check,
            )
        }

        if (earthquake.info.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            SectionCard(title = "官方说明", icon = QuakeIcons.Info) {
                Text(
                    text = earthquake.info,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "本页面信息来自 Wolfx Open API 转发的官方数据，仅供参考，请以官方发布为准。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String, icon: ImageVector? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(9.dp))
        }
        // weight(1f) 取代 SpaceBetween：加了图标之后两端分布会把图标和标签拉开
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, thickness = 0.5.dp)
    }
}
