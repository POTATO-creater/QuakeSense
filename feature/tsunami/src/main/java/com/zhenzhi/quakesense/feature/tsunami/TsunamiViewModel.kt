package com.zhenzhi.quakesense.feature.tsunami

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.data.AggregateAlertBus
import com.zhenzhi.quakesense.core.network.model.TsunamiAlert
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 海啸预警页 ViewModel。
 *
 * 数据来自 [AggregateAlertBus]（聚合 WS 推来的海啸源，replay=1 让后进入的页面也能看到最新一条）。
 * 同一 eventId 的后续报（报次递增）覆盖旧报，避免列表里堆同一事件的多条。
 */
class TsunamiViewModel(
    private val initial: TsunamiAlert? = null,
) : ViewModel() {

    data class UiState(
        val alerts: List<TsunamiAlert> = emptyList(),
    ) {
        /** 是否有需要提醒的活跃预警 */
        val hasActive: Boolean get() = alerts.any { it.isActive }
    }

    private val _uiState = MutableStateFlow(UiState(initial?.let { listOf(it) } ?: emptyList()))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            AggregateAlertBus.tsunami.collect { alert -> upsert(alert) }
        }
    }

    private fun upsert(alert: TsunamiAlert) {
        _uiState.update { state ->
            val existing = state.alerts.filter { it.eventId != alert.eventId }
            (listOf(alert) + existing)
                .sortedByDescending { it.announceTime?.toEpochMilli() ?: 0L }
                .take(50)
                .let { state.copy(alerts = it) }
        }
    }
}
