package com.zhenzhi.quakesense.core.update

import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** 检查更新的结果。UI 用 when 分支穷尽处理。 */
sealed interface UpdateCheckResult {

    /** 有新版本可用 */
    data class Available(
        val manifest: UpdateManifest,
        val currentVersionCode: Int,
        /** 当前版本低于 minSupportedVersionCode，必须更新 */
        val isMandatory: Boolean,
    ) : UpdateCheckResult {
        /** 落后多少个版本号 */
        val versionsBehind: Int get() = manifest.versionCode - currentVersionCode
    }

    /** 已是最新 */
    data class UpToDate(val currentVersionCode: Int) : UpdateCheckResult

    /** 检查失败（网络/解析），不影响使用 */
    data class Failed(val message: String, val cause: Throwable? = null) : UpdateCheckResult
}

/**
 * 从远端拉取 update.json 并做版本比对。
 *
 * 为什么不走 GitHub API？
 *  - GitHub REST API 匿名访问有 60 次/小时的限流，用户一多就被打挂
 *  - GitHub Pages（<owner>.github.io）是纯静态托管 + CDN，不限流、更快
 * 默认清单地址为 GitHub Pages；用户在设置页填了自定义地址则优先用自定义的。
 * 代价是 CDN 有约 5 分钟缓存，所以请求时带 no-cache 并加时间戳参数。
 */
class UpdateChecker(
    private val client: OkHttpClient,
    private val dispatchers: AppDispatchers,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    },
) {

    suspend fun check(manifestUrl: String, currentVersionCode: Int): UpdateCheckResult =
        withContext(dispatchers.io) {
            if (manifestUrl.isBlank() || !manifestUrl.startsWith("http")) {
                return@withContext UpdateCheckResult.Failed("更新地址未配置")
            }

            val bustedUrl = buildString {
                append(manifestUrl)
                append(if (manifestUrl.contains('?')) '&' else '?')
                append("t=").append(System.currentTimeMillis())
            }

            val request = Request.Builder()
                .url(bustedUrl)
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Failed("更新检查失败（HTTP ${response.code}）")
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext UpdateCheckResult.Failed("更新信息为空")
                    }

                    val manifest = json.decodeFromString(UpdateManifest.serializer(), body)
                    if (!manifest.isValid) {
                        return@withContext UpdateCheckResult.Failed("更新信息不完整")
                    }

                    // 版本判定逻辑抽到 UpdateRules，方便单测；这里只负责网络与解析
                    val evaluated = UpdateRules.evaluate(manifest, currentVersionCode)
                    if (evaluated is UpdateCheckResult.Available) {
                        AppLog.i("发现新版本 ${manifest.versionName}(${manifest.versionCode})")
                    }
                    evaluated
                }
            } catch (e: IOException) {
                AppLog.w("检查更新网络失败: ${e.message}", e)
                UpdateCheckResult.Failed("网络不可用，检查更新失败", e)
            } catch (e: Exception) {
                AppLog.e("检查更新异常", e)
                UpdateCheckResult.Failed("更新信息解析失败", e)
            }
        }
}
