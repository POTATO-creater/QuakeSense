package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.TsunamiAlert
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 聚合源告警总线（v0.2.0）。
 *
 * 放在 core:data 而非 feature 层，是因为发事件的是 [AggregateRepository]（core:data），
 * 消费方是 feature:eew（预警弹窗）与 feature:tsunami（海啸页），两者不能反向依赖。
 *
 * 单例的合理性：与 EewCenter 一致——生产者（App 进程常驻的聚合连接）与消费者
 * （Service / Compose）没有共同的 ViewModel 作用域，单例是最简单的正确解。仅主进程使用。
 */
object AggregateAlertBus {

    /** 聚合通道收到的紧急地震速报（EewService 订阅后并入现有全屏弹窗） */
    private val _eew = MutableSharedFlow<EewAlert>(extraBufferCapacity = 16)
    val eew: SharedFlow<EewAlert> = _eew.asSharedFlow()

    /** 聚合通道收到的海啸预警（海啸页订阅，replay=1 让后进入的页面也能看到最新一条） */
    private val _tsunami = MutableSharedFlow<TsunamiAlert>(replay = 1, extraBufferCapacity = 16)
    val tsunami: SharedFlow<TsunamiAlert> = _tsunami.asSharedFlow()

    /** 聚合连接状态：capquake / whews 各自的连通性 */
    private val _connection = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val connection: StateFlow<Map<String, Boolean>> = _connection.asStateFlow()

    fun publishEew(alert: EewAlert) { _eew.tryEmit(alert) }
    fun publishTsunami(alert: TsunamiAlert) { _tsunami.tryEmit(alert) }
    fun updateConnection(name: String, connected: Boolean) {
        _connection.value = _connection.value + (name to connected)
    }
}
