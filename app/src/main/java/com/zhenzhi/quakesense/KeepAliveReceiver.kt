package com.zhenzhi.quakesense

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import com.zhenzhi.quakesense.core.data.AggregateKeepAlive
import com.zhenzhi.quakesense.feature.eew.EewService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 后台保活广播接收器（v0.2.4）。
 *
 * 三个时机把「持续在线」补齐：
 *  1. 开机完成（BOOT_COMPLETED）：开机后自动恢复预警前台服务，不必等用户手动打开 App
 *  2. 应用升级（MY_PACKAGE_REPLACED）：覆盖安装后恢复服务
 *  3. 网络恢复（CONNECTIVITY_CHANGE）：跳过退避等待，立即重连预警与聚合 WebSocket
 *
 * 合规边界：只在用户已开启「后台持续监听」时拉起预警服务；不常驻、不读隐私数据。
 * 说明：Android 8+ 对静态广播有隐式广播限制，BOOT_COMPLETED / MY_PACKAGE_REPLACED
 * 属于豁免清单；CONNECTIVITY_CHANGE 虽被限制，但进程存活时仍能收到，作为加速重连的补充。
 */
class KeepAliveReceiver : BroadcastReceiver() {

    companion object {
        /** 直接用字面量，避免 CONNECTIVITY_ACTION 常量的 Java 弃用警告 */
        private const val ACTION_CONNECTIVITY_CHANGE = "android.net.conn.CONNECTIVITY_CHANGE"
    }


    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isBoot = action == Intent.ACTION_BOOT_COMPLETED
        val isReplace = action == Intent.ACTION_MY_PACKAGE_REPLACED
        val isConnectivity = action == ACTION_CONNECTIVITY_CHANGE
        if (!isBoot && !isReplace && !isConnectivity) return

        // 网络断开事件不处理，等恢复时再重连
        if (isConnectivity && intent.getBooleanExtra(ConnectivityManager.EXTRA_NO_CONNECTIVITY, false)) return

        val app = context.applicationContext as? QuakeApp ?: return
        val pending = goAsync()
        app.container.applicationScope.launch {
            try {
                val enabled = runCatching {
                    app.container.preferences.settings.first().eewEnabled
                }.getOrDefault(false)
                if (enabled) {
                    EewService.start(context)
                }
                // 聚合连接随进程常驻，与预警开关无关，网络恢复时一律加速重连
                AggregateKeepAlive.triggerReconnect()
            } finally {
                pending.finish()
            }
        }
    }
}
