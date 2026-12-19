package com.zhenzhi.quakesense.core.network

import retrofit2.http.GET
import retrofit2.http.Url

/**
 * 全球/地区免费地震源 API。
 *
 * 与 [WolfxApi] 分开的原因：
 *  - 这 4 个源 baseUrl 各不相同（USGS / EMSC / ExpTech / HKO），无法共用 Wolfx 的 baseUrl；
 *  - 都是**免鉴权、免 key** 的公开端点，实测国内可直连（见 docs/GLOBAL-QUAKES.md）；
 *  - 统一返回原始 String，由 [GlobalQuakeParser] 手动解析，保持与 Wolfx 一致的错误可控风格。
 *
 * 用 [@Url] 传完整地址，因此本接口不绑定固定 baseUrl，复用全局 OkHttp 连接池。
 * 修改本文件必须同步更新 docs/GLOBAL-QUAKES.md 与 docs/API-MAP.md。
 */
interface GlobalQuakeApi {

    /** USGS 过去一天 M4.5+ 的 GeoJSON feed（每分钟更新） */
    @GET
    suspend fun usgsFeed(@Url url: String): String

    /** EMSC SeismicPortal FDSN Event 查询（GeoJSON，minmagnitude=4） */
    @GET
    suspend fun emscQuery(@Url url: String): String

    /** ExpTech DPIP 中国台湾地区地震报告列表（JSON 数组） */
    @GET
    suspend fun expTechReports(@Url url: String): String

    /** HKO 中国香港天文台地震速报（单条对象或 records 数组） */
    @GET
    suspend fun hkoEarthquakes(@Url url: String): String

    companion object {
        const val URL_USGS = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson"
        const val URL_EMSC = "https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=50&minmagnitude=4&orderby=time"
        const val URL_EXPTECH = "https://api.core.exptech.dev/api/v2/eq/report?limit=30"
        const val URL_HKO = "https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=qem&lang=sc"
    }
}
