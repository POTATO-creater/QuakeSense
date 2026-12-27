package com.zhenzhi.quakesense.feature.map

import android.os.SystemClock
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.network.model.ServerTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 标准时钟：服务器时间校准 + 本地走秒。
 *
 * 设计要点（关系到地图卡顿）：
 *  - 时钟状态 [ClockState] 是独立的 StateFlow，每 1 秒才变一次；
 *  - 地图页把它单独 collect 到「时间条」这个小组件，地震列表 [MapUiState] 完全不受影响，
 *    所以每秒 tick 不会触发地图 Marker 重建（这是 v0.0.5 卡顿优化必须守住的边界）。
 *
 * 走秒原理：
 *  1. 启动时请求 ntp.json 拿到服务器 timestamp（毫秒）
 *  2. 记下此刻的 SystemClock.elapsedRealtime() 作为本地基准
 *  3. 显示时间 = 服务器时间 + (当前 elapsedRealtime - 基准)，避免每帧请求网络
 *  4. 断网/请求失败：用最后一次校准值继续走；从未成功则退回设备本地时间并标注"未校准"
 */
class ServerClock(
    private val repository: EarthquakeRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ClockState())
    val state: StateFlow<ClockState> = _state.asStateFlow()

    /** 服务器校准时刻对应的 Instant；null 表示尚未校准成功 */
    private var serverInstant: Instant? = null
    /** 校准那一刻的本地单调时钟（毫秒），单调时钟不受用户改系统时间影响 */
    private var baseElapsedMs: Long = 0L
    /** 每秒自增的 tick，仅用于驱动地图 P/S 波前重绘，不参与任何数据计算 */
    private var tick: Long = 0L

    private val fmtCst = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.ofOffset("UTC", ZoneOffset.ofHours(8)))
    private val fmtJst = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.ofOffset("UTC", ZoneOffset.ofHours(9)))
    private val fmtDateCst = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.ofOffset("UTC", ZoneOffset.ofHours(8)))

    /** 进入页面时启动：先校时，再每秒走秒 */
    fun start() {
        calibrate()
        scope.launch {
            while (true) {
                delay(TICK_MS)
                val now = currentInstant()
                _state.value = ClockState(
                    cstTime = fmtCst.format(now),
                    jstTime = fmtJst.format(now),
                    cstDate = fmtDateCst.format(now),
                    calibrated = serverInstant != null,
                    tick = ++tick,
                )
            }
        }
    }

    /** 手动重新校准（点时间条时调用） */
    fun recalibrate() {
        calibrate()
    }

    private fun calibrate() {
        scope.launch {
            when (val result = repository.fetchServerTime()) {
                is ApiResult.Success -> applyServerTime(result.data)
                is ApiResult.Failure -> {
                    // 校时失败：如果从没成功过，也先把设备本地时间显示出来，别空着
                    if (serverInstant == null) {
                        _state.value = ClockState(
                            cstTime = fmtCst.format(Instant.now()),
                            jstTime = fmtJst.format(Instant.now()),
                            cstDate = fmtDateCst.format(Instant.now()),
                            calibrated = false,
                        )
                    }
                }
            }
        }
    }

    private fun applyServerTime(serverTime: ServerTime) {
        serverInstant = Instant.ofEpochMilli(serverTime.timestampMs)
        baseElapsedMs = SystemClock.elapsedRealtime()
    }

    /** 当前应当显示的时间：校准值 + 本地流逝时间；未校准则退回设备时间 */
    private fun currentInstant(): Instant {
        val base = serverInstant ?: return Instant.now()
        val elapsed = SystemClock.elapsedRealtime() - baseElapsedMs
        return base.plusMillis(elapsed)
    }

    companion object {
        private const val TICK_MS = 1_000L
    }
}

/** 时钟的 UI 快照。只有时间字符串变化，不含任何地震数据。 */
data class ClockState(
    val cstTime: String = "--:--:--",
    val jstTime: String = "--:--:--",
    val cstDate: String = "----",
    /** true=已用服务器时间校准；false=用设备本地时间（断网或未校时） */
    val calibrated: Boolean = false,
    /** 每秒自增，用于驱动 P/S 波前动画重绘 */
    val tick: Long = 0L,
)
