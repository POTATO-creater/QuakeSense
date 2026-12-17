package com.zhenzhi.quakesense.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.converter.scalars.ScalarsConverterFactory

/**
 * 回归测试：「数据格式异常」根因。
 *
 * WolfxApi 所有方法返回原始 String，必须靠 ScalarsConverterFactory 把响应体
 * 当纯文本读出。如果只装 kotlinx-serialization 转换器，它会尝试把对象 JSON
 * 解成 JSON 字符串字面量，抛 SerializationException —— 这正是真机上
 * 「数据格式异常」的来源。此测试锁住转换器顺序，防止回归。
 */
class RetrofitStringParsingTest {

    /** 模拟 Wolfx 的真实返回：以 { 开头的对象 JSON */
    private val sampleJson = "{\"No1\":{\"EventID\":\"20240101\",\"location\":\"测试地点\"},\"No2\":\"\"}"

    private fun createApi(withScalars: Boolean): WolfxApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(sampleJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val builder = Retrofit.Builder()
            .baseUrl("https://api.wolfx.jp/")
            .client(client)
        if (withScalars) {
            builder.addConverterFactory(ScalarsConverterFactory.create())
        }
        builder.addConverterFactory(WolfxJson.asConverterFactory("application/json".toMediaType()))
        return builder.build().create(WolfxApi::class.java)
    }

    /** 修复后：Scalars 在前，原始 JSON 被完整读出，交给 parser 自行解析 */
    @Test
    fun scalarsFirst_readsRawJsonString() = runBlocking {
        val raw = createApi(withScalars = true).cencEqList()
        assertEquals(sampleJson, raw)
    }

    /** 缺陷复现：只有 kotlinx 转换器时对对象 JSON 抛 SerializationException */
    @Test(expected = SerializationException::class)
    fun kotlinxOnly_throwsOnObjectJson() = runBlocking {
        createApi(withScalars = false).cencEqList()
        Unit
    }
}
