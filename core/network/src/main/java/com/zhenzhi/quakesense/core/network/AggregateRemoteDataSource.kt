package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient

/**
 * 聚合源远程数据源（v0.2.0）。
 *
 * 同时维护两条 WebSocket：CAPQHT(V3) 与 WHEWS，各自独立重连、互不影响。
 * 收到的帧统一解析成 [AggregateParser.Parsed] 后通过 [events] 发出，
 * 由上层 [com.zhenzhi.quakesense.core.data.AggregateRepository] 落库/分发。
 *
 * 省电要点：两条长连收全部源，取代「每个源一个 HTTP 轮询」；帧解析放在 IO 线程池，
 * 关闭的源在 parser 层就丢弃，不产生无用的数据库写入。
 */
class AggregateRemoteDataSource(
    private val okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
    private val dispatchers: AppDispatchers,
    private val parser: AggregateParser = AggregateParser(),
) {
    /** 连接状态：任意一条连上即为 CONNECTED，全断为 DISCONNECTED */
    enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

    private val _events = MutableSharedFlow<AggregateParser.Parsed>(extraBufferCapacity = 256)
    val events: Flow<AggregateParser.Parsed> = _events.asSharedFlow()

    private val _connectionState = MutableSharedFlow<Pair<String, ConnectionState>>(extraBufferCapacity = 8)
    val connectionState: Flow<Pair<String, ConnectionState>> = _connectionState.asSharedFlow()

    private var capquakeSocket: AggregateSocketClient? = null
    private var whewsSocket: AggregateSocketClient? = null
    private val openSet = mutableSetOf<String>()
    @Volatile private var running = false

    /** WHEWS 主备站切换：连续失败达阈值改用备用站，连上后重置。 */
    @Volatile private var whewsFailCount = 0
    @Volatile private var whewsUseBackup = false

    private fun whewsEndpoint(): String {
        val url = if (whewsUseBackup) ENDPOINT_WHEWS_BACKUP else ENDPOINT_WHEWS
        return url
    }

    private fun onWhewsFailure() {
        whewsFailCount++
        // 连续 3 次失败切备用站（两站大部分端点通用）
        if (whewsFailCount >= WHEWS_SWITCH_THRESHOLD) {
            whewsUseBackup = !whewsUseBackup
            whewsFailCount = 0
            AppLog.w("WHEWS 切换站点: ${if (whewsUseBackup) "备用" else "主站"}")
        }
    }

    private fun onWhewsOpen() {
        whewsFailCount = 0
    }

    /** 当前启用的源集合，由上层在设置变化时更新；parser 据此过滤 */
    @Volatile private var enabledSources: Set<QuakeSource> = emptySet()

    fun setEnabledSources(sources: Set<QuakeSource>) {
        enabledSources = sources
    }

    fun start() {
        if (running) return
        running = true
        AppLog.i("AggregateRemoteDataSource start")

        capquakeSocket = AggregateSocketClient(
            okHttpClient = okHttpClient,
            scope = scope,
            endpoint = ENDPOINT_CAPQUAKE,
            onText = { text ->
                val parsed = parser.parseCapquake(text, enabledSources)
                if (parsed != AggregateParser.Parsed.Ignored) _events.tryEmit(parsed)
            },
            listener = connectionListener("capquake"),
        )

        val whewsBaseListener = connectionListener("whews")
        whewsSocket = AggregateSocketClient(
            okHttpClient = okHttpClient,
            scope = scope,
            endpoint = ENDPOINT_WHEWS,
            onText = { text ->
                parser.parseWhews(text, enabledSources).forEach { parsed ->
                    if (parsed != AggregateParser.Parsed.Ignored) _events.tryEmit(parsed)
                }
            },
            endpointOnReconnect = { whewsEndpoint() },
            listener = object : AggregateSocketClient.Listener {
                override fun onOpen() {
                    onWhewsOpen()
                    whewsBaseListener.onOpen()
                }
                override fun onClosed(code: Int, reason: String) {
                    onWhewsFailure()
                    whewsBaseListener.onClosed(code, reason)
                }
                override fun onFailure(error: Throwable) {
                    onWhewsFailure()
                    whewsBaseListener.onFailure(error)
                }
            },
        )

        _connectionState.tryEmit("capquake" to ConnectionState.CONNECTING)
        _connectionState.tryEmit("whews" to ConnectionState.CONNECTING)
        capquakeSocket?.start()
        whewsSocket?.start()
    }

    fun stop() {
        running = false
        capquakeSocket?.stop()
        whewsSocket?.stop()
        capquakeSocket = null
        whewsSocket = null
        openSet.clear()
        whewsFailCount = 0
        whewsUseBackup = false
        AppLog.i("AggregateRemoteDataSource stop")
    }

    /** 网络恢复/看门狗触发：让处于退避等待中的两条聚合连接立即重连 */
    fun reconnectNow() {
        if (!running) return
        capquakeSocket?.reconnectNow()
        whewsSocket?.reconnectNow()
    }

    private fun connectionListener(name: String) = object : AggregateSocketClient.Listener {
        override fun onOpen() {
            openSet.add(name)
            _connectionState.tryEmit(name to ConnectionState.CONNECTED)
        }

        override fun onClosed(code: Int, reason: String) {
            openSet.remove(name)
            _connectionState.tryEmit(name to ConnectionState.DISCONNECTED)
        }

        override fun onFailure(error: Throwable) {
            openSet.remove(name)
            _connectionState.tryEmit(name to ConnectionState.DISCONNECTED)
        }
    }

    /** 启动快照：从 CAPQHT /v3/all 拉各源最新一条，补齐 WS 连上前/断线期间的事件 */
    suspend fun fetchSnapshot(): List<AggregateParser.Parsed> = runCatching {
        val request = okhttp3.Request.Builder().url(SNAPSHOT_CAPQUAKE).build()
        val response = okHttpClient.newCall(request).execute()
        response.use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            parser.parseCapquakeSnapshot(body, enabledSources)
        }
    }.getOrElse { t ->
        AppLog.w("聚合快照拉取失败: ${t.message}")
        emptyList()
    }

    companion object {
        const val ENDPOINT_CAPQUAKE = "wss://api.capquake.top/v3/ws/all"
        const val ENDPOINT_WHEWS = "wss://api.2v8.cn/ws/all"
        const val ENDPOINT_WHEWS_BACKUP = "wss://api.beecld.com/ws/all"
        const val SNAPSHOT_CAPQUAKE = "https://api.capquake.top/v3/all"
        /** WHEWS 连续失败多少次后切换主备站 */
        const val WHEWS_SWITCH_THRESHOLD = 3
    }
}
