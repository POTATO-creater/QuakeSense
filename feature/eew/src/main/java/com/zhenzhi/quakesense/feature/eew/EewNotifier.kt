package com.zhenzhi.quakesense.feature.eew

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.network.model.EewAlert

/**
 * EEW 通知的构建与发送。
 *
 * 两个渠道分开：
 *  - [CHANNEL_ALERT]   高优先级，响铃+震动，用于真的地震预警
 *  - [CHANNEL_SERVICE] 最低优先级，只用于前台服务常驻通知，不打扰用户
 */
object EewNotifier {

    const val CHANNEL_ALERT = "eew_alert"
    const val CHANNEL_SERVICE = "eew_service"
    const val NOTIFICATION_ID_SERVICE = 1001

    private const val ALERT_ID_BASE = 2000

    /**
     * 状态栏小图标：自绘的波形剪影（feature/eew/src/main/res/drawable/ic_stat_eew.xml）。
     * 不能用彩色图标或带背景的图，状态栏只认纯白剪影，否则会变成一个白方块。
     */
    private val SMALL_ICON = R.drawable.ic_stat_eew

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            "地震预警",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "紧急地震速报（EEW）到达时提醒"
            enableLights(true)
            lightColor = Color.RED
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            setShowBadge(true)
        }

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "后台监听",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "保持地震预警监听服务运行"
            setShowBadge(false)
        }

        manager.createNotificationChannel(alertChannel)
        manager.createNotificationChannel(serviceChannel)
    }

    /** 前台服务的常驻通知 */
    fun buildForegroundNotification(context: Context, statusText: String): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle("地震预警监听中")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)

        launcherPendingIntent(context, requestCode = 0)?.let { intent ->
            builder.setContentIntent(intent)
        }
        return builder.build()
    }

    /**
     * 发出 EEW 告警通知。
     *
     * Android 13+ 没有 POST_NOTIFICATIONS 权限时 notify 会静默失败，
     * 所以调用方（MainActivity）要保证已在 UI 层申请过权限。
     */
    fun showAlert(context: Context, alert: EewAlert) {
        ensureChannels(context)

        val notificationId = ALERT_ID_BASE + (alert.eventId.hashCode() and 0xFF)
        val title = if (alert.isWarning) "紧急地震速报" else "地震速报"
        val body = buildString {
            append(alert.place)
            append("　")
            append(alert.maxIntensity.displayName)
            append("　")
            append(Formatters.magnitude(alert.magnitude))
            if (alert.serial > 1) append("　第${alert.serial}报")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    buildString {
                        append(body)
                        if (alert.text.isNotBlank()) {
                            append("\n")
                            append(alert.text.take(200))
                        }
                    },
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (alert.isWarning) {
            builder.setVibrate(longArrayOf(0, 500, 200, 500))
        }
        launcherPendingIntent(context, requestCode = notificationId)?.let { intent ->
            builder.setContentIntent(intent)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun cancelServiceNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_SERVICE)
        }
    }

    /**
     * 打开 App 的 PendingIntent。
     * 用 getLaunchIntentForPackage 而不是写死 Activity 类名，
     * 这样 eew 模块不需要反向依赖 app 模块（保持依赖单向）。
     */
    private fun launcherPendingIntent(context: Context, requestCode: Int): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return null
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
