package com.zhenzhi.quakesense.feature.map

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.LocationMode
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
    val locationMode by viewModel.locationMode.collectAsStateWithLifecycle()
    val locationError by viewModel.locationError.collectAsStateWithLifecycle()
    // 时钟单独 collect：每秒只重组时间条，不触发地图 Marker 重建
    val clock by viewModel.clock.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Earthquake?>(null) }
    // 图例默认折叠，低端机也少一次持续绘制
    var legendExpanded by remember { mutableStateOf(false) }
    // v0.2.4：P/S 波前默认开启；用户可一键关掉以减少低端机绘制
    var waveFrontEnabled by remember { mutableStateOf(true) }

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        // 只要精确定位或粗略定位有一个给到，就重新定位（用户拒绝也不崩，Repository 会降级）
        if (grants.values.any { it }) viewModel.refreshLocation()
    }

    fun requestLocationPermission() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    // 用户选了系统定位却没授权 → 进页面主动弹一次系统授权框。
    // key 用 locationMode，切换模式/首次进入才触发，重组不会重复弹。
    androidx.compose.runtime.LaunchedEffect(locationMode) {
        if (locationMode == LocationMode.SYSTEM && !hasLocationPermission()) {
            requestLocationPermission()
        }
    }

    // 波前参考震中优先级：用户点击的震中 > 从详情页聚焦的震中 > 最新一条有坐标的地震
    val waveOrigin = selected
        ?: focusedQuakeId?.let { id -> state.earthquakes.firstOrNull { it.id == id } }
        ?: state.earthquakes.firstOrNull()

    MapScreen(
        state = state,
        userLocation = userLocation,
        locationMode = locationMode,
        locationError = locationError,
        clock = clock,
        selected = selected,
        focusedQuakeId = focusedQuakeId,
        waveOrigin = waveOrigin,
        waveFrontEnabled = waveFrontEnabled,
        onToggleWaveFront = { waveFrontEnabled = !waveFrontEnabled },
        onSelect = { selected = it },
        onDismiss = { selected = null },
        onBack = onBack,
        onItemClick = onItemClick,
        onRecalibrateClock = viewModel::recalibrateClock,
        onRefreshLocation = viewModel::refreshLocation,
        onRequestLocationPermission = ::requestLocationPermission,
        hasLocationPermission = ::hasLocationPermission,
        legendExpanded = legendExpanded,
        onToggleLegend = { legendExpanded = !legendExpanded },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreen(
    state: MapUiState,
    userLocation: UserLocation?,
    locationMode: LocationMode,
    locationError: ApiError?,
    clock: ClockState,
    selected: Earthquake?,
    focusedQuakeId: String?,
    waveOrigin: Earthquake?,
    waveFrontEnabled: Boolean,
    onToggleWaveFront: () -> Unit,
    onSelect: (Earthquake) -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onItemClick: (String) -> Unit,
    onRecalibrateClock: () -> Unit,
    onRefreshLocation: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    hasLocationPermission: () -> Boolean,
    legendExpanded: Boolean,
    onToggleLegend: () -> Unit,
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            // 标准时间条（每秒独立刷新，不影响地图）
            StandardTimeBar(clock = clock, onRecalibrate = onRecalibrateClock)

            // 定位状态条：显示当前定位来源/精度，权限被拒时给一键授权入口
            LocationStatusStrip(
                location = userLocation,
                mode = locationMode,
                error = locationError,
                hasPermission = hasLocationPermission(),
                onRefresh = onRefreshLocation,
                onGrant = onRequestLocationPermission,
            )

            // v0.2.4 修复：地图容器必须用 weight(1f) 而非 fillMaxSize()。
            // Column 给非 weight 子项的高度上限是无穷，fillMaxSize 会让地图撑破布局、
            // 把顶部标准时间条挤出可视区（必须滑动才看得见）。weight 才能把剩余空间正确分给地图。
            Box(Modifier.weight(1f).fillMaxWidth()) {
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
                        waveOrigin = waveOrigin,
                        waveFrontEnabled = waveFrontEnabled,
                        clockTick = clock.tick,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // P/S 波前开关：浮在地图左上角
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    WaveFrontToggle(enabled = waveFrontEnabled, onToggle = onToggleWaveFront)
                }

                // 震度/震级图例：浮在地图右下角，默认折叠
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) {
                    MapLegend(expanded = legendExpanded, onToggle = onToggleLegend)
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
                text = "${clock.cstDate} · 日本 ${clock.jstTime}",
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

/**
 * 定位状态条：如实告诉用户蓝点是"系统精确定位"还是"IP 粗略定位"。
 *
 * 三种情形：
 *  1. 权限被拒（PERMISSION_DENIED）→ 提示并给"去授权"按钮；
 *  2. 定位开关关闭（LOCATION_DISABLED）→ 提示去系统设置打开；
 *  3. 正常拿到位置 → 显示来源与精度，右侧"重新定位"按钮（IP 模式也用得上）。
 */
@Composable
private fun LocationStatusStrip(
    location: UserLocation?,
    mode: LocationMode,
    error: ApiError?,
    hasPermission: Boolean,
    onRefresh: () -> Unit,
    onGrant: () -> Unit,
) {
    // 系统定位模式但没授权：优先展示授权引导（Repository 也会返回 PERMISSION_DENIED）
    val needPermission = mode == LocationMode.SYSTEM &&
        (error == ApiError.PERMISSION_DENIED || !hasPermission)

    val (message, tint) = when {
        needPermission -> "系统定位未授权，点右侧开启以精确显示位置" to MaterialTheme.colorScheme.error
        error == ApiError.LOCATION_DISABLED -> "系统定位未开启，请在系统设置中打开位置服务" to MaterialTheme.colorScheme.error
        location != null -> "${location.accuracyLabel} · ${location.displayName}" to MaterialTheme.colorScheme.primary
        else -> "定位中…（${mode.label}）" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QuakeIcons.Epicenter,
            contentDescription = "定位状态",
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = if (needPermission) onGrant else onRefresh,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
        ) {
            Text(if (needPermission) "去授权" else "重新定位", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** P/S 波前开关：浮层按钮，显示两色含义，点一下切换显示 */
@Composable
private fun WaveFrontToggle(enabled: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "P/S 波 ${if (enabled) "开" else "关"}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
