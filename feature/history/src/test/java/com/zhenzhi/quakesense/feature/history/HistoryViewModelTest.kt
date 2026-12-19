package com.zhenzhi.quakesense.feature.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** 历史查询表单解析单测。 */
class HistoryViewModelTest {

    @Test
    fun `合法表单解析为毫秒时间窗`() {
        val result = HistoryViewModel.parseForm(
            HistoryForm("2026-11-01", "2026-12-19", "5.0"),
        )
        assertTrue(result is HistoryViewModel.FormParse.Valid)
        val valid = result as HistoryViewModel.FormParse.Valid
        assertEquals(Instant.parse("2026-11-01T00:00:00Z").toEpochMilli(), valid.startMs)
        // 结束日含当天 23:59:59
        assertEquals(Instant.parse("2026-12-19T23:59:59Z").toEpochMilli(), valid.endMs)
        assertEquals(5.0, valid.minMagnitude, 0.001)
    }

    @Test
    fun `日期格式错误返回错误`() {
        val result = HistoryViewModel.parseForm(HistoryForm("2026/11/01", "2026-12-19", "4.5"))
        assertTrue(result is HistoryViewModel.FormParse.Error)
    }

    @Test
    fun `起止顺序错误返回错误`() {
        val result = HistoryViewModel.parseForm(HistoryForm("2026-12-19", "2026-11-01", "4.5"))
        assertTrue(result is HistoryViewModel.FormParse.Error)
    }

    @Test
    fun `震级非法返回错误`() {
        assertTrue(HistoryViewModel.parseForm(HistoryForm("2026-11-01", "2026-12-19", "abc")) is HistoryViewModel.FormParse.Error)
        assertTrue(HistoryViewModel.parseForm(HistoryForm("2026-11-01", "2026-12-19", "12.0")) is HistoryViewModel.FormParse.Error)
    }
}
