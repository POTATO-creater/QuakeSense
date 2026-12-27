package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.database.EarthquakeDao
import com.zhenzhi.quakesense.core.database.toDomain
import com.zhenzhi.quakesense.core.database.toEntity
import com.zhenzhi.quakesense.core.network.AggregateParser
import com.zhenzhi.quakesense.core.network.AggregateRemoteDataSource
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.TsunamiAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 聚合源仓储（v0.2.0）：把两条聚合 WebSocket 的数据接入本地缓存与告警总线。
 *
 * 职责：
 *  1. 启动/停止聚合连接，启用源变化时同步给网络层
 *  2. 地震情报：定时批量落库，落库前与已有条目跨源去重
 *  3. 预警：转发到 [AggregateAlertBus]（EewService 并入弹窗），并落库一条列表记录
 *  4. 海啸：转发到 [AggregateAlertBus]（海啸页订阅）
 *
 * 省电/流畅度：帧解析在网络层已过滤关闭源；这里把写库攒成批（[FLUSH_INTERVAL_MS] 或
 * [FLUSH_BATCH_SIZE]），避免每条推送都触发一次 Room 写入 + 列表重组。
 */
class AggregateRepository(
    private val remote: AggregateRemoteDataSource,
    private val dao: EarthquakeDao,
    private val preferences: com.zhenzhi.quakesense.core.database.UserPreferences,
    private val scope: CoroutineScope,
    private val dispatchers: AppDispatchers,
    private val deduplicator: EarthquakeDeduplicator = EarthquakeDeduplicator,
) {
    private var collectionJob: Job? = null
    private var flushJob: Job? = null
    private val pendingInfo = mutableListOf<Earthquake>()
    @Volatile private var running = false

    /** 最近一次海啸告警（供海啸页冷启动直接读取，SharedFlow.replay 也可，但 StateFlow 更稳妥） */
    @Volatile private var latestTsunami: TsunamiAlert? = null
    fun currentTsunami(): TsunamiAlert? = latestTsunami

    fun start() {
        if (running) return
        running = true
        AppLog.i("AggregateRepository start")

        scope.launch(dispatchers.io) {
            // 同步当前启用源；之后设置变化时再更新
            val enabled = preferences.settings.first().sources
            remote.setEnabledSources(enabled)
            preferences.settings
                .onEach { remote.setEnabledSources(it.sources) }
                .launchIn(this)

            // 订阅连接状态
            remote.connectionState
                .onEach { (name, state) ->
                    AggregateAlertBus.updateConnection(
                        name, state == AggregateRemoteDataSource.ConnectionState.CONNECTED,
                    )
                }
                .launchIn(this)

            // 订阅聚合帧
            collectionJob = remote.events.onEach { parsed ->
                when (parsed) {
                    is AggregateParser.Parsed.Heartbeat,
                    is AggregateParser.Parsed.Mention,
                    is AggregateParser.Parsed.Ignored -> Unit
                    is AggregateParser.Parsed.Info -> synchronized(pendingInfo) {
                        pendingInfo += parsed.quake
                        if (pendingInfo.size >= FLUSH_BATCH_SIZE) flushPending()
                    }
                    is AggregateParser.Parsed.Eew -> handleEew(parsed.alert)
                    is AggregateParser.Parsed.Tsunami -> handleTsunami(parsed.alert)
                }
            }.launchIn(this)

            // 定时 flush
            flushJob = launch {
                while (running) {
                    delay(FLUSH_INTERVAL_MS)
                    flushPending()
                }
            }

            // 启动后拉一次快照，补齐连上前的最新事件
            val snapshot = remote.fetchSnapshot()
            snapshot.forEach { parsed ->
                if (parsed is AggregateParser.Parsed.Info) {
                    synchronized(pendingInfo) { pendingInfo += parsed.quake }
                }
            }
            flushPending()
            remote.start()
        }
    }

    fun stop() {
        running = false
        flushJob?.cancel()
        flushJob = null
        collectionJob?.cancel()
        collectionJob = null
        flushPending()
        remote.stop()
        AppLog.i("AggregateRepository stop")
    }

    /** 网络恢复/看门狗触发：立即重连退避中的聚合连接，并补一次快照 */
    fun reconnectNow() {
        if (!running) return
        remote.reconnectNow()
        scope.launch(dispatchers.io) {
            val snapshot = remote.fetchSnapshot()
            snapshot.forEach { parsed ->
                if (parsed is AggregateParser.Parsed.Info) {
                    synchronized(pendingInfo) { pendingInfo += parsed.quake }
                }
            }
            flushPending()
        }
    }

    private suspend fun handleEew(alert: EewAlert) {
        AggregateAlertBus.publishEew(alert)
        if (!alert.shouldNotify) return
        // 预警也在列表占一条，便于事后查看；toEarthquake 的 id 已含 eew: 前缀
        synchronized(pendingInfo) { pendingInfo += alert.toEarthquake() }
    }

    private fun handleTsunami(alert: TsunamiAlert) {
        latestTsunami = alert
        AggregateAlertBus.publishTsunami(alert)
    }

    /** 把待写条目与数据库已有条目合并去重后落库。 */
    private fun flushPending() {
        val batch: List<Earthquake>
        synchronized(pendingInfo) {
            if (pendingInfo.isEmpty()) return
            batch = pendingInfo.toList()
            pendingInfo.clear()
        }
        scope.launch(dispatchers.io) {
            runCatching {
                // 与近期已有条目合并去重：新条目与库内代表只保留一条
                val existing = dao.recent(RECENT_FOR_DEDUPE).map { it.toDomain() }
                val result = deduplicator.deduplicate(existing + batch)
                if (result.kept.isNotEmpty()) {
                    dao.upsertAll(result.kept.map { it.toEntity() })
                }
                if (result.removedIds.isNotEmpty()) {
                    dao.deleteByIds(result.removedIds.toList())
                }
            }.onFailure { t ->
                AppLog.w("聚合条目落库失败: ${t.message}")
            }
        }
    }

    /**
     * 手动触发一次快照刷新（下拉刷新时调用，补齐断线期间的事件）。
     */
    suspend fun refreshSnapshot() = withContext(dispatchers.io) {
        val enabled = preferences.settings.first().sources
        remote.setEnabledSources(enabled)
        val snapshot = remote.fetchSnapshot()
        snapshot.forEach { parsed ->
            if (parsed is AggregateParser.Parsed.Info) {
                synchronized(pendingInfo) { pendingInfo += parsed.quake }
            }
        }
        flushPending()
    }

    companion object {
        /** v0.2.4 性能：800ms→1200ms，减少 Room 写入与列表重组频次；预警仍走实时总线不受影响 */
        const val FLUSH_INTERVAL_MS = 1200L
        const val FLUSH_BATCH_SIZE = 20
        const val RECENT_FOR_DEDUPE = 150
    }
}
