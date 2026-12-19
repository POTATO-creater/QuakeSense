package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.ServerTime
import com.zhenzhi.quakesense.core.network.model.SpecialReport
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
import com.zhenzhi.quakesense.core.network.model.UserLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

/**
 * 远端数据源：把 [WolfxApi] 的原始文本交给 [WolfxDtosParser]，统一包成 [ApiResult]。
 *
 * 所有网络异常都在这里被吃掉并转成用户能看懂的中文提示，
 * 上层 ViewModel 不需要写 try/catch。
 */
class WolfxRemoteDataSource(
    private val api: WolfxApi,
    private val parser: WolfxDtosParser,
    private val dispatchers: AppDispatchers,
) {

    suspend fun fetchCencEqList(): ApiResult<List<Earthquake>> =
        safeCall { parser.parseCencEqList(api.cencEqList()) }

    suspend fun fetchJmaEqList(): ApiResult<List<Earthquake>> =
        safeCall { parser.parseJmaEqList(api.jmaEqList()) }

    /**
     * 合并多源地震列表，按发震时刻倒序。
     *
     * 所有源**并发拉取**（所有请求合并成一批发出），总耗时取决于最慢的那个源，
     * 而不是各源耗时之和。单个源失败不影响其他源：只要有一个源成功就返回成功，
     * 失败的源会在日志里留痕，UI 上不阻断。
     */
    suspend fun fetchEarthquakes(sources: List<QuakeSource>): ApiResult<List<Earthquake>> =
        withContext(dispatchers.io) {
            val wolfxSources = sources.filter {
                it == QuakeSource.CENC || it == QuakeSource.JMA ||
                    it == QuakeSource.SC || it == QuakeSource.FJ || it == QuakeSource.CQ
            }
            if (wolfxSources.isEmpty()) return@withContext ApiResult.Success(emptyList())

            val results = coroutineScope {
                wolfxSources.map { source -> async { fetchWolfxSource(source) } }.awaitAll()
            }

            val merged = mutableListOf<Earthquake>()
            var lastFailure: ApiResult.Failure? = null
            var successCount = 0
            for (result in results) {
                when (result) {
                    is ApiResult.Success -> { successCount++; merged += result.data }
                    is ApiResult.Failure -> lastFailure = result
                }
            }

            when {
                successCount > 0 -> ApiResult.Success(merged.sortedByDescending { it.originTime })
                lastFailure != null -> lastFailure
                else -> ApiResult.Success(emptyList())
            }
        }

    /** 拉取单个 Wolfx 源并统一成列表结果（供并发合并用） */
    private suspend fun fetchWolfxSource(source: QuakeSource): ApiResult<List<Earthquake>> = when (source) {
        QuakeSource.CENC -> fetchCencEqList()
        QuakeSource.JMA -> fetchJmaEqList()
        // 地方台网只有预警：有有效预警就并入一条，无预警（null）也算成功但不加数据
        QuakeSource.SC, QuakeSource.FJ, QuakeSource.CQ ->
            when (val r = fetchLocalEewAsEarthquake(source)) {
                is ApiResult.Success -> ApiResult.Success(listOfNotNull(r.data))
                is ApiResult.Failure -> r
            }
        // 全球源由 GlobalQuakeRemoteDataSource 处理，这里安全跳过
        QuakeSource.UNKNOWN, QuakeSource.USGS, QuakeSource.EMSC,
        QuakeSource.CWA, QuakeSource.HKO, QuakeSource.GEONET, QuakeSource.BMKG ->
            ApiResult.Success(emptyList())
    }

    suspend fun fetchChinaEew(source: QuakeSource = QuakeSource.CENC): ApiResult<EewAlert?> =
        safeCall {
            val raw = when (source) {
                QuakeSource.SC -> api.scEew()
                QuakeSource.FJ -> api.fjEew()
                QuakeSource.CQ -> api.cqEew()
                else -> api.cencEew()
            }
            parser.parseChinaEew(raw, source)
        }

    suspend fun fetchJmaEew(): ApiResult<EewAlert?> =
        safeCall { parser.parseJmaEew(api.jmaEew()) }

    suspend fun fetchTsunami(): ApiResult<TsunamiStatus> =
        safeCall { parser.parseTsunami(api.jmaTsunami()) }

    suspend fun fetchSpecialReports(): ApiResult<List<SpecialReport>> =
        safeCall { parser.parseSpecialEq(api.jmaSpecialEq()) }

    /** 用户粗略位置（IP 反查，非 GPS） */
    suspend fun fetchUserLocation(): ApiResult<UserLocation> =
        safeCall {
            parser.parseGeoip(api.geoip())
                ?: throw IllegalStateException("定位数据为空")
        }

    /** 服务器标准时间 */
    suspend fun fetchServerTime(): ApiResult<ServerTime> =
        safeCall {
            parser.parseNtp(api.serverTime())
                ?: throw IllegalStateException("标准时间数据为空")
        }

    /**
     * 把地方台网当前预警转成一条地震列表条目。
     *
     * 官方只有 CENC/JMA 提供历史地震列表，四川/福建/重庆只提供预警（EEW）。
     * 为了让「全部数据源」在列表里可见，取当前有效预警生成一条记录；
     * 没有预警时返回 null（该源本地图/列表不显示，符合"无预警即无事件"语义）。
     */
    suspend fun fetchLocalEewAsEarthquake(source: QuakeSource): ApiResult<Earthquake?> =
        safeCall {
            val raw = when (source) {
                QuakeSource.SC -> api.scEew()
                QuakeSource.FJ -> api.fjEew()
                QuakeSource.CQ -> api.cqEew()
                else -> return@safeCall null
            }
            parser.parseChinaEew(raw, source)
                ?.takeIf { it.shouldNotify }   // 过滤训练报/取消报/空报
                ?.let { it.toEarthquake() }
        }

    // ------------------------------------------------------------------

    private suspend fun <T> safeCall(block: suspend () -> T): ApiResult<T> =
        withContext(dispatchers.io) {
            try {
                ApiResult.Success(block())
            } catch (e: IOException) {
                AppLog.w("网络请求失败: ${e.message}", e)
                ApiResult.Failure(ApiError.NETWORK, "网络连接失败，请检查网络后重试", e)
            } catch (e: HttpException) {
                AppLog.w("HTTP 错误: ${e.code()}", e)
                ApiResult.Failure(ApiError.HTTP, "服务器返回异常（HTTP ${e.code()}）", e)
            } catch (e: SerializationException) {
                AppLog.e("JSON 解析失败", e)
                ApiResult.Failure(ApiError.PARSE, "数据格式异常，可能是接口有变更", e)
            } catch (e: Exception) {
                AppLog.e("未知错误", e)
                ApiResult.Failure(ApiError.UNKNOWN, "未知错误：${e.message ?: "无描述"}", e)
            }
        }
}
