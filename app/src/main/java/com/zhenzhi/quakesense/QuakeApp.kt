package com.zhenzhi.quakesense

import android.app.Application
import android.content.ComponentCallbacks2
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.data.AggregateKeepAlive
import com.zhenzhi.quakesense.feature.eew.EewService
import com.zhenzhi.quakesense.feature.widget.LatestQuakeWidget
import com.zhenzhi.quakesense.feature.widget.WidgetDataHolder
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application 入口。
 * 只做两件事：初始化日志开关、创建依赖容器。其余初始化都放懒加载。
 *
 * 低内存适配：覆写 [onTrimMemory] / [onLowMemory]，在系统发出内存紧张信号时
 * 主动删掉过期缓存。这对 1GB 内存的机型很关键 —— 系统杀进程回收的是整个 App，
 * 而我们自己清理掉可回收的数据，能降低被杀的概率，保住前台预警服务。
 */
class QuakeApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        StartupTracer.mark("appOnCreate")
        AppLog.verbose = BuildConfig.DEBUG
        container = AppContainer(this)
        StartupTracer.mark("containerReady")

        // v0.2.0 聚合源：CAPQHT + WHEWS 两条长连接收全部地震/预警/海啸源，
        // 随进程常驻（两条 WS + 30s 心跳远比逐源 HTTP 轮询省电）。
        container.aggregateRepository.start()
        // v0.2.4 持续在线：注册聚合重连桥，供后台服务看门狗与网络恢复广播调用
        AggregateKeepAlive.register { container.aggregateRepository.reconnectNow() }
        // 进程冷启/被杀重建后，若用户开启了后台监听，自动恢复预警前台服务（不必等进设置页再开）
        container.applicationScope.launch {
            val enabled = runCatching { container.preferences.settings.first().eewEnabled }.getOrDefault(false)
            if (enabled) EewService.start(this@QuakeApp)
        }

        // 桌面小组件：注册取数桥，数据变化后主动刷新所有小组件（v0.1.4）
        WidgetDataHolder.register(WidgetProviderAdapter(container.repository))
        container.applicationScope.launch {
            // drop(1) 跳过首次订阅时 Room 立即发出的当前缓存，避免冷启动无谓刷新一次；
            // distinctUntilChanged 避免同内容重复刷新小组件（v0.1.5）
            container.repository.observeEarthquakes(limit = 3)
                .drop(1)
                .distinctUntilChanged()
                .collect {
                    LatestQuakeWidget.refreshAll(applicationContext)
                }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 只在这些等级才动手：
        //  - RUNNING_CRITICAL / COMPLETE：系统已经很吃紧，立刻清
        //  - UI_HIDDEN：界面退到后台，顺便清（不影响前台体验）
        @Suppress("DEPRECATION")
        val shouldTrim = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            @Suppress("DEPRECATION") level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE
        if (shouldTrim) trimCache("onTrimMemory($level)")
    }

    override fun onLowMemory() {
        super.onLowMemory()
        trimCache("onLowMemory")
    }

    /** 异步清理过期缓存；容器尚未初始化时静默跳过，避免启动早期崩溃 */
    private fun trimCache(reason: String) {
        if (!::container.isInitialized) return
        container.applicationScope.launch {
            runCatching {
                container.repository.trimCache()
                AppLog.i("缓存已回收（触发：$reason）")
            }.onFailure { t ->
                AppLog.w("缓存回收失败：${t.message}")
            }
        }
    }
}
