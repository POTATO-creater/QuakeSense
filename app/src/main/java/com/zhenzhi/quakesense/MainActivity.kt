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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.database.ThemeMode
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.designsystem.QuakeSenseTheme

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
            val settings by container.preferences.settings
                .collectAsStateWithLifecycle(initialValue = UserSettings())

            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            QuakeSenseTheme(
                darkTheme = darkTheme,
                accentColor = settings.accentColor,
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
