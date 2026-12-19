package com.zhenzhi.quakesense.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.core.content.ContextCompat
import com.zhenzhi.quakesense.core.common.ApiError
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.LocationSource
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * 安卓系统自带定位（GPS + 网络），不依赖 Google Play 服务，国内机型可用。
 *
 * 为什么自己封 LocationManager 而不是用 FusedLocationProviderClient：
 *  - Fused 依赖 GMS，国内大量机型无 GMS 会被判为不可用；
 *  - 我们只需要"进地图页拿一次当前位置"，不需要连续跟踪，LocationManager 足够且更轻。
 *
 * 单次定位策略（省电，适配 1GB 低端机）：
 *  1. 先看 lastKnownLocation：若足够新（[FRESH_LAST_KNOWN_MS]）且精度可接受，直接返回，零耗电；
 *  2. 否则同时向 GPS / NETWORK 请求更新，拿到第一个满足精度的 fix 立刻移除监听；
 *  3. 硬超时 [FIX_TIMEOUT_MS] 后移除监听：宁可返回较粗的结果，也不让 GPS 一直开着；
 *  4. job 被取消（离开页面）时同样移除监听，杜绝后台偷偷定位。
 *
 * 返回的经纬度是 WGS84，上图前由 feature:map 转成 GCJ-02 与高德底图对齐。
 */
class SystemLocationProvider(
    private val context: Context,
    private val dispatchers: AppDispatchers,
) {
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    /** 是否已授予精确定位或粗略定位权限 */
    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /** 系统定位总开关是否打开 */
    fun isLocationEnabled(): Boolean = runCatching {
        locationManager?.isLocationEnabled == true
    }.getOrDefault(false)

    /**
     * 拿一次当前位置。
     *
     * @param maxAgeMs lastKnownLocation 的最大容忍年龄；项目里进页面用 60s，手动刷新用 10s
     */
    suspend fun currentLocation(maxAgeMs: Long = FRESH_LAST_KNOWN_MS): ApiResult<LocationFix> =
        withContext(dispatchers.io) {
            val lm = locationManager
            if (lm == null) {
                return@withContext ApiResult.Failure(
                    ApiError.LOCATION_DISABLED, "设备不支持定位",
                )
            }
            if (!hasPermission()) {
                return@withContext ApiResult.Failure(
                    ApiError.PERMISSION_DENIED, "未授予定位权限",
                )
            }
            if (!isLocationEnabled()) {
                return@withContext ApiResult.Failure(
                    ApiError.LOCATION_DISABLED, "系统定位未开启，请在设置中打开位置服务",
                )
            }

            // 1) 先看缓存定位，够新就直接返回（零耗电，cover 大多数场景）
            val cached = bestLastKnown(lm)
            if (cached != null && System.currentTimeMillis() - cached.time <= maxAgeMs) {
                AppLog.d("系统定位命中 lastKnown：${cached.provider} 精度 ${cached.accuracy}m")
                return@withContext ApiResult.Success(cached.toFix())
            }

            // 2) 主动请求一次精确位置；失败时退回较旧的缓存（总比没有强）
            when (val fresh = requestSingleFix(lm)) {
                is ApiResult.Success -> fresh
                is ApiResult.Failure -> {
                    if (cached != null) {
                        AppLog.w("实时定位失败，退回较旧缓存：${fresh.message}")
                        ApiResult.Success(cached.toFix())
                    } else {
                        fresh
                    }
                }
            }
        }

    /** 从所有 provider 的 lastKnown 里挑最新的一条 */
    private fun bestLastKnown(lm: LocationManager): Location? {
        val candidates = mutableListOf<Location>()
        for (provider in candidateProviders(lm)) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            candidates += loc
        }
        return candidates.maxByOrNull { it.time }
    }

    /** 可用 provider 列表：GPS 优先，网络兜底 */
    private fun candidateProviders(lm: LocationManager): List<String> = buildList {
        if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
    }

    /**
     * 单次主动定位：第一个满足精度的 fix 或超时即返回，然后立刻移除监听。
     *
     * 用独立的 HandlerThread 跑 location 回调，避免主线程被系统回调打断；
     * 用 suspendCancellableCoroutine 的 invokeOnCancellation 保证离开页面时清理。
     */
    private suspend fun requestSingleFix(lm: LocationManager): ApiResult<LocationFix> {
        val providers = candidateProviders(lm)
        if (providers.isEmpty()) {
            return ApiResult.Failure(ApiError.LOCATION_DISABLED, "没有可用的定位方式")
        }

        val thread = HandlerThread("QuakeSense-Location").apply { start() }
        val callbackLooper: Looper = thread.looper
        val timeoutHandler = Handler(Looper.getMainLooper())

        return try {
            suspendCancellableCoroutine { cont ->
                val listener = FixListener(cont, providers, lm)
                for (provider in providers) {
                    runCatching {
                        lm.requestLocationUpdates(provider, 0L, 0f, listener, callbackLooper)
                    }.onFailure { AppLog.w("注册 $provider 定位失败：${it.message}") }
                }

                val timeoutRunnable = Runnable {
                    if (cont.isActive) {
                        val best = listener.best()
                        if (best != null) {
                            cont.resume(ApiResult.Success(best.toFix()))
                        } else {
                            cont.resume(
                                ApiResult.Failure(ApiError.LOCATION_DISABLED, "定位超时，请到开阔处重试"),
                            )
                        }
                        listener.removeFrom()
                    }
                }
                timeoutHandler.postDelayed(timeoutRunnable, FIX_TIMEOUT_MS)

                cont.invokeOnCancellation {
                    timeoutHandler.removeCallbacks(timeoutRunnable)
                    listener.removeFrom()
                }
            }
        } finally {
            // 协程结束（含超时/取消）后停掉HandlerThread，避免线程泄漏
            timeoutHandler.removeCallbacksAndMessages(null)
            runCatching { callbackLooper.quit() }
        }
    }

    /** 收集第一个合格 fix；期间保留最优结果，供超时兜底 */
    private class FixListener(
        private val cont: CancellableContinuation<ApiResult<LocationFix>>,
        private val providers: List<String>,
        private val lm: LocationManager,
    ) : LocationListener {
        @Volatile
        private var settled = false
        @Volatile
        private var bestLocation: Location? = null

        override fun onLocationChanged(location: Location) {
            if (settled || !cont.isActive) return
            // 过滤明显异常的坐标
            if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return
            if (bestLocation == null || location.accuracy < bestLocation!!.accuracy) {
                bestLocation = location
            }
            // 精度够好就立刻收工（GPS 首次 fix 常常不准，给它一点余量）
            if (location.accuracy <= ACCEPTABLE_ACCURACY_M) {
                settled = true
                cont.resume(ApiResult.Success(location.toFix()))
                removeFrom()
            }
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit

        fun best(): Location? = bestLocation

        fun removeFrom() {
            for (provider in providers) {
                runCatching { lm.removeUpdates(this@FixListener) }
            }
        }
    }

    companion object {
        /** lastKnown 直接复用的年龄上限：1 分钟内认为仍有效 */
        const val FRESH_LAST_KNOWN_MS = 60_000L
        /** 主动定位硬超时：8 秒，防止低端机 GPS 冷启动拖太久 */
        private const val FIX_TIMEOUT_MS = 8_000L
        /** 可接受的定位精度（米）：优于这个值与 30 米差不多，够地图用了 */
        private const val ACCEPTABLE_ACCURACY_M = 30f
    }
}

/** 一次系统定位的结果（WGS84），由 Repository 转成 UserLocation 领域模型 */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val source: LocationSource,
)

private fun Location.toFix(): LocationFix = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy else 0f,
    source = if (provider == LocationManager.GPS_PROVIDER) LocationSource.GPS else LocationSource.NETWORK,
)
