package com.zhenzhi.quakesense.core.network

import retrofit2.http.GET

/**
 * Wolfx Open API 定义。
 *
 * 为什么所有方法都返回 String 而不是直接映射成对象？
 * 因为 `cenc_eqlist` 用的是 `No1`~`No50` 动态键、未使用槽位是空字符串，
 * Retrofit 的自动映射处理不了这种结构。统一拿原始字符串，
 * 再用 [WolfxDtosParser] 手动解析，错误可控、便于单测。
 *
 * 接口文档：https://wolfx.jp/docs/open-api
 * 修改本文件必须同步更新 docs/API-MAP.md
 */
interface WolfxApi {

    /** 中国地震台网 地震情报，最多 50 条 */
    @GET("cenc_eqlist.json")
    suspend fun cencEqList(): String

    /** 日本气象厅 地震情报，最多 50 条 */
    @GET("jma_eqlist.json")
    suspend fun jmaEqList(): String

    /** 中国地震台网 地震预警 */
    @GET("cenc_eew.json")
    suspend fun cencEew(): String

    /** 日本气象厅 紧急地震速报 */
    @GET("jma_eew.json")
    suspend fun jmaEew(): String

    /** 四川省地震局 地震预警 */
    @GET("sc_eew.json")
    suspend fun scEew(): String

    /** 福建省地震局 地震预警 */
    @GET("fj_eew.json")
    suspend fun fjEew(): String

    /** 重庆市地震局 地震预警 */
    @GET("cq_eew.json")
    suspend fun cqEew(): String

    /** 日本气象厅 津波情报 */
    @GET("jma_tsunami.json")
    suspend fun jmaTsunami(): String

    /** 日本气象厅 特别情报（南海海沟 / 北海道・三陆冲） */
    @GET("jma_special_eq.json")
    suspend fun jmaSpecialEq(): String

    /** 用户粗略定位（按请求源 IP 反查，返回城市级经纬度） */
    @GET("geoip.php")
    suspend fun geoip(): String

    /** 服务器标准时间（CST/JST/UNIX 毫秒时间戳） */
    @GET("ntp.json")
    suspend fun serverTime(): String
}
