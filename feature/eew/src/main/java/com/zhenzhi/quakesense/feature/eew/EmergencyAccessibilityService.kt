package com.zhenzhi.quakesense.feature.eew

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.quakePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 紧急预警无障碍服务（v0.2.2，可选增强）。
 *
 * 为什么需要无障碍权限：
 *  - 系统把已启用的无障碍服务视为「用户主动授予的高优先级通道」，常驻且不易被冻结。
 *  - 紧急预警到来时，[AlertEffects] 会发一条应用内广播，本服务收到后兜底再执行一次
 *    「亮屏 + 闹钟音量拉到最大」。即使 App 进程恰好在弹窗前被杀，只要服务还活着，
 *    这条兜底就能生效。
 *
 * 边界：
 *  - 本服务**不读取屏幕内容、不代替用户点击、不收集任何隐私数据**，
 *    只监听一条应用内广播，eventTypes 在配置里设为 0（不接收任何无障碍事件）。
 *  - 用户随时可在系统设置里关闭；关闭后 App 仍会直接执行亮屏/增音，只是少了这层兜底。
 */
class EmergencyAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val emergencyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_EMERGENCY_BOOST) return
            scope.launch {
                runCatching {
                    val settings = UserPreferences(applicationContext.quakePreferences).settings.first()
                    EmergencyEffects.boostDirect(applicationContext, settings)
                }.onFailure { AppLog.w("无障碍兜底增强失败：${it.message}") }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppLog.i("紧急预警无障碍服务已连接")
        val filter = IntentFilter(ACTION_EMERGENCY_BOOST)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(emergencyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(emergencyReceiver, filter)
            }
        }.onFailure { AppLog.w("注册紧急广播失败：${it.message}") }
    }

    /** 配置里 eventTypes=0，这里不会收到任何系统无障碍事件 */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        AppLog.w("紧急预警无障碍服务被中断")
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(emergencyReceiver) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** 仅应用内广播；无障碍服务注册为 NOT_EXPORTED，外部应用无法触发 */
        const val ACTION_EMERGENCY_BOOST = "com.zhenzhi.quakesense.action.EMERGENCY_BOOST"
    }
}
