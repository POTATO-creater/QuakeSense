package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException

/**
 * 全球/地区免费地震源远端数据源。
 *
 * 与 [WolfxRemoteDataSource] 同样的异常语义：网络/HTTP/解析错误统一转成 [ApiResult.Failure]，
 * 上层不用写 try/catch。单源失败由 Repository 隔离，不影响其他源。
 */
class GlobalQuakeRemoteDataSource(
    private val api: GlobalQuakeApi,
    private val parser: GlobalQuakeParser,
    private val dispatchers: AppDispatchers,
) {

    suspend fun fetch(source: QuakeSource): ApiResult<List<Earthquake>> = when (source) {
        QuakeSource.USGS -> safeCall { parser.parseUsgs(api.usgsFeed(GlobalQuakeApi.usgsQueryUrl())) }
        QuakeSource.EMSC -> safeCall { parser.parseEmsc(api.emscQuery(GlobalQuakeApi.URL_EMSC)) }
        QuakeSource.CWA -> safeCall { parser.parseExpTech(api.expTechReports(GlobalQuakeApi.URL_EXPTECH)) }
        QuakeSource.HKO -> safeCall { parser.parseHko(api.hkoEarthquakes(GlobalQuakeApi.URL_HKO)) }
        QuakeSource.GEONET -> safeCall { parser.parseGeoNet(api.geoNetQuakes(GlobalQuakeApi.URL_GEONET)) }
        QuakeSource.BMKG -> safeCall { parser.parseBmkg(api.bmkgQuakes(GlobalQuakeApi.URL_BMKG)) }
        else -> ApiResult.Success(emptyList())
    }

    /**
     * 历史查询：按时间窗 + 最小震级查 USGS，结果不落库（历史页直接展示）。
     * 复用 [safeCall] 的异常语义，UI 层无需 try/catch。
     */
    suspend fun queryHistory(
        startMs: Long,
        endMs: Long,
        minMagnitude: Double,
        limit: Int = 200,
    ): ApiResult<List<Earthquake>> = safeCall {
        val url = GlobalQuakeApi.historyQueryUrl(startMs, endMs, minMagnitude, limit)
        parser.parseUsgs(api.usgsFeed(url))
    }

    /** 并发拉取多个源（所有请求合并成一批发出），单源失败不影响其他源（与 Wolfx 的合并策略一致） */
    suspend fun fetchAll(sources: List<QuakeSource>): ApiResult<List<Earthquake>> =
        withContext(dispatchers.io) {
            if (sources.isEmpty()) return@withContext ApiResult.Success(emptyList())
            val results = coroutineScope {
                sources.map { source -> async { source to fetch(source) } }.awaitAll()
            }
            val merged = mutableListOf<Earthquake>()
            var lastFailure: ApiResult.Failure? = null
            var successCount = 0
            for ((source, result) in results) {
                when (result) {
                    is ApiResult.Success -> { successCount++; merged += result.data }
                    is ApiResult.Failure -> {
                        AppLog.w("全球源 $source 拉取失败：${result.message}")
                        lastFailure = result
                    }
                }
            }
            when {
                successCount > 0 -> ApiResult.Success(merged)
                lastFailure != null -> lastFailure
                else -> ApiResult.Success(emptyList())
            }
        }

    private suspend fun <T> safeCall(block: suspend () -> T): ApiResult<T> =
        withContext(dispatchers.io) {
            try {
                ApiResult.Success(block())
            } catch (e: IOException) {
                AppLog.w("全球源网络失败: ${e.message}", e)
                ApiResult.Failure(ApiError.NETWORK, "网络连接失败，请检查网络后重试", e)
            } catch (e: HttpException) {
                AppLog.w("全球源 HTTP 错误: ${e.code()}", e)
                ApiResult.Failure(ApiError.HTTP, "服务器返回异常（HTTP ${e.code()}）", e)
            } catch (e: SerializationException) {
                AppLog.e("全球源 JSON 解析失败", e)
                ApiResult.Failure(ApiError.PARSE, "数据格式异常，可能是接口有变更", e)
            } catch (e: Exception) {
                AppLog.e("全球源未知错误", e)
                ApiResult.Failure(ApiError.UNKNOWN, "未知错误：${e.message ?: "无描述"}", e)
            }
        }
}
