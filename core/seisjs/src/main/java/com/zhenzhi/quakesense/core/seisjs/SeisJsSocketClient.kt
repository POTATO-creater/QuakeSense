package com.zhenzhi.quakesense.core.seisjs

import com.zhenzhi.quakesense.core.common.AppLog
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
 * SeisJS 测站 WebSocket 客户端。
 *
 * 与 EewSocketClient 同一套约定，因为都是 Wolfx 的长连接：
 *  - 一条连接接收所有测站（wss://seisjs.wolfx.jp/all_seis）
 *  - 服务端每 1 分钟发 heartbeat，客户端回复 "ping"（文档建议，非强制）
 *  - 断线指数退避重连（1s→2s→...→30s 封顶），只保留一条连接
 *
 * 本类不碰 UI、不做 JSON 解析，只负责「连上、收发、断了重连」，把文本交给 [Listener]。
 */
class SeisJsSocketClient(
    okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val endpoint: String = ENDPOINT,
    private val listener: Listener,
) {

    interface Listener {
        fun onSocketOpen()
        fun onStationMessage(text: String)
        fun onSocketClosed(code: Int, reason: String)
        fun onSocketFailure(error: Throwable)
    }

    // 长连接专用 client：ping 保活 + 不设读超时（服务端靠 heartbeat 维持）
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
        AppLog.d("SeisJS socket stopped")
    }

    private fun open() {
        if (!running) return
        val request = Request.Builder().url(endpoint).build()
        webSocket = client.newWebSocket(request, SocketCallbacks())
    }

    private fun scheduleReconnect(reason: String) {
        if (!running) return
        val delayMs = min(30_000L, 1_000L shl min(attempt, 5))
        attempt++
        AppLog.w("SeisJS socket reconnect in ${delayMs}ms (reason=$reason, attempt=$attempt)")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open()
        }
    }

    private inner class SocketCallbacks : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            attempt = 0
            AppLog.i("SeisJS socket connected: $endpoint")
            listener.onSocketOpen()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            // 控制帧识别放在这里，业务层只关心测站数据
            if (text.contains("\"type\":\"heartbeat\"") || text.contains("\"type\":\"pong\"")) {
                if (text.contains("heartbeat")) {
                    runCatching { webSocket.send("ping") }
                }
                return
            }
            listener.onStationMessage(text)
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

    companion object {
        const val ENDPOINT = "wss://seisjs.wolfx.jp/all_seis"
        private const val NORMAL_CLOSURE = 1000
    }
}
