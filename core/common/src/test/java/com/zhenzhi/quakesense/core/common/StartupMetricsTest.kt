package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** 启动耗时度量的纯函数单测。 */
class StartupMetricsTest {

    @Test
    fun `累计时间点转分阶段耗时`() {
        val stages = StartupMetrics.toStages(
            cumulativeMs = listOf(10L, 50L, 120L),
            names = listOf("a", "b", "c"),
        )
        assertEquals(3, stages.size)
        assertEquals(10L, stages[0].elapsedMs) // 10 - 0
        assertEquals(40L, stages[1].elapsedMs) // 50 - 10
        assertEquals(70L, stages[2].elapsedMs) // 120 - 50
    }

    @Test
    fun `时间点倒序时耗时不为负`() {
        val stages = StartupMetrics.toStages(listOf(100L, 50L), listOf("a", "b"))
        assertEquals(100L, stages[0].elapsedMs)
        assertEquals(0L, stages[1].elapsedMs)
    }

    @Test
    fun `报告格式`() {
        val report = StartupMetrics.formatReport(
            listOf(StartupStage("appInit", 42), StartupStage("container", 88)),
        )
        assertEquals("appInit=42ms container=88ms", report)
    }

    @Test
    fun `慢阶段识别`() {
        val stages = listOf(StartupStage("fast", 100), StartupStage("slow", 800))
        assertEquals(listOf("slow"), StartupMetrics.slowStages(stages, 500))
        assertEquals(emptyList<String>(), StartupMetrics.slowStages(listOf(StartupStage("ok", 100)), 500))
    }
}
