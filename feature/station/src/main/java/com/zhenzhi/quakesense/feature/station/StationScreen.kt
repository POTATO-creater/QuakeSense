package com.zhenzhi.quakesense.feature.station

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.EmptyState
import com.zhenzhi.quakesense.core.designsystem.ErrorWaveIllustration
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.IntensityBadge
import com.zhenzhi.quakesense.core.designsystem.LoadingState
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.seisjs.StationConnection
import com.zhenzhi.quakesense.core.seisjs.StationObservation

/**
 * 测站监测入口（有状态）：把 ViewModel 与 UI 接起来。
 * 用 DisposableEffect 驱动连接生命周期——进入页面连、离开页面断。
 */
@Composable
fun StationRoute(
    viewModel: StationViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val feltCount by viewModel.feltCount.collectAsStateWithLifecycle()

    androidx.compose.runtime.DisposableEffect(Unit) {
        viewModel.onPageStart()
        onDispose { viewModel.onPageStop() }
    }

    StationScreen(
        uiState = uiState,
        connection = connection,
        filter = filter,
        query = query,
        totalCount = totalCount,
        feltCount = feltCount,
        onBack = onBack,
        onFilterChange = viewModel::setFilter,
        onQueryChange = viewModel::setQuery,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationScreen(
    uiState: StationUiState,
    connection: StationConnection,
    filter: StationFilter,
    query: String,
    totalCount: Int,
    feltCount: Int,
    onBack: () -> Unit,
    onFilterChange: (StationFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf<StationObservation?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("测站监测", fontWeight = FontWeight.Bold)
                        Text(
                            text = "SeisJS 实时观测 · ${connection.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(QuakeIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (connection == StationConnection.RECONNECTING || connection == StationConnection.FAILED) {
                        IconActionButton(icon = QuakeIcons.Refresh, contentDescription = "重新连接", onClick = onRetry)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            // 统计条
            StationStats(totalCount = totalCount, feltCount = feltCount, connection = connection)

            // 筛选 chip
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StationFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { onFilterChange(option) },
                        label = { Text(option.label) },
                    )
                }
            }

            // 搜索框
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text("搜索测站名称或 UUID") },
                singleLine = true,
                leadingIcon = { Icon(QuakeIcons.Location, contentDescription = null) },
            )

            Spacer(Modifier.height(8.dp))

            // 内容区
            Box(Modifier.fillMaxSize()) {
                when {
                    uiState.stations.isNotEmpty() -> {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 16.dp,
                                vertical = 8.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(uiState.stations, key = { it.id }) { station ->
                                StationCard(station = station, onClick = { selected = station })
                            }
                        }
                    }
                    connection == StationConnection.CONNECTING && !uiState.hasData -> {
                        LoadingState("正在连接测站网络…")
                    }
                    connection == StationConnection.FAILED -> {
                        EmptyState(
                            illustration = { ErrorWaveIllustration() },
                            title = "连接失败",
                            description = "无法连接测站服务，请检查网络后重试",
                            actionLabel = "重试",
                            onAction = onRetry,
                        )
                    }
                    uiState.isFiltering -> {
                        EmptyState(
                            illustration = { ErrorWaveIllustration() },
                            title = "没有匹配的测站",
                            description = "试试切换筛选条件或清空搜索词",
                        )
                    }
                    else -> {
                        LoadingState("等待测站数据…")
                    }
                }
            }
        }
    }

    selected?.let { station ->
        StationDetailDialog(station = station, onDismiss = { selected = null })
    }
}

@Composable
private fun StationStats(totalCount: Int, feltCount: Int, connection: StationConnection) {
    val dotColor = when (connection) {
        StationConnection.CONNECTED -> Color(0xFF4ADE80)
        StationConnection.CONNECTING, StationConnection.RECONNECTING -> Color(0xFFFACC15)
        StationConnection.FAILED -> Color(0xFFEF4444)
        StationConnection.IDLE -> Color(0xFF9CA3AF)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(50))
                .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Text("在线 ${totalCount} 站", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(16.dp))
        Text(
            "有震感 $feltCount 站",
            style = MaterialTheme.typography.bodyMedium,
            color = if (feltCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StationCard(station: StationObservation, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IntensityBadge(intensity = station.maxShindo, size = 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = station.region.ifBlank { "未命名测站" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append("PGA ${fmt(station.pga)} Gal")
                    append(" · PGV ${fmt(station.pgv)} cm/s")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = buildString {
                    append("最大震度 ${station.maxShindo.shortLabel}")
                    if (station.maxIntensity.level > 0) append(" · 烈度${station.maxIntensity.shortLabel}")
                    if (!station.hasPublicLocation) append(" · 位置不公开")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = TimeFormats.toRelative(TimeFormats.parseCenc(station.observedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationDetailDialog(station: StationObservation, onDismiss: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IntensityBadge(intensity = station.maxShindo, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(station.region.ifBlank { "未命名测站" }, fontWeight = FontWeight.Bold)
                        Text(
                            "观测 ${station.observedAt}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                DetailRow("测站 UUID", station.id)
                DetailRow("当前震度（JMA）", station.shindo.displayName)
                DetailRow("最大震度（JMA）", station.maxShindo.displayName)
                DetailRow("当前烈度（CSIS）", station.intensity.displayName)
                DetailRow("最大烈度（CSIS）", station.maxIntensity.displayName)
                DetailRow("PGA（合成）", "${fmt(station.pga)} cm/s²")
                DetailRow("PGV（合成）", "${fmt(station.pgv)} cm/s")
                DetailRow("PGD（合成）", "${fmt(station.pgd)} cm")
                station.calcShindo?.let { DetailRow("计测震度", fmt(it)) }
                station.lpgm?.let { DetailRow("长周期等级 LPGM", it.toString()) }
                station.sva30?.let { DetailRow("Sva30", "${fmt(it)} cm/s") }
                DetailRow("位置", if (station.hasPublicLocation) "${fmt(station.latitude)}, ${fmt(station.longitude)}" else "不公开")
                DetailRow("SeisJS 版本", station.version?.toString() ?: "未知")
                if (station.errorCodes.isNotEmpty()) {
                    DetailRow("错误代码", station.errorCodes.joinToString(","))
                }
                DetailRow("服务端生成", station.serverCreatedAt)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("关闭")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

private fun fmt(value: Double): String = when {
    value == 0.0 -> "0"
    kotlin.math.abs(value) >= 100 -> String.format("%.0f", value)
    kotlin.math.abs(value) >= 1 -> String.format("%.2f", value)
    else -> String.format("%.4f", value)
}
