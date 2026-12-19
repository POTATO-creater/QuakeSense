package com.zhenzhi.quakesense.core.seisjs

import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * 测站观测仓储。
 *
 * 职责：
 *  1. 持有 SeisJsSocketClient，管理连接生命周期（页面可见才连，省电）
 *  2. 把每个测站的最新值按 UUID 聚合（服务端推的是"增量快照"，同一测站反复覆盖）
 *  3. 把高频推送【节流】成低频快照再发 UI —— 这是流畅度关键：
 *     实测 12 秒收到 57 条消息，若每条都 emit，列表会疯狂重组；
 *     这里合并成每 [FLUSH_INTERVAL_MS] 一次，且 stale 测站自动剔除。
 *
 * 不依赖 core:data / core:network，被测站页独立使用。
 */
class SeisJsRepository(
    private val okHttpClient: OkHttpClient,
    private val dispatchers: AppDispatchers,
) {
    private val parser = StationParser
    private val latest = ConcurrentHashMap<String, StationObservation>()

    private val _snapshot = MutableStateFlow(StationSnapshot())
    val snapshot: StateFlow<StationSnapshot> = _snapshot.asStateFlow()

    private val _connection = MutableStateFlow(StationConnection.IDLE)
    val connection: StateFlow<StationConnection> = _connection.asStateFlow()

    // 页面级协程作用域：进入页面创建、离开取消；重连也挂在这里，离开即停
    private var pageScope: CoroutineScope? = null
    private var flushJob: Job? = null
    private var started = false

    /** 页面进入时调用：开始连接并订阅推送 */
    fun start() {
        if (started) return
        started = true
        val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
        pageScope = scope
        _connection.value = StationConnection.CONNECTING
        socket = SeisJsSocketClient(
            okHttpClient = okHttpClient,
            scope = scope,
            listener = object : SeisJsSocketClient.Listener {
                override fun onSocketOpen() {
                    _connection.value = StationConnection.CONNECTED
                }

                override fun onStationMessage(text: String) {
                    val station = runCatching { parser.parse(text) }.getOrNull() ?: return
                    latest[station.id] = station
                    scheduleFlush(scope)
                }

                override fun onSocketClosed(code: Int, reason: String) {
                    _connection.value = StationConnection.RECONNECTING
                }

                override fun onSocketFailure(error: Throwable) {
                    AppLog.w("SeisJS 连接失败：${error.message}")
                    _connection.value = StationConnection.RECONNECTING
                }
            },
        )
        socket?.start()
    }

    /** 页面离开时调用：断开连接、停止节流、清空数据（下次进入重新拉） */
    fun stop() {
        if (!started) return
        started = false
        socket?.stop()
        socket = null
        flushJob?.cancel()
        flushJob = null
        pageScope?.cancel()
        pageScope = null
        latest.clear()
        _connection.value = StationConnection.IDLE
        _snapshot.value = StationSnapshot()
    }

    /** 手动重连（点界面上的重试按钮） */
    fun retry() {
        stop()
        start()
    }

    private var socket: SeisJsSocketClient? = null

    /**
     * 节流发射：已有待发射任务就跳过，否则延迟 [FLUSH_INTERVAL_MS] 后合并快照。
     * 保证无论推送多密，UI 最多每 500ms 重组一次。
     */
    private fun scheduleFlush(scope: CoroutineScope) {
        if (flushJob?.isActive == true) return
        flushJob = scope.launch(dispatchers.default) {
            delay(FLUSH_INTERVAL_MS)
            publishSnapshot()
        }
    }

    private fun publishSnapshot() {
        val now = System.currentTimeMillis()
        // stale 过滤：超过阈值没更新的测站不再展示，避免"幽灵测站"长期挂列表
        val fresh = latest.values.filter { now - it.receivedAtMs <= STALE_THRESHOLD_MS }
        val sorted = fresh.sortedWith(
            compareByDescending<StationObservation> { it.severity }
                .thenByDescending { it.pga }
                .thenBy { it.region },
        )
        val lastReceived = fresh.maxOfOrNull { it.receivedAtMs } ?: 0L
        _snapshot.value = StationSnapshot(
            stations = sorted,
            hasData = sorted.isNotEmpty(),
            lastReceivedAtMs = lastReceived,
        )
    }

    companion object {
        /** 发射节流间隔：500ms 对 1GB 低端机足够友好 */
        private const val FLUSH_INTERVAL_MS = 500L
        /** 测站超过 3 分钟无更新视为离线，从列表剔除 */
        private const val STALE_THRESHOLD_MS = 3 * 60 * 1000L
    }
}
