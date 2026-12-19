package com.zhenzhi.quakesense.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 统计页 ViewModel。
 *
 * 数据来自本地缓存（离线优先），不额外发网络请求——统计的是"当前已同步的地震"，
 * 复用主列表的刷新链路即可。Repository 的 observeEarthquakes 已按启用源过滤，
 * 因此这里天然只统计用户关心的源。
 */
class StatsViewModel(
    repository: EarthquakeRepository,
    /** 注入当前时间便于测试；生产用 System.currentTimeMillis() */
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    val stats: StateFlow<QuakeStats> = repository.observeEarthquakes(limit = 500)
        .map { quakes -> QuakeStatsCalculator.compute(quakes, nowMsProvider()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QuakeStatsCalculator.compute(emptyList(), nowMsProvider()),
        )
}
