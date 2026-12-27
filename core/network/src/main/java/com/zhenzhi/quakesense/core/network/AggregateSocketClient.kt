package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * 聚合源 WebSocket 客户端（v0.2.0）。
 *
 * 一条连接收全部地震/预警/海啸源，替代过去逐源轮询的多个 HTTP 请求 —— 这是省流量省电的关键。
 * 复用 [EewSocketClient] 验证过的模式：单连接、指数退避、心跳保活、重连前关旧连接。
 *
 * 两种上游的差异由 [onText] 回调交给调用方用不同的 parser 处理：
 *  - CAPQHT：每帧一条 `{"type":…,"Data":…,"md5":…}`，另有 `{"type":"heartbeat"}`
 *  - WHEWS ：首连推一个 JSON 数组（各源最新一条），之后每帧一条 `{"Data":…,"source":…}`
 *
 * @param endpoint WS 地址
 * @param scope 应用级协程作用域（不随页面销毁）
 * @param onText 收到文本帧，调用方负责解析
 */
class AggregateSocketClient(
    okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val endpoint: String,
    private val onText: (String) -> Unit,
    /** 可选：重连时动态取 endpoint（用于主备站切换）。返回 null 表示用构造时的 endpoint。 */
    private val endpointOnReconnect: (() -> String?)? = null,
    private val listener: Listener? = null,
) {
    interface Listener {
        fun onOpen()
        fun onClosed(code: Int, reason: String)
        fun onFailure(error: Throwable)
    }

    // WS 专用 client：30s ping 保活、长连接不设读超时（与 EewSocketClient 一致）
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var attempt = 0
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        attempt = 0
        open()
    }

    fun stop() {
        running = false
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(NORMAL_CLOSURE, "client stop")
        webSocket = null
        AppLog.d("AggregateSocket stopped: $endpoint")
    }

    /**
     * 网络恢复/看门狗触发：取消退避等待立即重连。
     * 已有连接时不动，避免打断健康长连。
     */
    fun reconnectNow() {
        if (!running || webSocket != null) return
        reconnectJob?.cancel()
        reconnectJob = null
        attempt = 0
        AppLog.i("AggregateSocket reconnectNow: $endpoint")
        open()
    }

    private fun open() {
        if (!running) return
        val url = endpointOnReconnect?.invoke()?.takeIf { it.isNotBlank() } ?: endpoint
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "QuakeSense/0.2.0 (Android)")
            .build()
        webSocket = client.newWebSocket(request, SocketCallbacks())
    }

    private fun scheduleReconnect(reason: String) {
        if (!running) return
        // 指数退避 1s→2s→4s→8s→16s→30s 封顶，避免被上游判定为恶意重连而封 IP
        val delayMs = min(30_000L, 1_000L shl min(attempt, 5))
        attempt++
        AppLog.w("AggregateSocket reconnect in ${delayMs}ms (reason=$reason, attempt=$attempt): $endpoint")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open()
        }
    }

    private inner class SocketCallbacks : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            attempt = 0
            AppLog.i("AggregateSocket connected: $endpoint")
            listener?.onOpen()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { onText(text) }
                .onFailure { AppLog.w("AggregateSocket 帧处理异常: ${it.message}") }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (this@AggregateSocketClient.webSocket == webSocket) this@AggregateSocketClient.webSocket = null
            listener?.onClosed(code, reason)
            // 4403 = 上游智能封禁：拉长退避，避免继续撞封禁
            if (code == 4403 || code == 1008) attempt = maxOf(attempt, 4)
            scheduleReconnect("closed $code")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (this@AggregateSocketClient.webSocket == webSocket) this@AggregateSocketClient.webSocket = null
            listener?.onFailure(t)
            scheduleReconnect(t.message ?: "failure")
        }
    }

    companion object {
        private const val NORMAL_CLOSURE = 1000
    }
}
