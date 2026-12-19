package com.zhenzhi.quakesense.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.zhenzhi.quakesense.core.common.AppLog

/**
 * 桌面小组件：显示最近同步的地震（v0.1.4）。
 *
 * 设计取舍：
 *  - 用 RemoteViews 而非 Glance：Glance 会引入额外 Compose/WorkManager 依赖，
 *    对 1GB 低配机不友好；RemoteViews 是框架自带，APK 体积零增长。
 *  - 数据来自 [WidgetDataHolder]，由 app 层注册 provider，widget 不反向依赖 app。
 *  - 最多显示 3 条，用 addView 平铺，避免引入 RemoteViewsService 的复杂度。
 *  - 点击整条用 PendingIntent 打开 App 主界面。
 */
class LatestQuakeWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetDataHolder.loadRecent(MAX_ITEMS) { quakes ->
            appWidgetIds.forEach { id ->
                val views = buildViews(context, quakes)
                runCatching { appWidgetManager.updateAppWidget(id, views) }
                    .onFailure { AppLog.w("widget 更新失败 id=$id: ${it.message}") }
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun buildViews(context: Context, quakes: List<WidgetQuake>): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_root)
        // 整卡点击打开 App
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context))

        val listId = R.id.widget_list
        // buildViews 每次都新建 root，list 天然为空，无需 removeAllEntries
        views.setViewVisibility(R.id.widget_empty, if (quakes.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)

        quakes.take(MAX_ITEMS).forEach { q ->
            val row = RemoteViews(context.packageName, R.layout.widget_item)
            val bg = WidgetColors.bg(q.intensityTier)
            val fg = WidgetColors.fg(q.intensityTier)
            row.setInt(R.id.widget_item_badge, "setBackgroundColor", bg)
            row.setCharSequence(R.id.widget_item_intensity, "setText", q.intensityLabel)
            row.setTextColor(R.id.widget_item_intensity, fg)
            row.setCharSequence(R.id.widget_item_place, "setText", q.place)
            row.setCharSequence(R.id.widget_item_meta, "setText", "${q.magnitudeText} · ${q.timeText}")
            // 行点击也打开 App
            row.setOnClickPendingIntent(R.id.widget_item, openAppPendingIntent(context))
            views.addView(listId, row)
        }
        return views
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val MAX_ITEMS = 3

        /** App 数据刷新后调用，主动请求所有小组件重绘（不必等系统 30 分钟轮询） */
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, LatestQuakeWidget::class.java))
                if (ids.isNotEmpty()) LatestQuakeWidget().onUpdate(context, manager, ids)
            }.onFailure { AppLog.w("widget refreshAll 失败：${it.message}") }
        }
    }
}
