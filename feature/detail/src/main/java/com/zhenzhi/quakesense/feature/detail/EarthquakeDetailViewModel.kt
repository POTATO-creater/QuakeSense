package com.zhenzhi.quakesense.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.Earthquake
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EarthquakeDetailUiState(
    val earthquake: Earthquake? = null,
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
)

/**
 * 详情页 ViewModel。
 *
 * 直接从 Room 读：列表页点进来时数据已经在本地库里，
 * 不需要再打一次网络（省流量、也避免离线打不开）。
 */
class EarthquakeDetailViewModel(
    private val repository: EarthquakeRepository,
    private val earthquakeId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EarthquakeDetailUiState())
    val uiState: StateFlow<EarthquakeDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val found = repository.findById(earthquakeId)
            _uiState.value = EarthquakeDetailUiState(
                earthquake = found,
                isLoading = false,
                notFound = found == null,
            )
        }
    }
}
