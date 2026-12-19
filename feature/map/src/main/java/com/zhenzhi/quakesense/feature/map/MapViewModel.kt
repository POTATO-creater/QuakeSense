package com.zhenzhi.quakesense.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 地图页状态：只从 Repository 读，不碰 Retrofit / Room（架构硬规则）。
 *
 * 地图和列表共用同一份 Room 缓存数据流——所以地图上的震中点与列表条目永远一致，
 * 不会出现「列表有、地图没有」的诡异情况。无坐标的记录（接口偶尔给空经纬度）直接过滤掉。
 *
 * 用户位置与标准时间也经 Repository 获取（不直接调网络层），保持"feature 只依赖 data 层"的边界：
 *  - 用户位置 [userLocation]：进入页面加载一次，IP 粗定位，非 GPS
 *  - 标准时间 [clock]：独立的 [ServerClock] 实例，每秒 tick，单独被时间条 collect，
 *    不污染地震列表 state（避免每秒重组导致地图卡顿，见 v0.0.5 卡顿优化）
 */
class MapViewModel(
    repository: EarthquakeRepository,
) : ViewModel() {

    val uiState: StateFlow<MapUiState> = repository
        // 地图要的是"全量已知震中"，不是列表那个按设备分级截断的条数。
        // 低端机缓存本来就只有 3 天，500 条上限足够，且能防止极端情况下一次性塞太多 Marker。
        .observeEarthquakes(limit = MAX_MARKERS)
        .map { all ->
            val located = all.filter { it.hasLocation }
            MapUiState(earthquakes = located, isEmpty = located.isEmpty())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = MapUiState(),
        )

    private val _userLocation = kotlinx.coroutines.flow.MutableStateFlow<UserLocation?>(null)
    val userLocation: StateFlow<UserLocation?> = _userLocation

    /** 标准时钟（独立于地震列表 state） */
    val clock: ServerClock = ServerClock(repository, viewModelScope)

    init {
        // 进入地图页加载一次用户位置（IP 粗定位）。失败时保持 null，UI 优雅降级。
        viewModelScope.launch {
            when (val result = repository.fetchUserLocation()) {
                is ApiResult.Success -> _userLocation.value = result.data
                is ApiResult.Failure -> Unit // 定位失败不影响地图主功能
            }
        }
        clock.start()
    }

    /** 点时间条重新校准标准时间 */
    fun recalibrateClock() = clock.recalibrate()

    companion object {
        private const val MAX_MARKERS = 500
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

data class MapUiState(
    /** 有有效坐标、可上图的地震，按时间倒序（来自 Repository） */
    val earthquakes: List<Earthquake> = emptyList(),
    val isEmpty: Boolean = false,
)
