package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回归测试：直接用线上 Wolfx 接口的真实响应快照，确认解析器不会因接口数据结构
 * 变化而抛 SerializationException（即 UI 上的「数据格式异常」）。
 * 快照抓取时间：2026-12。
 */
class RealDataParsingTest {

    private val parser = WolfxDtosParser()

    private fun load(name: String): String =
        javaClass.classLoader!!.getResource(name)!!.readText()

    @Test
    fun `真实 CENC 列表可解析`() {
        val list = parser.parseCencEqList(load("cenc.json"))
        assertTrue("应解析出地震条目", list.isNotEmpty())
    }

    @Test
    fun `真实 JMA 列表可解析`() {
        val list = parser.parseJmaEqList(load("jma.json"))
        assertTrue("应解析出地震条目", list.isNotEmpty())
    }

    @Test
    fun `真实 JMA EEW 可解析`() {
        val eew = parser.parseJmaEew(load("jma_eew.json"))
        assertNotNull("应解析出 EEW 对象", eew)
    }
}
