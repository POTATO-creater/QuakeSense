package com.zhenzhi.quakesense.feature.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

data class EarthquakeListUiState(
    val items: List<Earthquake> = emptyList(),
    /** 首次加载（数据库还没数据时） */
    val isLoading: Boolean = true,
    /** 手动刷新中 */
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdated: Instant? = null,
    /** null 表示「全部」 */
    val sourceFilter: QuakeSource? = null,
    val totalCount: Int = 0,
) {
    val isEmpty: Boolean get() = !isLoading && items.isEmpty()
    val hasError: Boolean get() = errorMessage != null
}

/**
 * 列表页 ViewModel。
 *
 * 数据流：Room(Flow) → 这里做筛选 → UI。
 * 刷新时先打网络，成功后写库，Flow 自动把新数据推上来，
 * 所以这里不需要手动「把网络结果塞进 UI」。
 */
class EarthquakeListViewModel(
    private val repository: EarthquakeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EarthquakeListUiState())
    val uiState: StateFlow<EarthquakeListUiState> = _uiState.asStateFlow()

    private var rawItems: List<Earthquake> = emptyList()
    private var observeJob: Job? = null

    init {
        observeJob = viewModelScope.launch {
            repository.observeEarthquakes().collect { items ->
                rawItems = items
                _uiState.update { state ->
                    val filtered = applyFilter(items, state.sourceFilter)
                    state.copy(
                        items = filtered,
                        totalCount = items.size,
                        // 数据库一旦有数据就不再显示骨架屏
                        isLoading = false,
                    )
                }
            }
        }
        refresh(isInitial = true)
    }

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
        _uiState.update { state ->
            state.copy(items = applyFilter(rawItems, source), sourceFilter = source)
        }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }

    private fun applyFilter(items: List<Earthquake>, source: QuakeSource?): List<Earthquake> =
        if (source == null) items else items.filter { it.source == source }

    override fun onCleared() {
        observeJob?.cancel()
        super.onCleared()
    }
}
