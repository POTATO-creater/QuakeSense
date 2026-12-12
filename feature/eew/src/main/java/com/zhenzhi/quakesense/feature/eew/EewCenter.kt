package com.zhenzhi.quakesense.feature.eew

import com.zhenzhi.quakesense.core.network.model.EewAlert
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用内 EEW 事件总线。
 *
 * 为什么用单例而不是依赖注入？
 * 因为发事件的是 [EewService]（后台服务），收事件的是 Activity 里的 Compose，
 * 两者没有共同的 ViewModel 作用域。单例是这里最简单的正确解。
 *
 * 只在主进程内使用，不跨进程。
 */
object EewCenter {

    private val _alerts = MutableSharedFlow<EewAlert>(
        replay = 1,
        extraBufferCapacity = 8,
    )

    /** 新收到的速报（UI 用它弹全屏告警） */
    val alerts: SharedFlow<EewAlert> = _alerts.asSharedFlow()

    private val _connectionState = MutableStateFlow(EewConnectionState.STOPPED)

    /** 连接状态（设置页展示"监听中/已断开"） */
    val connectionState: StateFlow<EewConnectionState> = _connectionState.asStateFlow()

    fun publish(alert: EewAlert) {
        _alerts.tryEmit(alert)
    }

    fun updateConnection(state: EewConnectionState) {
        _connectionState.value = state
    }
}

enum class EewConnectionState {
    /** 未启动 */
    STOPPED,

    /** 正在连接 */
    CONNECTING,

    /** 已连接，正在监听 */
    LISTENING,

    /** 连接断开，等待重连 */
    RECONNECTING,
}
