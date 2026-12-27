package com.zhenzhi.quakesense.feature.eew

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.DeviceProfile
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.quakePreferences
import com.zhenzhi.quakesense.core.network.EewSocketClient
import com.zhenzhi.quakesense.core.network.NetworkFactory
import com.zhenzhi.quakesense.core.network.WolfxDtosParser
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/**
 * 地震预警前台服务。
 *
 * 职责边界（只做这三件事）：
 *  1. 维持一条 WebSocket 长连接（断线由 [EewSocketClient] 退避重连）
 *  2. 把收到的事件解析成 [EewAlert]
 *  3. 按用户在设置里的阈值决定要不要发通知
 *
 * 做成前台服务是必须的：Android 8+ 后台普通 Service 会被系统随时杀掉，
 * 而地震预警恰恰需要"后台持续运行"。
 *
 * ⚠️ v0.0.1 限制：服务随进程存活，不强杀、不处理开机自启
 * （开机自启需要 RECEIVE_BOOT_COMPLETED + 引导用户关闭电池优化，见 docs/RELEASE.md）。
 */
class EewService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val parser = WolfxDtosParser()
    private lateinit var socket: EewSocketClient
    private lateinit var preferences: UserPreferences

    /**
     * 去重表容量随设备分级收紧：低端机 60，正常 120。
     * ⚠️ 不能在字段初始化器里调用 applicationContext —— Service 在 newInstance()
     * 阶段尚未 attach，此时 getApplicationContext() 会 NPE。延迟到 onCreate() 赋值。
     */
    private var dedupeLimit: Int = 120

    /**
     * eventId → 已推送过的最大报数，防止同一报重复弹窗。
     *
     * ⚠️ 这里曾是普通 mutableMap，只增不减 —— 预警服务常驻运行几周后，
     * 累积上万个 eventId，在 1GB 内存机型上是不小的常驻占用。
     * 现在改成「容量上限 + TTL」双保险：
     *  - 超过 [dedupeLimit] 个条目，淘汰最久未推送的；
     *  - 单个条目超过 1 小时没再更新，视作该事件已结束，一并清掉。
     *
     * 只在单一 scope 的回调里读写，无需加锁。
     */
    private data class SeenEntry(val serial: Int, val lastSeenAt: Long)
    private val notifiedSerial = linkedMapOf<String, SeenEntry>()

    /** 记录一次推送，并顺手淘汰过期/超额条目 */
    private fun rememberNotified(eventId: String, serial: Int) {
        val now = System.currentTimeMillis()
        notifiedSerial[eventId] = SeenEntry(serial, now)
        // TTL：清掉 1 小时未更新的事件
        notifiedSerial.entries.removeAll { now - it.value.lastSeenAt > DEDUPE_TTL_MS }
        // 容量：超限时淘汰最旧插入的条目（LinkedHashMap 迭代顺序即插入顺序）
        while (notifiedSerial.size > dedupeLimit) {
            notifiedSerial.remove(notifiedSerial.keys.first())
        }
    }

    private fun lastNotifiedSerial(eventId: String): Int =
        notifiedSerial[eventId]?.serial ?: Int.MIN_VALUE

    override fun onCreate() {
        super.onCreate()
        EewNotifier.ensureChannels(this)
        // attach 已完成，此时可以安全拿 applicationContext
        dedupeLimit = DeviceProfile.from(applicationContext).dedupeLimit
        preferences = UserPreferences(applicationContext.quakePreferences)

        // 必须在 5 秒内 startForeground，否则系统会抛 ANR / 崩溃。
        //
        // 版本差异（这是适配 8.1 的关键分支之一）：
        //  - Android 14(API34)+：强制要求显式传服务类型，否则抛 MissingForegroundServiceTypeException。
        //    dataSync 类型本身就是 34 才引入的，此时用三参数重载。
        //  - API29~33：Manifest 里声明的 foregroundServiceType 由系统隐式读取，用两参数重载即可。
        //  - 8.1(API27) 及更低：连服务类型概念都没有，同样走两参数重载。
        //    绝不能在这条分支引用 DATA_SYNC 常量，否则低版本有类加载风险。
        val serviceNotification = EewNotifier.buildForegroundNotification(this, "正在连接预警通道…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                EewNotifier.NOTIFICATION_ID_SERVICE,
                serviceNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            @Suppress("DEPRECATION")
            startForeground(EewNotifier.NOTIFICATION_ID_SERVICE, serviceNotification)
        }

        val okHttpClient = NetworkFactory.createOkHttpClient(verboseLogging = false)
        socket = EewSocketClient(
            okHttpClient = okHttpClient,
            scope = scope,
            listener = object : EewSocketClient.Listener {
                override fun onSocketOpen() {
                    EewCenter.updateConnection(EewConnectionState.LISTENING)
                    updateForegroundText("监听中，已连接预警通道")
                }

                override fun onSocketEvent(type: String, root: JsonObject) {
                    handleSocketEvent(type, root)
                }

                override fun onSocketClosed(code: Int, reason: String) {
                    EewCenter.updateConnection(EewConnectionState.RECONNECTING)
                    updateForegroundText("连接断开，正在重连…")
                }

                override fun onSocketFailure(error: Throwable) {
                    EewCenter.updateConnection(EewConnectionState.RECONNECTING)
                    updateForegroundText("网络异常，正在重连…")
                }
            },
        )

        EewCenter.updateConnection(EewConnectionState.CONNECTING)
        socket.start()
        startWatchdog()

        // v0.2.0：订阅聚合通道的预警，与 Wolfx 通道合并进同一弹窗/去重表。
        // Wolfx 已覆盖 jma_eew / cenc_eew / 地方台网，聚合侧跳过 JMA_EEW 避免同一事件弹两次；
        // CEA / 省级 / 中国台湾地区 / 韩国 / ShakeAlert 等是聚合新增覆盖。
        scope.launch {
            com.zhenzhi.quakesense.core.data.AggregateAlertBus.eew.collect { alert ->
                if (alert.source == QuakeSource.JMA_EEW) return@collect
                dispatchAlert(alert)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        AppLog.i("EewService destroyed")
        runCatching { socket.stop() }
        EewCenter.updateConnection(EewConnectionState.STOPPED)
        EewNotifier.cancelServiceNotification(this)
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------------

    /**
     * all_eew 聚合通道会推多种 type 的事件，我们只关心预警类。
     * 其余（地震列表更新、津波等）v0.0.1 忽略。
     */
    private fun handleSocketEvent(type: String, root: JsonObject) {
        val raw = root.toString()
        val alert: EewAlert? = when (type) {
            "jma_eew" -> parser.parseJmaEew(raw)
            "cenc_eew" -> parser.parseChinaEew(raw, QuakeSource.CENC)
            "sc_eew" -> parser.parseChinaEew(raw, QuakeSource.SC)
            "fj_eew" -> parser.parseChinaEew(raw, QuakeSource.FJ)
            "cq_eew" -> parser.parseChinaEew(raw, QuakeSource.CQ)
            else -> null
        }

        if (alert != null) dispatchAlert(alert)
    }

    private fun dispatchAlert(alert: EewAlert) {
        // 训练报 / 取消报 / 震源不明 —— 一律不打扰用户
        if (!alert.shouldNotify) {
            AppLog.d("忽略预警：eventId=${alert.eventId} training=${alert.isTraining} cancel=${alert.isCancel}")
            return
        }

        // 同一 eventId 的第 N 报只推一次（后续报数更大才再推）
        val lastNotified = lastNotifiedSerial(alert.eventId)
        if (alert.serial <= lastNotified) return
        rememberNotified(alert.eventId, alert.serial)

        scope.launch {
            val settings = preferences.settings.first()
            if (!settings.notifyEnabled) return@launch
            if (alert.maxIntensity.tier < settings.minNotifyTier) {
                AppLog.d("预警等级 ${alert.maxIntensity.displayName} 低于阈值，不推送")
                return@launch
            }
            // 最低震级过滤（0 表示不限制）
            val mag = alert.magnitude
            if (settings.minNotifyMagnitude > 0f &&
                (mag == null || mag < settings.minNotifyMagnitude)) {
                AppLog.d("震级低于设定阈值，不推送")
                return@launch
            }
            // 免打扰时段：仅紧急预警（isWarning）放行，其余静默记录不弹窗
            if (!alert.isWarning && settings.quietHoursEnabled && isInQuietHours(settings.quietStartHour, settings.quietEndHour)) {
                AppLog.d("处于免打扰时段，非紧急预警静默")
                return@launch
            }
            EewCenter.publish(alert)
            EewNotifier.showAlert(this@EewService, alert)
            // v0.2.1：按用户设置的音效/震动提醒。失败被 AlertEffects 内部吞掉，不影响弹窗主流程。
            AlertEffects.play(this@EewService, alert, settings)
        }
    }

    /**
     * 连接看门狗（v0.2.4）：每 60 秒检查一次，把卡在长退避/假离线的连接拉回来。
     * 只在 socket 处于「无连接」时触发重连，健康长连不受影响；scope 取消时自动停止。
     */
    private fun startWatchdog() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(WATCHDOG_INTERVAL_MS)
                val state = EewCenter.connectionState.value
                if (state == EewConnectionState.RECONNECTING || state == EewConnectionState.STOPPED) {
                    AppLog.d("预警连接看门狗：状态=$state，加速重连")
                    socket.reconnectNow()
                }
                // 聚合连接同样检查一次（内部判重，健康连接不会被打断）
                com.zhenzhi.quakesense.core.data.AggregateKeepAlive.triggerReconnect()
            }
        }
    }

    private fun updateForegroundText(text: String) {
        runCatching {
            val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            manager.notify(
                EewNotifier.NOTIFICATION_ID_SERVICE,
                EewNotifier.buildForegroundNotification(this, text),
            )
        }
    }

    /** 当前是否处于免打扰时段（设备本地时区），支持跨午夜如 23:00-07:00 */
    private fun isInQuietHours(startHour: Int, endHour: Int): Boolean {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val start = ((startHour % 24) + 24) % 24
        val end = ((endHour % 24) + 24) % 24
        return when {
            start == end -> false
            start < end -> hour in start until end
            else -> hour >= start || hour < end
        }
    }

    companion object {
        /** 去重条目 TTL：1 小时未再更新即视作事件结束 */
        private const val DEDUPE_TTL_MS = 60 * 60 * 1000L
        /** 连接看门狗巡检间隔 */
        private const val WATCHDOG_INTERVAL_MS = 60_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, EewService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EewService::class.java))
        }
    }
}
