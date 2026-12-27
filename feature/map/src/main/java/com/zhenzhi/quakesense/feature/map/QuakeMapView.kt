package com.zhenzhi.quakesense.feature.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.DeviceProfile
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 *
 * 性能要点（v0.0.5 卡顿优化）：
 *  1. 底图换高德瓦片（[AmapTileSource]），境内可加载，不再反复重试失败请求
 *  2. 震中坐标经 [CoordTransform] 转 GCJ-02，与高德底图对齐
 *  3. Marker 数量按设备分级封顶（低配 120 / 正常 200），避免几百个 View 拖垮列表
 *  4. Bitmap 生成走 [QuakeMarker] 缓存 + 后台线程，不在主线程逐个创建
 *  5. AndroidView 用 key，确保 MapView 只创建一次，不随重组重建
 */
@Composable
internal fun QuakeMapView(
    earthquakes: List<Earthquake>,
    focusedQuakeId: String?,
    userLocation: UserLocation?,
    onMarkerClick: (Earthquake) -> Unit,
    /** 波前参考震中（选中/聚焦/最新一条），null 表示不画 P/S 波 */
    waveOrigin: Earthquake? = null,
    waveFrontEnabled: Boolean = false,
    /** 每秒递增的时钟 tick，仅用于驱动波前重绘，不重建 Marker */
    clockTick: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 必须在 new MapView 之前配置好 UA 与缓存目录，否则 osmdroid 会抛配置异常。
    // v0.1.5：配置只做一次，之前放在组合体内每次重组都会重复写 SharedPreferences。
    val mapView = remember {
        MapConfig.configure(context)
        MapView(context)
    }
    val lastFocused = remember { mutableStateOf<String?>(null) }
    val lowRam = remember { DeviceProfile.from(context).isLowRam }
    // 低端机收紧到 60 个（osmdroid 每帧都要遍历绘制所有 Marker），正常机 150
    val maxMarkers = if (lowRam) 60 else 150

    // 生命周期对齐：页面进入组合时恢复地图，移除时暂停（省电、防止后台拉取瓦片）
    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause() }
    }

    // 一次性初始化底图。高德矢量瓦片（GCJ-02）。
    LaunchedEffect(Unit) {
        runCatching {
            mapView.setTileSource(AmapTileSource)
            mapView.setMultiTouchControls(true)
            // v0.1.5：关闭世界地图横向/纵向重复绘制，减少 3×3 平铺瓦片带来的多余 overdraw
            mapView.isHorizontalMapRepetitionEnabled = false
            mapView.isVerticalMapRepetitionEnabled = false
            // 中心点也转成 GCJ-02，与底图同一坐标系
            val (clat, clon) = CoordTransform.wgs84ToGcj02(DEFAULT_LAT, DEFAULT_LON)
            mapView.controller.setZoom(DEFAULT_ZOOM)
            mapView.controller.setCenter(GeoPoint(clat, clon))
        }.onFailure { t ->
            AppLog.w("地图初始化失败：${t.message}")
        }
    }

    // v0.2.4 性能：震中层与定位层拆成两个独立 Overlay ——
    // 点「重新定位」或定位异步回来时只重建 1 个定位点，不再把 150 个震中 Marker 全部重绘。
    // Bitmap 生成仍在 IO 线程，主线程只负责替换对应层 + invalidate。
    LaunchedEffect(earthquakes) {
        val selected = earthquakes.take(maxMarkers)
        val items = withContext(Dispatchers.IO) {
            selected.map { quake ->
                val (gLat, gLon) = CoordTransform.wgs84ToGcj02(quake.latitude!!, quake.longitude!!)
                OverlayItem(quake.place, quake.id, GeoPoint(gLat, gLon))
                    .apply { setMarker(QuakeMarker.create(context, quake)) }
            }
        }
        mapView.overlays.toList()
            .filterIsInstance<ItemizedIconOverlay<OverlayItem>>()
            .filter { it !is UserLocationOverlay }
            .forEach { mapView.overlays.remove(it) }
        val listener = object : ItemizedIconOverlay.OnItemGestureListener<OverlayItem> {
            override fun onItemSingleTapUp(index: Int, item: OverlayItem): Boolean {
                // snippet 里存的是地震 id，反查回领域对象后交给 Compose 层处理
                selected.firstOrNull { it.id == item.snippet }?.let(onMarkerClick)
                return true
            }
            override fun onItemLongPress(index: Int, item: OverlayItem): Boolean = false
        }
        mapView.overlays.add(ItemizedIconOverlay(context, items, listener))
        mapView.invalidate()
        AppLog.d("地图震中标记已更新：${items.size} 个")
    }

    // 定位层独立更新：系统精确定位或 IP 粗定位转 GCJ-02 后上图，点击不弹地震详情
    LaunchedEffect(userLocation) {
        mapView.overlays.toList()
            .filterIsInstance<UserLocationOverlay>()
            .forEach { mapView.overlays.remove(it) }
        val item = withContext(Dispatchers.IO) {
            userLocation?.takeIf { it.hasCoordinate }?.let { loc ->
                val (gLat, gLon) = CoordTransform.wgs84ToGcj02(loc.latitude!!, loc.longitude!!)
                OverlayItem("我的位置（${loc.accuracyLabel}）", USER_MARKER_SNIPPET, GeoPoint(gLat, gLon))
                    .apply { setMarker(QuakeMarker.createUserLocation(context)) }
            }
        }
        if (item != null) {
            val listener = object : ItemizedIconOverlay.OnItemGestureListener<OverlayItem> {
                override fun onItemSingleTapUp(index: Int, p1: OverlayItem): Boolean = true
                override fun onItemLongPress(index: Int, p1: OverlayItem): Boolean = false
            }
            mapView.overlays.add(UserLocationOverlay(context, listOf(item), listener))
            mapView.invalidate()
        }
    }

    // P/S 波前图层（v0.2.4）：独立 effect，只在参考震中/开关/定位变化时重建一层 Overlay，
    // 每秒的 clockTick 只触发 mapView.invalidate() 重绘，绝不重建 Marker 或触发 Compose 重组。
    LaunchedEffect(waveOrigin, waveFrontEnabled, userLocation) {
        mapView.overlays.toList()
            .filterIsInstance<WaveFrontOverlay>()
            .forEach { mapView.overlays.remove(it) }
        val origin = waveOrigin?.takeIf { it.hasLocation }
        val originMs = origin?.originTime?.toEpochMilli()
        if (waveFrontEnabled && origin != null && originMs != null) {
            val (gLat, gLon) = CoordTransform.wgs84ToGcj02(origin.latitude!!, origin.longitude!!)
            val userPoint = userLocation?.takeIf { it.hasCoordinate }?.let { loc ->
                val (uLat, uLon) = CoordTransform.wgs84ToGcj02(loc.latitude!!, loc.longitude!!)
                GeoPoint(uLat, uLon)
            }
            mapView.overlays.add(WaveFrontOverlay(GeoPoint(gLat, gLon), originMs, userPoint))
        }
        mapView.invalidate()
    }
    LaunchedEffect(clockTick) {
        if (waveFrontEnabled && waveOrigin?.hasLocation == true) mapView.invalidate()
    }

    // 从详情页跳进来时带 id：定位到该震中并自动弹出信息卡。
    // 用 lastFocused 去重，防止数据刷新（列表重吐）导致反复弹卡。
    LaunchedEffect(focusedQuakeId, earthquakes) {
        val id = focusedQuakeId ?: return@LaunchedEffect
        if (lastFocused.value == id) return@LaunchedEffect
        val quake = earthquakes.firstOrNull { it.id == id } ?: return@LaunchedEffect
        runCatching {
            val (gLat, gLon) = CoordTransform.wgs84ToGcj02(quake.latitude!!, quake.longitude!!)
            mapView.controller.setCenter(GeoPoint(gLat, gLon))
            mapView.controller.setZoom(FOCUS_ZOOM)
        }.onFailure { t -> AppLog.w("地图定位失败：${t.message}") }
        lastFocused.value = id
        onMarkerClick(quake)
    }

    AndroidView(factory = { mapView }, modifier = modifier, update = { /* MapView 靠 effect 驱动，无需 update */ })
}

// 视野中心定在中国东部~日本一带（WGS84），覆盖 CENC 与 JMA 两个主要数据源
private const val DEFAULT_LAT = 32.0
private const val DEFAULT_LON = 122.0
private const val DEFAULT_ZOOM = 4.2
private const val FOCUS_ZOOM = 7.0
/** 用户定位点的 snippet 标记，避免与地震 id 混淆 */
private const val USER_MARKER_SNIPPET = "__user_location__"

/** 定位点专用 Overlay 子类，仅用于与震中层区分，实现增量刷新 */
private class UserLocationOverlay(
    context: android.content.Context,
    items: List<OverlayItem>,
    listener: ItemizedIconOverlay.OnItemGestureListener<OverlayItem>,
) : ItemizedIconOverlay<OverlayItem>(context, items, listener)
