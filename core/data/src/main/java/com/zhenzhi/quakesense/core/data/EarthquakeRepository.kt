package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.DeviceProfile
import com.zhenzhi.quakesense.core.database.EarthquakeDao
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.database.toDomain
import com.zhenzhi.quakesense.core.database.toEntity
import com.zhenzhi.quakesense.core.network.WolfxRemoteDataSource
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.ServerTime
import com.zhenzhi.quakesense.core.network.model.SpecialReport
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    private val dao: EarthquakeDao,
    private val preferences: UserPreferences,
    private val dispatchers: AppDispatchers,
    /** 设备分级：低端机自动收紧列表条数与缓存天数 */
    private val deviceProfile: DeviceProfile.Profile = DeviceProfile.derive(false, 192),
) {

    val settings: Flow<UserSettings> = preferences.settings

    /** 列表：始终从本地数据库读，保证首屏不空白。条数随设备分级调整 */
    fun observeEarthquakes(limit: Int = deviceProfile.listLimit): Flow<List<Earthquake>> =
        dao.observeRecent(limit).map { entities -> entities.map { it.toDomain() } }

    suspend fun findById(id: String): Earthquake? = withContext(dispatchers.io) {
        dao.findById(id)?.toDomain()
    }

    /**
     * 拉取当前设置的数据源并落库。
     * @param force 忽略节流强制刷新（下拉刷新时用）
     */
    suspend fun refresh(force: Boolean = false): ApiResult<Int> = withContext(dispatchers.io) {
        val currentSettings = preferences.settings.first()

        val result = remote.fetchEarthquakes(currentSettings.sources.toList())
        when (result) {
            is ApiResult.Success -> {
                val items = result.data
                if (items.isNotEmpty()) {
                    dao.upsertAll(items.map { it.toEntity() })
                    // 只保留最近 N 天缓存（低端机 3 天 / 正常 7 天），避免数据库无限增长
                    dao.deleteOlderThan(deviceProfile.cacheCutoffMs)
                }
                AppLog.d("refresh ok, ${items.size} items")
                ApiResult.Success(items.size)
            }

            is ApiResult.Failure -> result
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
            QuakeSource.UNKNOWN -> emptyList()
        }
        dao.upsertAll(items.map { it.toEntity() })
        ApiResult.Success(items.size)
    }

    suspend fun fetchJapanEew(): ApiResult<EewAlert?> = remote.fetchJmaEew()

    suspend fun fetchChinaEew(source: QuakeSource): ApiResult<EewAlert?> = remote.fetchChinaEew(source)

    suspend fun fetchTsunami(): ApiResult<TsunamiStatus> = remote.fetchTsunami()

    suspend fun fetchSpecialReports(): ApiResult<List<SpecialReport>> = remote.fetchSpecialReports()

    /** 用户粗略位置（IP 反查，非 GPS） */
    suspend fun fetchUserLocation(): ApiResult<UserLocation> = remote.fetchUserLocation()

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
}
