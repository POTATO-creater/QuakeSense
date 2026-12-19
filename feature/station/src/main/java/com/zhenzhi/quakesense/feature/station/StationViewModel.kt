package com.zhenzhi.quakesense.feature.station

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.seisjs.StationConnection
import com.zhenzhi.quakesense.core.seisjs.StationObservation
import com.zhenzhi.quakesense.core.seisjs.SeisJsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 测站列表筛选档 */
enum class StationFilter(val label: String) {
    ALL("全部测站"),
    FELT("有震感"),
    PUBLIC("公开位置"),
}

/**
 * 测站监测页 ViewModel。
 *
 * 生命周期（省电关键）：
 *  - [onPageStart] 由界面的 DisposableEffect 在进入页面时调用 → 开始 WebSocket 连接
 *  - [onPageStop] 离开页面时调用 → 断开连接、停节流、清数据
 *  这样 WebSocket 只在用户看测站页时才活着，不后台空耗流量与电量（1GB 低端机友好）。
 *
 * 筛选/搜索状态放在 ViewModel，与仓储快照 combine 后派生出 UI 列表。
 */
class StationViewModel(
    private val repository: SeisJsRepository,
) : ViewModel() {

    private val _filter = MutableStateFlow(StationFilter.ALL)
    val filter: StateFlow<StationFilter> = _filter

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** 连接状态直接透传仓储（独立 StateFlow，不混进列表快照） */
    val connection: StateFlow<StationConnection> = repository.connection

    /** 全部测站数（筛选前），用于统计条 */
    val totalCount: StateFlow<Int> = repository.snapshot
        .map { it.stations.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    /** 有震感测站数（筛选前） */
    val feltCount: StateFlow<Int> = repository.snapshot
        .map { snapshot -> snapshot.stations.count { it.hasFeltShaking } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    /** 最终展示列表：仓储快照 + 筛选 + 搜索 */
    val uiState: StateFlow<StationUiState> = combine(
        repository.snapshot,
        _filter,
        _query,
    ) { snapshot, filter, query ->
        val matched = snapshot.stations.filter { station ->
            val passFilter = when (filter) {
                StationFilter.ALL -> true
                StationFilter.FELT -> station.hasFeltShaking
                StationFilter.PUBLIC -> station.hasPublicLocation
            }
            val q = query.trim()
            val passQuery = q.isEmpty() ||
                station.region.contains(q, ignoreCase = true) ||
                station.id.contains(q, ignoreCase = true)
            passFilter && passQuery
        }
        StationUiState(
            stations = matched,
            hasData = snapshot.hasData,
            isFiltering = filter != StationFilter.ALL || query.isNotBlank(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StationUiState(),
    )

    fun onPageStart() = repository.start()
    fun onPageStop() = repository.stop()
    fun retry() = repository.retry()

    fun setFilter(filter: StationFilter) {
        _filter.value = filter
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    companion object {
        /** 把观测时间格式化成"刚刚 / N 秒前"，供卡片展示 */
        fun formatObservedAt(observedAt: String): String = observedAt.ifBlank { "时间未知" }
    }
}

data class StationUiState(
    val stations: List<StationObservation> = emptyList(),
    val hasData: Boolean = false,
    val isFiltering: Boolean = false,
)
