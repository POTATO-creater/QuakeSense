package com.zhenzhi.quakesense.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
 *  - 用户位置 [userLocation]：进入页面按设置里的 [LocationMode] 加载一次。
 *      SYSTEM 走安卓系统定位（GPS/网络），IP 走 geoip 粗定位；来源记录在 UserLocation.source。
 *  - 定位失败 [locationError]：权限被拒 / 定位开关关闭时返回对应错误码，UI 弹授权引导；
 *      其他失败 Repository 已自动降级 IP，不会走到这里。
 *  - 标准时间 [clock]：独立的 [ServerClock] 实例，每秒 tick，单独被时间条 collect，
 *    不污染地震列表 state（避免每秒重组导致地图卡顿，见 v0.0.5 卡顿优化）
 */
class MapViewModel(
    private val repository: EarthquakeRepository,
) : ViewModel() {

    val uiState: StateFlow<MapUiState> = repository
        // 地图要的是"全量已知震中"，不是列表那个按设备分级截断的条数。
        // 低端机缓存本来就只有 3 天，500 条上限足够，且能防止极端情况下一次性塞太多 Marker。
        .observeEarthquakes(limit = MAX_MARKERS)
        .map { all ->
            val located = all.filter { it.hasLocation }
            MapUiState(earthquakes = located, isEmpty = located.isEmpty())
        }
        // v0.2.4 性能：Room 重吐相同数据时不再触发地图 Marker 全量重建
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = MapUiState(),
        )

    private val _userLocation = MutableStateFlow<UserLocation?>(null)
    val userLocation: StateFlow<UserLocation?> = _userLocation

    /** 定位模式（进入页面时读取一次），供 UI 显示当前用的是哪种方式 */
    private val _locationMode = MutableStateFlow(LocationMode.SYSTEM)
    val locationMode: StateFlow<LocationMode> = _locationMode

    /**
     * 定位错误：仅权限被拒/定位开关关闭等非降级错误会进来。
     * UI 据此弹"去授权"提示；null 表示无错误或已降级成功。
     */
    private val _locationError = MutableStateFlow<ApiError?>(null)
    val locationError: StateFlow<ApiError?> = _locationError

    /** 标准时钟（独立于地震列表 state） */
    val clock: ServerClock = ServerClock(repository, viewModelScope)

    init {
        refreshLocation()
        clock.start()
    }

    /**
     * 按当前设置的位置模式加载一次定位。
     * 生命周期：进入地图页（ViewModel 新建）自动调用；点"重新定位"按钮手动调用。
     */
    fun refreshLocation() {
        viewModelScope.launch {
            val mode = repository.settings.first().locationMode
            _locationMode.value = mode
            _locationError.value = null
            when (val result = repository.resolveLocation(mode)) {
                is ApiResult.Success -> _userLocation.value = result.data
                is ApiResult.Failure -> {
                    // 系统定位失败且 Repository 没降级（权限/开关问题）：保留旧位置，抛错误给 UI
                    _locationError.value = result.code
                }
            }
        }
    }

    /** 点时间条重新校准标准时间 */
    fun recalibrateClock() = clock.recalibrate()

    companion object {
        /** v0.1.5：500 → 200，减少入库转换与地图候选数量（低端机缓存 3 天通常不足 200 条） */
        private const val MAX_MARKERS = 200
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

data class MapUiState(
    /** 有有效坐标、可上图的地震，按时间倒序（来自 Repository） */
    val earthquakes: List<Earthquake> = emptyList(),
    val isEmpty: Boolean = false,
)
