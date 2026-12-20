package com.zhenzhi.quakesense.core.common

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * 无障碍权限状态查询与引导（v0.2.2）。
 *
 * 放在 core:common 而不是 feature:eew，是为了让设置页无需依赖预警模块就能读取状态；
 * 服务类名以常量形式集中在这里，避免各处硬编码字符串。
 */
object AccessibilityHelper {

    /** 紧急预警无障碍服务的完整类名，与 AndroidManifest 中声明保持一致 */
    const val EMERGENCY_SERVICE_CLASS =
        "com.zhenzhi.quakesense.feature.eew.EmergencyAccessibilityService"

    /** 用户是否已在系统设置里启用本应用的紧急预警无障碍服务 */
    fun isEmergencyServiceEnabled(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0,
        )
        if (enabled == 0) {
            false
        } else {
            val list = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            val target = "${context.packageName}/${EMERGENCY_SERVICE_CLASS}"
            list.split(':').any { it.equals(target, ignoreCase = true) }
        }
    }.getOrDefault(false)

    /** 跳转到系统无障碍设置页，由用户自行开启/关闭 */
    fun openAccessibilitySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLog.w("打开无障碍设置失败：${it.message}") }
    }
}
