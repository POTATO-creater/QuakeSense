package com.zhenzhi.quakesense.core.update

import android.content.Context
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult
    data class Failure(val message: String, val cause: Throwable? = null) : DownloadResult
}

/**
 * 下载 APK 到应用私有缓存目录。
 *
 * 三个必须做的防御：
 *  1. 校验 HTTP 状态码（GitHub Release 的下载链接会 302 到 objects.githubusercontent.com）
 *  2. 校验 SHA-256（半截文件装上去会 "解析包出错"，校验能提前拦住）
 *  3. 下载失败要删掉残留文件（否则下次可能装到旧包）
 */
class ApkDownloader(
    private val context: Context,
    private val client: OkHttpClient,
    private val dispatchers: AppDispatchers,
) {

    suspend fun download(
        manifest: UpdateManifest,
        onProgress: (percent: Int) -> Unit = {},
    ): DownloadResult = withContext(dispatchers.io) {
        if (manifest.apkUrl.isBlank()) {
            return@withContext DownloadResult.Failure("下载地址为空")
        }

        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val target = File(dir, "QuakeSense-${manifest.versionName.ifBlank { "latest" }}.apk")
        // 先清掉同名残留，避免 append 到旧文件后面
        if (target.exists()) target.delete()

        val request = Request.Builder().url(manifest.apkUrl).build()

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
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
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

                // SHA-256 校验
                if (manifest.sha256.isNotBlank()) {
                    val actual = sha256Of(target)
                    if (!actual.equals(manifest.sha256, ignoreCase = true)) {
                        AppLog.e("APK 校验失败: 期望 ${manifest.sha256}, 实际 $actual")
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
            AppLog.e("APK 下载异常", e)
            DownloadResult.Failure("下载出错：${e.message ?: "未知错误"}", e)
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val DEFAULT_BUFFER_SIZE = 8 * 1024
    }
}
