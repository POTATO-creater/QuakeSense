package com.zhenzhi.quakesense.core.update

import android.content.Context
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult
    data class Failure(val message: String, val cause: Throwable? = null) : DownloadResult
}

/**
 * 下载 APK 到应用私有目录。
 *
 * 四道防御：
 *  1. 校验 HTTP 状态码（GitHub Release 下载会 302 到 objects.githubusercontent.com）
 *  2. 每写一批数据检查一次协程是否取消 —— 用户退后台/切页面时不白下，也不写坏文件
 *  3. 大小快筛 + SHA-256 双重校验（[ApkVerifier]），挡住 404 网页与半截文件
 *  4. 下载失败立刻删残留文件，避免下次装到旧包
 *
 * 文件放 filesDir 而非 cacheDir：1GB 低端机在存储紧张时系统会清 cache，
 * 放到 filesDir 才不会因为"下完还没装就被回收"而失败。
 */
class ApkDownloader(
    private val context: Context,
    private val client: OkHttpClient,
    private val dispatchers: AppDispatchers,
) {

    suspend fun download(
        manifest: UpdateManifest,
        proxyPrefix: String = "",
        onProgress: (percent: Int) -> Unit = {},
    ): DownloadResult = withContext(dispatchers.io) {
        if (manifest.apkUrl.isBlank()) {
            return@withContext DownloadResult.Failure("下载地址为空")
        }

        val downloadUrl = UpdateUrls.applyProxy(manifest.apkUrl, proxyPrefix)
        AppLog.d("APK 下载源: $downloadUrl")

        val dir = File(context.filesDir, "update").apply { mkdirs() }
        val target = File(dir, "QuakeSense-${manifest.versionName.ifBlank { "latest" }}.apk")
        // 先清掉同名残留，避免 append 到旧文件后面
        if (target.exists()) target.delete()

        val request = Request.Builder().url(downloadUrl).build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext DownloadResult.Failure("下载失败（HTTP ${response.code}）")
                }
                val body = response.body ?: return@withContext DownloadResult.Failure("下载内容为空")
                val total = if (manifest.sizeBytes > 0) manifest.sizeBytes else body.contentLength()
                var downloaded = 0L
                var lastPercent = -1

                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            // 协程取消检查：OkHttp 的阻塞 read 不会自己响应取消，
                            // 每读一批就主动抛 CancellationException 中断写入。
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val percent = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }

                if (downloaded <= 0) {
                    target.delete()
                    return@withContext DownloadResult.Failure("下载内容为空")
                }

                // 双重校验：先大小快筛，再 SHA-256
                when (val verified = ApkVerifier.verify(target, manifest.sizeBytes, manifest.sha256)) {
                    is ApkVerifier.Result.Ok -> Unit
                    is ApkVerifier.Result.SizeMismatch -> {
                        AppLog.e(
                            "APK 大小校验失败: 实际 ${verified.actual} 字节, " +
                                "期望 ${verified.expected} 字节（可能是 404 网页或半截文件）",
                        )
                        target.delete()
                        return@withContext DownloadResult.Failure("安装包大小不符，请重试或检查更新源")
                    }
                    is ApkVerifier.Result.HashMismatch -> {
                        AppLog.e("APK 校验失败: 期望 ${verified.expected}, 实际 ${verified.actual}")
                        target.delete()
                        return@withContext DownloadResult.Failure("安装包校验失败，请重试")
                    }
                }

                AppLog.i("APK 下载完成: ${target.absolutePath} (${downloaded / 1024} KB)")
                DownloadResult.Success(target)
            }
        } catch (e: IOException) {
            target.delete()
            AppLog.w("APK 下载中断: ${e.message}", e)
            DownloadResult.Failure("下载中断，请检查网络", e)
        } catch (e: Exception) {
            target.delete()
            // 协程取消不要吞掉，交给上层处理
            if (!currentCoroutineContext().isActive) throw e
            AppLog.e("APK 下载异常", e)
            DownloadResult.Failure("下载出错：${e.message ?: "未知错误"}", e)
        }
    }
}
