package com.zhenzhi.quakesense.core.common

/**
 * 启动耗时度量（v0.1.4，性能调研）。
 *
 * 纯数据计算部分放这里便于单测；真正的时钟采样在 app 层用
 * SystemClock.elapsedRealtime() 完成（单调时钟，不受用户改系统时间影响）。
 */
data class StartupStage(val name: String, val elapsedMs: Long)

object StartupMetrics {

    /** 生成一行可打印的启动报告，例如 "appInit=42ms container=88ms firstContent=121ms" */
    fun formatReport(stages: List<StartupStage>): String =
        stages.joinToString(" ") { "${it.name}=${it.elapsedMs}ms" }

    /**
     * 判断是否存在明显慢阶段（> thresholdMs），用于开发期告警。
     * 返回超阈值阶段名列表，空表示健康。
     */
    fun slowStages(stages: List<StartupStage>, thresholdMs: Long = 500L): List<String> =
        stages.filter { it.elapsedMs > thresholdMs }.map { it.name }

    /**
     * 由累计时间点计算分阶段耗时（后一阶段减前一阶段），每段 >= 0。
     * @param cumulativeMs 各 mark 距离起点的累计毫秒，须按时间升序
     * @param names 与时间点一一对应的阶段名
     */
    fun toStages(cumulativeMs: List<Long>, names: List<String>): List<StartupStage> {
        val count = minOf(cumulativeMs.size, names.size)
        val result = mutableListOf<StartupStage>()
        var prev = 0L
        for (i in 0 until count) {
            val cur = cumulativeMs[i]
            result += StartupStage(names[i], (cur - prev).coerceAtLeast(0))
            prev = cur
        }
        return result
    }
}
