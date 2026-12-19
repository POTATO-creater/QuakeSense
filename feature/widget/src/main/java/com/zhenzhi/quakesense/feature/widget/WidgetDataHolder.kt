package com.zhenzhi.quakesense.feature.widget

import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 桌面小组件的数据桥（v0.1.4）。
 *
 * 为什么不用 Hilt/构造注入：AppWidgetProvider 由系统反射实例化，拿不到构造参数。
 * 这里用一个应用级单例 holder：app 层在 Application.onCreate 里注册一个 [WidgetDataProvider]，
 * widget 刷新时从 holder 取。避免 feature:widget 依赖 app（会循环依赖）。
 */
object WidgetDataHolder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var provider: WidgetDataProvider? = null

    fun register(provider: WidgetDataProvider) {
        this.provider = provider
        AppLog.d("WidgetDataHolder: provider registered")
    }

    /** 异步取最近地震；未注册 provider 时回调空列表（widget 显示占位文案） */
    fun loadRecent(limit: Int, onResult: (List<WidgetQuake>) -> Unit) {
        scope.launch {
            val data = runCatching {
                provider?.recentEarthquakes(limit).orEmpty()
            }.onFailure { AppLog.w("widget 取数失败：${it.message}") }.getOrDefault(emptyList())
            onResult(data)
        }
    }
}

/** 由 app 层实现的取数接口，返回 widget 可直接渲染的轻量模型 */
fun interface WidgetDataProvider {
    suspend fun recentEarthquakes(limit: Int): List<WidgetQuake>
}

/** 小组件用的一条地震（纯展示数据，隔离领域模型） */
data class WidgetQuake(
    val place: String,
    val magnitudeText: String,
    val timeText: String,
    /** 震度视觉档位 0~6，用于取色 */
    val intensityTier: Int,
    val intensityLabel: String,
)
