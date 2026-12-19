package com.zhenzhi.quakesense.core.network

import retrofit2.http.GET
import retrofit2.http.Url
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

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

    /** USGS FDSN Event 查询（近 30 天、M4.5+、按时间倒序取最近 50 条） */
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

    /** GeoNet 新西兰地震目录（GeoJSON FeatureCollection） */
    @GET
    suspend fun geoNetQuakes(@Url url: String): String

    /** BMKG 印尼地震目录（Infogempa.gempa 对象或数组） */
    @GET
    suspend fun bmkgQuakes(@Url url: String): String

    companion object {
        private val FDSN_TIME: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss").withZone(ZoneOffset.UTC)

        /**
         * 构造 USGS「时光机」查询：从 1 个月前到现在，按发震时间倒序、服务端只返回最近 50 条（M4.5+）。
         *
         * 相比 `4.5_day.geojson` 一次性返回整日全部事件再在客户端截断，
         * 时间窗拉到 30 天 + limit=50 由服务端截断，返回体更小、解析更快，
         * 且不会出现「当天刚好没大震 → 列表空白」。
         */
        fun usgsQueryUrl(now: Instant = Instant.now()): String {
            val end = FDSN_TIME.format(now)
            val start = FDSN_TIME.format(now.minusSeconds(30L * 24 * 3600))
            return "https://earthquake.usgs.gov/fdsnws/event/1/query" +
                "?format=geojson&starttime=$start&endtime=$end" +
                "&orderby=time&limit=50&minmagnitude=4.5"
        }

        /** GeoNet：MMI>=3 的近期地震，GeoJSON；quality=deleted 的条目由解析器过滤 */
        const val URL_GEONET = "https://api.geonet.org.nz/quake?MMI=3"

        /** BMKG：有感地震列表，Infogempa.gempa 对象或数组 */
        const val URL_BMKG = "https://data.bmkg.go.id/DataMKG/TEWS/gempadirasakan.json"

        const val URL_EMSC = "https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=50&minmagnitude=4&orderby=time"
        const val URL_EXPTECH = "https://api.core.exptech.dev/api/v2/eq/report?limit=30"
        const val URL_HKO = "https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=qem&lang=sc"

        /**
         * 历史查询（USGS FDSN Event）。按起止日期 + 最小震级 + 条数上限查询，
         * 用于「历史查询」功能；与实时刷新用的 [usgsQueryUrl] 共用同一端点，但时间窗由用户指定。
         *
         * @param startMs 起始时刻（含）
         * @param endMs 结束时刻（含）
         * @param minMagnitude 最小震级，过滤小震减少返回体
         * @param limit 最多返回条数，按时间倒序
         */
        fun historyQueryUrl(
            startMs: Long,
            endMs: Long,
            minMagnitude: Double,
            limit: Int = 200,
        ): String {
            val start = FDSN_TIME.format(Instant.ofEpochMilli(startMs))
            val end = FDSN_TIME.format(Instant.ofEpochMilli(endMs))
            val mag = minMagnitude.coerceIn(0.0, 9.9)
            val cap = limit.coerceIn(1, 20000)
            return "https://earthquake.usgs.gov/fdsnws/event/1/query" +
                "?format=geojson&starttime=$start&endtime=$end" +
                "&orderby=time&limit=$cap&minmagnitude=${String.format(java.util.Locale.US, "%.1f", mag)}"
        }
    }
}
