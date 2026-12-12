package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.network.model.SpecialReport
import com.zhenzhi.quakesense.core.network.model.TsunamiStatus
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
     * 单个源失败不影响其他源：只要有一个源成功就返回成功，
     * 失败的源会在日志里留痕，UI 上不阻断。
     */
    suspend fun fetchEarthquakes(sources: List<QuakeSource>): ApiResult<List<Earthquake>> =
        withContext(dispatchers.io) {
            val merged = mutableListOf<Earthquake>()
            var lastFailure: ApiResult.Failure? = null
            var successCount = 0

            for (source in sources) {
                val result = when (source) {
                    QuakeSource.CENC -> fetchCencEqList()
                    QuakeSource.JMA -> fetchJmaEqList()
                    else -> continue
                }
                when (result) {
                    is ApiResult.Success -> {
                        successCount++
                        merged += result.data
                    }
                    is ApiResult.Failure -> lastFailure = result
                }
            }

            when {
                successCount > 0 -> ApiResult.Success(merged.sortedByDescending { it.originTime })
                lastFailure != null -> lastFailure
                else -> ApiResult.Success(emptyList())
            }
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
