package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.DeviceProfile
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.location.LocationFix
import com.zhenzhi.quakesense.core.location.SystemLocationProvider
import com.zhenzhi.quakesense.core.database.EarthquakeDao
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.database.toDomain
import com.zhenzhi.quakesense.core.database.toEntity
import com.zhenzhi.quakesense.core.network.GlobalQuakeRemoteDataSource
import com.zhenzhi.quakesense.core.network.WolfxRemoteDataSource
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.ServerTime
import com.zhenzhi.quakesense.core.network.model.SpecialReport
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * 地震数据的唯一入口。
 *
 * 策略：**离线优先（offline-first）**
 *   1. 列表页订阅 [observeEarthquakes]，数据来自 Room，进 App 立刻有内容（哪怕没网）
 *   2. 同时触发 [refresh]，成功后写回 Room，列表自动更新
 *   3. 网络失败不清缓存，用户看到的还是上次的数据 + 一条错误提示
 *
 * 这一层是 feature 模块唯一允许依赖的数据层，
 * feature 不许直接碰 Retrofit 或 Room。
 */
class EarthquakeRepository(
    private val remote: WolfxRemoteDataSource,
    /** 全球/地区免费源（USGS/EMSC/CWA/HKO）。可空：部分单测只关心 Wolfx 数据 */
    private val globalRemote: GlobalQuakeRemoteDataSource? = null,
    private val dao: EarthquakeDao,
    private val preferences: UserPreferences,
    private val dispatchers: AppDispatchers,
    /** 设备分级：低端机自动收紧列表条数与缓存天数 */
    private val deviceProfile: DeviceProfile.Profile = DeviceProfile.derive(false, 192),
    /** 安卓系统定位。可空：某些单测只关心地震数据，不需要真的定位硬件 */
    private val systemLocation: SystemLocationProvider? = null,
) {

    val settings: Flow<UserSettings> = preferences.settings

    /**
     * 只订阅「启用源集合」（v0.1.5 性能）：
     * 主题、滑块阈值等其它设置写入时不会触发列表/地图重新过滤与解析。
     */
    private val enabledSources: Flow<Set<QuakeSource>> = preferences.settings
        .map { it.sources }
        .distinctUntilChanged()

    /**
     * 列表：始终从本地数据库读，保证首屏不空白。条数随设备分级调整。
     *
     * v0.1.3：读取时按 [UserSettings.sources] 过滤——用户在设置页关闭某源后，
     * 即使数据库里还残留该源旧缓存，也不会在主页/地图显示。
     * v0.1.5：实体→领域解析下沉到 IO 线程，避免主线程解析上百条记录造成掉帧。
     */
    fun observeEarthquakes(limit: Int = deviceProfile.listLimit): Flow<List<Earthquake>> =
        combine(dao.observeRecent(limit), enabledSources) { entities, enabled ->
            entities.filter { isSourceEnabled(it.source, enabled) }
                .map { it.toDomain() }
        }.flowOn(dispatchers.io)

    /**
     * 按单个数据源读取完整列表（v0.1.3）。
     *
     * 「全部」视图受全局 limit 截断、全球源条目又多，CENC/JMA 会被挤出前 N 条；
     * 按源筛选时绕开这个截断直接查该源，才能看到完整记录（如中国台网 50 条）。
     * 同样按启用源过滤：已关闭的源即使点筛选 chip 也不会显示残留数据。
     */
    fun observeBySource(source: QuakeSource, limit: Int = 50): Flow<List<Earthquake>> =
        combine(dao.observeBySource(source.name, limit), enabledSources) { entities, enabled ->
            if (source !in enabled) emptyList()
            else entities.filter { isSourceEnabled(it.source, enabled) }
                .map { it.toDomain() }
        }.flowOn(dispatchers.io)

    suspend fun findById(id: String): Earthquake? = withContext(dispatchers.io) {
        dao.findById(id)?.toDomain()
    }

    /**
     * 拉取当前设置的数据源并落库。
     * @param force 忽略节流强制刷新（下拉刷新时用）
     */
    suspend fun refresh(force: Boolean = false): ApiResult<Int> = withContext(dispatchers.io) {
        // v0.0.8 一次性迁移：老用户升级后把 4 个全球源并入选择（幂等、只执行一次）。
        // 必须在读 sources 之前完成，否则首次刷新仍按旧选择拉取，全球源依旧没数据。
        preferences.migrateGlobalSourcesOnce()
        // v0.1.2 一次性迁移：老用户升级后把 GeoNet/BMKG 并入选择（幂等、只执行一次）
        preferences.migrateNewSourcesOnceV012()
        // v0.2.0 一次性迁移：老用户升级后把聚合情报/预警/海啸源并入选择
        preferences.migrateNewSourcesOnceV020()
        val currentSettings = preferences.settings.first()
        val allSources = currentSettings.sources.toList()

        // 按数据域分流：Wolfx 源走 original，全球/地区源走 globalRemote。
        // 两个数据源各自内部已做「单源失败不影响其他源」，这里再合并一次。
        val wolfxSources = allSources.filter { !it.isGlobal }
        val globalSources = allSources.filter { it.isGlobal }

        // 两大域并发拉取（所有请求合并成一批发出），总耗时取最慢的一路
        val (wolfxResult, globalResult) = coroutineScope {
            val wolfxDeferred = async { remote.fetchEarthquakes(wolfxSources) }
            val globalDeferred = async {
                if (globalSources.isNotEmpty() && globalRemote != null) {
                    globalRemote.fetchAll(globalSources)
                } else {
                    ApiResult.Success(emptyList<Earthquake>())
                }
            }
            wolfxDeferred.await() to globalDeferred.await()
        }

        val merged = mutableListOf<Earthquake>()
        var anySuccess = false
        var lastFailure: ApiResult.Failure? = null
        for (result in listOf<ApiResult<List<Earthquake>>>(wolfxResult, globalResult)) {
            when (result) {
                is ApiResult.Success -> { anySuccess = true; merged += result.data }
                is ApiResult.Failure -> lastFailure = result
            }
        }

        when {
            anySuccess -> {
                val items = merged.distinctBy { it.id }
                if (items.isNotEmpty()) {
                    dao.upsertAll(items.map { it.toEntity() })
                    // 只保留最近 N 天缓存（低端机 3 天 / 正常 7 天），避免数据库无限增长
                    dao.deleteOlderThan(deviceProfile.cacheCutoffMs)
                }
                // v0.1.3：清掉已关闭数据源的残留缓存，避免主页/地图仍显示用户不想看的源。
                // allSources 可能为迁移后的默认集，非空；即使为空也安全（NOT IN 空集会删全部，
                // 但 setSources 保证至少一个源，这里只是防御性地跳过）。
                if (allSources.isNotEmpty()) {
                    dao.deleteSourcesNotIn(allSources.map { it.name })
                }
                AppLog.d("refresh ok, ${items.size} items (wolfx=${wolfxSources.size}, global=${globalSources.size})")
                ApiResult.Success(items.size)
            }
            lastFailure != null -> lastFailure
            else -> ApiResult.Success(0)
        }
    }

    /** 拉取单个数据源的列表（设置页里「测试连接」会用） */
    suspend fun refreshSource(source: QuakeSource): ApiResult<Int> = withContext(dispatchers.io) {
        val items: List<Earthquake> = when (source) {
            QuakeSource.CENC -> when (val r = remote.fetchCencEqList()) {
                is ApiResult.Success -> r.data
                is ApiResult.Failure -> return@withContext r
            }
            QuakeSource.JMA -> when (val r = remote.fetchJmaEqList()) {
                is ApiResult.Success -> r.data
                is ApiResult.Failure -> return@withContext r
            }
            QuakeSource.SC, QuakeSource.FJ, QuakeSource.CQ ->
                when (val r = remote.fetchLocalEewAsEarthquake(source)) {
                    is ApiResult.Success -> listOfNotNull(r.data)
                    is ApiResult.Failure -> return@withContext r
                }
            QuakeSource.USGS, QuakeSource.EMSC, QuakeSource.CWA, QuakeSource.HKO,
            QuakeSource.GEONET, QuakeSource.BMKG -> {
                val gr = globalRemote ?: return@withContext ApiResult.Failure(
                    ApiError.UNKNOWN, "全球数据源未初始化",
                )
                when (val r = gr.fetch(source)) {
                    is ApiResult.Success -> r.data
                    is ApiResult.Failure -> return@withContext r
                }
            }
            // v0.2.0 聚合源走聚合 WS 通道，没有独立 HTTP 拉取实现；此处安全跳过
            else -> emptyList()
        }
        dao.upsertAll(items.map { it.toEntity() })
        ApiResult.Success(items.size)
    }

    suspend fun fetchJapanEew(): ApiResult<EewAlert?> = remote.fetchJmaEew()

    suspend fun fetchChinaEew(source: QuakeSource): ApiResult<EewAlert?> = remote.fetchChinaEew(source)

    suspend fun fetchTsunami(): ApiResult<TsunamiStatus> = remote.fetchTsunami()

    suspend fun fetchSpecialReports(): ApiResult<List<SpecialReport>> = remote.fetchSpecialReports()

    /** 用户粗略位置（仅 IP 反查，非 GPS）。供设置页/降级路径显式调用 */
    suspend fun fetchUserLocation(): ApiResult<UserLocation> = remote.fetchUserLocation()

    /**
     * 按用户设置的模式解析当前位置（地图页入口）。
     *
     * - [LocationMode.IP]：直接走 geoip.php 粗定位；
     * - [LocationMode.SYSTEM]：优先系统定位，失败时按下表处理：
     *    * 权限拒绝 / 定位开关关闭 → 原样返回失败，UI 弹授权/开启引导（此时静默降级会让用户永远不知道为啥不准）；
     *    * 其他失败（超时、无 fix）→ 降级 IP，保证地图上始终有蓝点。
     *
     * 系统定位返回的 WGS84 经纬度被包装成 [UserLocation]，source 标注 GPS/NETWORK，
     * 与 IP 定位共用同一模型，上层无需区分。
     */
    suspend fun resolveLocation(mode: LocationMode): ApiResult<UserLocation> {
        if (mode == LocationMode.IP) return remote.fetchUserLocation()

        val provider = systemLocation
        if (provider == null) {
            AppLog.w("请求系统定位但未注入 SystemLocationProvider，降级 IP")
            return remote.fetchUserLocation()
        }

        return when (val result = provider.currentLocation()) {
            is ApiResult.Success -> ApiResult.Success(result.data.toUserLocation())
            is ApiResult.Failure -> {
                if (result.code == ApiError.PERMISSION_DENIED || result.code == ApiError.LOCATION_DISABLED) {
                    // 权限/开关问题：不静默降级，交给 UI 提示用户去授权
                    result
                } else {
                    AppLog.w("系统定位失败（${result.message}），降级 IP 粗定位")
                    remote.fetchUserLocation()
                }
            }
        }
    }

    private fun LocationFix.toUserLocation(): UserLocation = UserLocation(
        latitude = latitude,
        longitude = longitude,
        source = source,
        accuracyMeters = accuracyMeters,
    )

    /** 服务器标准时间 */
    suspend fun fetchServerTime(): ApiResult<ServerTime> = remote.fetchServerTime()

    /**
     * 系统内存紧张时调用：只删过期缓存，保留近期数据。
     * 与 [clearCache] 的区别是这里不把用户当前能看到的记录全清掉。
     */
    suspend fun trimCache() = withContext(dispatchers.io) {
        dao.deleteOlderThan(deviceProfile.cacheCutoffMs)
    }

    suspend fun clearCache() = withContext(dispatchers.io) { dao.clear() }

    /**
     * 导出全部缓存为 CSV（v0.1.2）。表头固定，字段含来源、震级、震度、发震时刻等。
     * 走 IO 线程读库，转义规则见 [csvEscape]（纯函数，便于单测）。
     */
    suspend fun exportCsv(): String = withContext(dispatchers.io) {
        val rows = dao.all()
        val sb = StringBuilder()
        sb.append("id,source,event_id,place,magnitude,depth,intensity,intensity_scale,origin_time,report_time,info\n")
        for (e in rows) {
            sb.append(listOf(
                e.id, e.source, e.eventId, e.place, e.magnitudeRaw, e.depthRaw,
                e.intensityRaw, e.intensityScale,
                e.originTime?.let { java.time.Instant.ofEpochMilli(it).toString() }.orEmpty(),
                e.reportTime?.let { java.time.Instant.ofEpochMilli(it).toString() }.orEmpty(),
                e.info,
            ).joinToString(",") { csvEscape(it) }).append('\n')
        }
        sb.toString()
    }
}

/**
 * 实体里存的 source.name 字符串是否属于当前启用源（v0.1.3）。
 * 解析失败（未知源）视为不启用、不展示——避免关闭源后残留的旧数据仍出现在主页/地图。
 * 纯函数，便于单测。
 */
internal fun isSourceEnabled(stored: String, enabled: Set<QuakeSource>): Boolean =
    runCatching { QuakeSource.valueOf(stored) }.getOrDefault(QuakeSource.UNKNOWN) in enabled

/** CSV 字段转义：含逗号/引号/换行时用双引号包裹，内部引号 doubled。 */
fun csvEscape(value: String): String {
    val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
}
