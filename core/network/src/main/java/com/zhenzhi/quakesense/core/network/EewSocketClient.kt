package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * 紧急地震速报 WebSocket 客户端。
 *
 * 为什么自己写而不是用某个库？
 * 因为 Wolfx 的约定很具体，需要精确控制：
 *  - 服务端每 1 分钟发 `heartbeat`，收到 `ping` 要回 `pong`
 *  - 文档明确要求「不要短时间反复连接」，所以断线必须指数退避重连
 *  - 只保留一条连接，重连前必须关掉旧的
 *
 * 这个类不碰 UI，只负责「连上、收消息、断了重连」，把 JSON 交给 [Listener]。
 */
class EewSocketClient(
    okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val endpoint: String = NetworkFactory.WOLFX_WS_ALL_EEW,
    private val listener: Listener,
) {

    interface Listener {
        fun onSocketOpen()
        fun onSocketEvent(type: String, root: JsonObject)
        fun onSocketClosed(code: Int, reason: String)
        fun onSocketFailure(error: Throwable)
    }

    // WebSocket 专用 client：加 ping 保活，防止中间设备掐掉空闲长连接
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // 长连接不设读超时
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
        AppLog.d("EEW socket stopped")
    }

    /** 网络恢复/看门狗触发：取消退避等待立即重连；已有连接时不动 */
    fun reconnectNow() {
        if (!running || webSocket != null) return
        reconnectJob?.cancel()
        reconnectJob = null
        attempt = 0
        AppLog.i("EEW socket reconnectNow")
        open()
    }

    private fun open() {
        if (!running) return
        val request = Request.Builder().url(endpoint).build()
        webSocket = client.newWebSocket(request, SocketCallbacks())
    }

    private fun scheduleReconnect(reason: String) {
        if (!running) return
        // 指数退避：1s → 2s → 4s → 8s → 16s → 30s 封顶
        val delayMs = min(30_000L, 1_000L shl min(attempt, 5))
        attempt++
        AppLog.w("EEW socket reconnect in ${delayMs}ms (reason=$reason, attempt=$attempt)")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open()
        }
    }

    private inner class SocketCallbacks : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            attempt = 0
            AppLog.i("EEW socket connected: $endpoint")
            listener.onSocketOpen()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val root = runCatching { WolfxJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
                ?: return
            val type = root.string("type") ?: return
            when (type) {
                // 控制帧，不往业务层送
                "heartbeat", "pong" -> Unit
                else -> listener.onSocketEvent(type, root)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            listener.onSocketClosed(code, reason)
            scheduleReconnect("closing($code)")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            listener.onSocketClosed(code, reason)
            scheduleReconnect("closed($code)")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            listener.onSocketFailure(t)
            scheduleReconnect("failure(${t.message})")
        }
    }

    private companion object {
        const val NORMAL_CLOSURE = 1000
    }
}
