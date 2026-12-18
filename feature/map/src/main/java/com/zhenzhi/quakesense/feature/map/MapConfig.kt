package com.zhenzhi.quakesense.feature.map

import android.content.Context
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.DeviceProfile
import org.osmdroid.config.Configuration
import java.io.File

/**
 * osmdroid 全局配置 —— 必须在创建任何 [org.osmdroid.views.MapView] 之前调用。
 *
 * 两个关键取舍：
 *  1. 瓦片缓存放 **应用内部 cacheDir**，而不是外部存储根目录。
 *     这样不需要申请 WRITE_EXTERNAL_STORAGE（Android 10+ 上那权限几乎拿不到），
 *     卸载 App 时缓存自动清除，也不会污染用户相册/下载目录。
 *  2. User-Agent 必须显式设置：osmdroid 会拒绝默认 UA 的瓦片请求，
 *     不少 OSM 瓦片服务也会对无标识客户端限流。
 *
 * 为什么缓存策略对 1GB 机型重要：
 *  瓦片是 PNG，默认级别的整片中国+日本视野大约几百 KB~几 MB。放内存会挤占
 *  EEW 前台服务的存活空间；放内部缓存则由系统按 LRU 回收，内存压力最小。
 */
object MapConfig {

    @Volatile
    private var configured = false

    fun configure(context: Context) {
        if (configured) return
        synchronized(this) {
            if (configured) return
            val appContext = context.applicationContext
            val base = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
            val tiles = File(base, "tiles").apply { mkdirs() }

            val lowRam = DeviceProfile.from(appContext).isLowRam
            Configuration.getInstance().apply {
                // 格式：<产品>/<版本> (<平台>; <联系标识>)。别用默认值，否则瓦片服务可能 403。
                userAgentValue = "QuakeSense/5.0 (Android; com.zhenzhi.quakesense)"
                osmdroidBasePath = base
                osmdroidTileCache = tiles

                // ---- 性能收紧（卡顿优化的核心）----
                // 下载线程：osmdroid 默认 2 下载/2 文件线程。低端机并发下载会抢占 CPU 和堆，
                // 收紧到 2/1，减少主线程被 GC 打断的几率。
                tileDownloadThreads = 2
                tileFileSystemThreads = 1
                // 内存缓存瓦片数：默认 900 张，每张解码后占几十~上百 KB，低配机堆压力巨大。
                // 降到低配 200 / 正常 400，画面照样流畅，但内存峰值大幅下降。
                cacheMapTileCount = if (lowRam) 200.toShort() else 400.toShort()
                // 磁盘缓存上限：低配 32MB / 正常 64MB，超过后 lru 自动裁剪，避免吃满存储。
                tileFileSystemCacheMaxBytes = if (lowRam) 32L * 1024 * 1024 else 64L * 1024 * 1024
                tileFileSystemCacheTrimBytes = if (lowRam) 24L * 1024 * 1024 else 48L * 1024 * 1024
            }
            configured = true
            AppLog.i("osmdroid 已配置（lowRam=$lowRam），瓦片缓存目录：${tiles.absolutePath}")
        }
    }
}
