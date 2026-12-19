package com.zhenzhi.quakesense

import android.os.SystemClock
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.common.StartupMetrics
import com.zhenzhi.quakesense.core.common.StartupStage

/**
 * 启动耗时采样器（app 层，用单调时钟）。
 * 采集到的阶段耗时在首帧绘制后一次性打印，开发期可在 logcat 过滤 QuakeSense 查看。
 * release 下 AppLog.i 仍会输出一行 INFO，便于线上抽样排查启动慢问题。
 */
object StartupTracer {
    private val startMs = SystemClock.elapsedRealtime()
    private val marks = mutableListOf<Long>()
    private val names = mutableListOf<String>()
    private var reported = false

    fun mark(name: String) {
        synchronized(this) {
            marks += SystemClock.elapsedRealtime() - startMs
            names += name
        }
    }

    /** 首帧后调用，打印汇总；只上报一次 */
    fun report() {
        synchronized(this) {
            if (reported || marks.isEmpty()) return
            reported = true
            val stages: List<StartupStage> = StartupMetrics.toStages(marks.toList(), names.toList())
            AppLog.i("启动耗时：${StartupMetrics.formatReport(stages)}")
            val slow = StartupMetrics.slowStages(stages)
            if (slow.isNotEmpty()) AppLog.w("启动慢阶段：${slow.joinToString("、")}")
        }
    }
}
