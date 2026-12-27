package com.zhenzhi.quakesense.core.common

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings

/**
 * 电池优化白名单助手（v0.2.4）。
 *
 * Android 6.0+ 的 Doze 与厂商省电策略会冻结后台 WebSocket，导致预警断连。
 * 引导用户把本应用加入电池优化白名单，是「保持持续在线」在合规范围内最有效的一步。
 * minSdk=26，无需做 API 版本分支。
 */
object BatteryOptimizationHelper {

    /** 系统是否已忽略本应用的电池优化（即已在白名单中） */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)

    /**
     * 请求加入电池优化白名单。
     * 该 action 在部分 ROM 上会直接弹确认框，在原生 Android 上可能抛 ActivityNotFound；
     * 调用方需 runCatching 并在失败时回退到 [openBatterySettings]。
     */
    fun requestIgnoreBatteryOptimizations(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** 回退：打开系统电池优化设置列表，让用户手动把本应用设为「不优化」 */
    fun openBatterySettings(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
