package com.zhenzhi.quakesense.core.network

import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.converter.scalars.ScalarsConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 网络层的组装工厂。
 *
 * 这里就是「手动依赖注入」的体现：谁需要 Retrofit / OkHttp，
 * 就从 [AppContainer] 拿同一份实例，全 App 共用连接池。
 */
object NetworkFactory {

    const val WOLFX_BASE_URL = "https://api.wolfx.jp/"
    const val WOLFX_WS_ALL_EEW = "wss://ws-api.wolfx.jp/all_eew"
    const val WOLFX_WS_CENC_EEW = "wss://ws-api.wolfx.jp/cenc_eew"
    const val WOLFX_WS_JMA_EEW = "wss://ws-api.wolfx.jp/jma_eew"

    /** 礼貌的 UA，方便对方在日志里识别来源（也是免费 API 的基本礼仪） */
    private const val USER_AGENT = "QuakeSense/0.0.1 (Android)"

    /**
     * 全 App 共用的连接池。
     *
     * OkHttp 默认 5 个连接 / keepAlive 5 分钟。本 App 只有「HTTP 拉取列表」和
     * 「WebSocket 预警」两条链路，用不了那么多。收紧到 3 连接 / 2 分钟，
     * 在 1GB 机型上少占一点堆外内存与 socket 资源。
     *
     * 注意：WebSocket 客户端会用 newBuilder 复用这个连接池的配置，仍保有一条长连接。
     */
    private val connectionPool = ConnectionPool(maxIdleConnections = 3, keepAliveDuration = 2, TimeUnit.MINUTES)

    fun createOkHttpClient(verboseLogging: Boolean): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (verboseLogging) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }

        return OkHttpClient.Builder()
            .connectionPool(connectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(logging)
            .build()
    }

    fun createWolfxApi(client: OkHttpClient): WolfxApi {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(WOLFX_BASE_URL)
            .client(client)
            // 顺序关键：接口方法返回的是原始 String，必须先由 Scalars 按纯文本读出整个响应体。
            // 如果 kotlinx-serialization 转换器排在前面，它会把 "No1":{…} 这种对象 JSON
            // 当成 JSON 字符串字面量解码，直接抛 SerializationException（表现为「数据格式异常」）。
            .addConverterFactory(ScalarsConverterFactory.create())
            .addConverterFactory(WolfxJson.asConverterFactory(contentType))
            .build()
            .create(WolfxApi::class.java)
    }

    /**
     * 全球/地区免费地震源 API。
     *
     * 端点用 [@Url] 传完整地址，baseUrl 只放一个占位即可（Retrofit 要求非空且以 / 结尾）。
     * 与 Wolfx 共用同一 OkHttp 连接池与转换器配置；同样返回原始 String 手动解析。
     */
    fun createGlobalQuakeApi(client: OkHttpClient): GlobalQuakeApi {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl("https://earthquake.usgs.gov/") // 仅为满足 Retrofit 校验；实际地址由 @Url 覆盖
            .client(client)
            .addConverterFactory(ScalarsConverterFactory.create())
            .addConverterFactory(WolfxJson.asConverterFactory(contentType))
            .build()
            .create(GlobalQuakeApi::class.java)
    }
}
