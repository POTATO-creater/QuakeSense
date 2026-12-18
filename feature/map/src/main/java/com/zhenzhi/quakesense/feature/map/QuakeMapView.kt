package com.zhenzhi.quakesense.feature.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.Earthquake
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.ItemizedIconOverlay
import org.osmdroid.views.overlay.OverlayItem

/**
 * osmdroid 地图的 Compose 桥接层。
 *
 * 设计原则：**Compose 管状态，osmdroid 只管渲染**。
 *  - 数据（震中列表）从 [MapViewModel] 以 StateFlow 流进来
 *  - 这里的 LaunchedEffect 负责把列表翻译成 Overlay，MapView 本身记住即可
 *  - 点击 Marker 通过 [onMarkerClick] 回调把「选中了谁」交回 Compose 层弹信息卡
 * 这样地图 View 不持有业务状态，旋转屏幕/页面重建都不会丢选中态。
 */
@Composable
internal fun QuakeMapView(
    earthquakes: List<Earthquake>,
    focusedQuakeId: String?,
    onMarkerClick: (Earthquake) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 必须在 new MapView 之前配置好 UA 与缓存目录，否则 osmdroid 会抛配置异常
    MapConfig.configure(context)

    val mapView = remember { MapView(context) }
    val lastFocused = remember { mutableStateOf<String?>(null) }

    // 生命周期对齐：页面进入组合时恢复地图，移除时暂停（省电、防止后台拉取瓦片）
    androidx.compose.runtime.DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause() }
    }

    // 一次性初始化底图。默认 OSM (WGS84)，与 Wolfx 原始经纬度同坐标系，无需偏移换算。
    LaunchedEffect(Unit) {
        runCatching {
            mapView.setTileSource(TileSourceFactory.DEFAULT_TILE_SOURCE)
            mapView.setMultiTouchControls(true)
            mapView.controller.setZoom(DEFAULT_ZOOM)
            mapView.controller.setCenter(GeoPoint(DEFAULT_LAT, DEFAULT_LON))
        }.onFailure { t ->
            AppLog.w("地图初始化失败：${t.message}")
        }
    }

    // 数据变化 → 重建 Marker 层。先移除旧的，避免多次进入页面时标记叠加。
    LaunchedEffect(earthquakes) {
        mapView.overlays.toList()
            .filterIsInstance<ItemizedIconOverlay<OverlayItem>>()
            .forEach { mapView.overlays.remove(it) }

        val items = earthquakes.map { quake ->
            OverlayItem(quake.place, quake.id, GeoPoint(quake.latitude!!, quake.longitude!!))
                .apply { setMarker(QuakeMarker.create(context, quake)) }
        }

        val listener = object : ItemizedIconOverlay.OnItemGestureListener<OverlayItem> {
            override fun onItemSingleTapUp(index: Int, item: OverlayItem): Boolean {
                // snippet 里存的是地震 id，反查回领域对象后交给 Compose 层处理
                earthquakes.firstOrNull { it.id == item.snippet }?.let(onMarkerClick)
                return true
            }

            override fun onItemLongPress(index: Int, item: OverlayItem): Boolean = false
        }

        mapView.overlays.add(ItemizedIconOverlay(context, items, listener))
        mapView.invalidate()
        AppLog.d("地图标记已更新：${items.size} 个震中")
    }

    // 从详情页跳进来时带 id：定位到该震中并自动弹出信息卡。
    // 用 lastFocused 去重，防止数据刷新（列表重吐）导致反复弹卡。
    LaunchedEffect(focusedQuakeId, earthquakes) {
        val id = focusedQuakeId ?: return@LaunchedEffect
        if (lastFocused.value == id) return@LaunchedEffect
        val quake = earthquakes.firstOrNull { it.id == id } ?: return@LaunchedEffect
        runCatching {
            mapView.controller.setCenter(GeoPoint(quake.latitude!!, quake.longitude!!))
            mapView.controller.setZoom(FOCUS_ZOOM)
        }.onFailure { t -> AppLog.w("地图定位失败：${t.message}") }
        lastFocused.value = id
        onMarkerClick(quake)
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

// 视野中心定在中国东部~日本一带，覆盖 CENC 与 JMA 两个主要数据源
private const val DEFAULT_LAT = 32.0
private const val DEFAULT_LON = 122.0
private const val DEFAULT_ZOOM = 4.2
private const val FOCUS_ZOOM = 7.0
