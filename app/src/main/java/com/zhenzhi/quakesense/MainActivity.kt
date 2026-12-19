package com.zhenzhi.quakesense

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.common.AccentColor
import com.zhenzhi.quakesense.core.database.ThemeMode
import com.zhenzhi.quakesense.core.designsystem.QuakeSenseTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 唯一 Activity。
 * 单 Activity + Compose 导航，避免多 Activity 之间的状态同步问题。
 */
class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // 用户拒绝也不阻断 App，只是收不到预警通知（设置页会提示）
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as QuakeApp).container

        setContent {
            // v0.1.5 性能：只订阅与主题相关的两个字段并去重。
            // 之前订阅整个 UserSettings，任何设置写入（滑块、切源）都会让根节点重组整棵 Compose 树。
            val themeFlow = remember(container) {
                container.preferences.settings
                    .map { ThemeSpec(it.themeMode, it.accentColor) }
                    .distinctUntilChanged()
            }
            val themeSpec by themeFlow.collectAsStateWithLifecycle(
                initialValue = ThemeSpec(ThemeMode.SYSTEM, AccentColor.CRIMSON),
            )

            val darkTheme = when (themeSpec.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            QuakeSenseTheme(
                darkTheme = darkTheme,
                accentColor = themeSpec.accentColor,
            ) {
                QuakeSenseApp(container)
                // 首帧组合完成后打点并汇总启动耗时（v0.1.4 性能调研）
                LaunchedEffect(Unit) {
                    StartupTracer.mark("firstCompose")
                    StartupTracer.report()
                }
            }
        }

        askNotificationPermissionIfNeeded()

        // 静默检查更新（6 小时内不重复请求，用户跳过过的版本不再提示）
        container.updateManager.checkOnLaunch()
    }

    /** 主题只由这两个字段决定，用于在根节点做去重订阅 */
    private data class ThemeSpec(val themeMode: ThemeMode, val accentColor: AccentColor)

    /** Android 13+ 发通知必须运行时授权，否则 EEW 通知会静默失败 */
    private fun askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
