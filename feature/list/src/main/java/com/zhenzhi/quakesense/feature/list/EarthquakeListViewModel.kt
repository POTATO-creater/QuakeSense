package com.zhenzhi.quakesense.feature.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.common.nearestWatchDistanceKm
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

/** 列表筛选模式 */
sealed interface ListFilter {
    data object All : ListFilter
    data class BySource(val source: QuakeSource) : ListFilter
    /** 附近：按到关注区域的距离排序，可设置最大距离（公里） */
    data class Nearby(val maxKm: Int) : ListFilter
}

data class EarthquakeListUiState(
    val items: List<Earthquake> = emptyList(),
    /** 每条地震到最近关注点的距离（公里），仅在 Nearby 模式填充，用于展示 */
    val distanceByItem: Map<String, Double> = emptyMap(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdated: Instant? = null,
    val filter: ListFilter = ListFilter.All,
    val totalCount: Int = 0,
) {
    val isEmpty: Boolean get() = !isLoading && items.isEmpty()
    val hasError: Boolean get() = errorMessage != null
}

/**
 * 列表页 ViewModel。
 *
 * 数据流：Room(Flow) + 关注区域(Flow) + 筛选模式 → 这里做筛选 → UI。
 * 刷新时先打网络，成功后写库，Flow 自动把新数据推上来。
 */
class EarthquakeListViewModel(
    private val repository: EarthquakeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EarthquakeListUiState())
    val uiState: StateFlow<EarthquakeListUiState> = _uiState.asStateFlow()

    private val _filter = MutableStateFlow<ListFilter>(ListFilter.All)
    private var rawItems: List<Earthquake> = emptyList()

    init {
        viewModelScope.launch {
            // 根据筛选模式切换数据源：
            // - BySource 走 repository.observeBySource()，直接查该源的完整记录，
            //   绕开「全部」视图的全局 limit 截断（全球源条目多会把 CENC/JMA 挤出前 N 条，
            //   导致按源筛选时中国台网只剩一条）；
            // - All / Nearby 仍用 observeEarthquakes()（启用源、全局截断）。
            // 两种模式下 totalCount 都取「全部启用源」的条数，顶栏计数口径保持一致。
            _filter.flatMapLatest { filter ->
                when (filter) {
                    is ListFilter.BySource -> combine(
                        repository.observeBySource(filter.source),
                        repository.observeEarthquakes(),
                    ) { srcItems, allItems -> RenderResult(srcItems, emptyMap(), allItems.size) }

                    else -> combine(
                        repository.observeEarthquakes(),
                        repository.settings,
                    ) { items, settings ->
                        if (filter is ListFilter.Nearby) {
                            val withDist = items.mapNotNull { q ->
                                val d = nearestWatchDistanceKm(q.latitude, q.longitude, settings.watchAreas)
                                if (d != null && d <= filter.maxKm) q to d else null
                            }.sortedBy { it.second }
                            RenderResult(
                                visible = withDist.map { it.first },
                                distances = withDist.associate { it.first.id to it.second },
                                total = items.size,
                            )
                        } else {
                            RenderResult(items, emptyMap(), items.size)
                        }
                    }
                }
            }
                // v0.1.5：筛选与「附近」距离计算放到 Default 线程，不占用主线程
                .flowOn(Dispatchers.Default)
                .collect { (visible, distances, total) ->
                rawItems = visible
                _uiState.update { state ->
                    state.copy(
                        items = visible,
                        distanceByItem = distances,
                        totalCount = total,
                        isLoading = false,
                    )
                }
            }
        }
        refresh(isInitial = true)
    }

    /** 一次渲染所需的最小数据，供 flatMapLatest 的各分支统一输出 */
    private data class RenderResult(
        val visible: List<Earthquake>,
        val distances: Map<String, Double>,
        val total: Int,
    )

    fun refresh(isInitial: Boolean = false) {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isRefreshing = !isInitial, errorMessage = null, isLoading = isInitial && rawItems.isEmpty())
            }
            when (val result = repository.refresh()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isRefreshing = false, isLoading = false, lastUpdated = Instant.now(), errorMessage = null)
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(isRefreshing = false, isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun setSourceFilter(source: QuakeSource?) {
        _filter.value = if (source == null) ListFilter.All else ListFilter.BySource(source)
        _uiState.update { it.copy(filter = _filter.value) }
    }

    fun setNearbyFilter(maxKm: Int) {
        _filter.value = ListFilter.Nearby(maxKm)
        _uiState.update { it.copy(filter = _filter.value) }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }
}
