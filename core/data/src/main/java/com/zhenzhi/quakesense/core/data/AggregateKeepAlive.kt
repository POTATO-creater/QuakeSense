package com.zhenzhi.quakesense.core.data

/**
 * 后台保活重连桥（v0.2.4）。
 *
 * 后台预警服务 [com.zhenzhi.quakesense.feature.eew.EewService] 由系统拉起时，
 * 进程可能尚未持有 AppContainer，因此不能直接调用聚合仓储；
 * 这里用一次性注册的回调解耦「谁触发重连」与「谁持有聚合连接」。
 * 只在主进程内使用，不跨进程。
 */
object AggregateKeepAlive {

    @Volatile private var reconnectAction: (() -> Unit)? = null

    fun register(action: () -> Unit) {
        reconnectAction = action
    }

    /** 网络恢复或看门狗检测到断连时调用；未注册时静默跳过 */
    fun triggerReconnect() {
        runCatching { reconnectAction?.invoke() }
    }
}
