package com.zhenzhi.quakesense.core.common

import android.app.ActivityManager
import android.content.Context

/**
 * 设备性能分级 —— 适配 1GB RAM 这类低端机的统一入口。
 *
 * 背景：同样一份代码，在 4GB 的机器上随便跑，在 1GB 的机器上却要处处省着用。
 * 与其在每个页面散落 `if (低内存)`，不如在这里一次性判定，把结论传给各层。
 *
 * 判定依据（两个信号取或，任一命中即视为低内存）：
 *  1. [ActivityManager.isLowRamDevice] —— 系统自己的判断，Android 19+ 可用，
 *     厂商在「低 RAM 设备」白名单里的机型会返回 true（通常 ≤1GB）。
 *  2. `memoryClass` —— 单个 App 的堆上限（MB）。≤160MB 的按低端处理，
 *     覆盖那些没进白名单但堆确实很小的 8.1 机型。
 *
 * 分级结论只影响「体验参数」，不改变数据正确性：
 *  - 列表条数、缓存天数、去重表大小都只是内存/磁盘用量，少一点不会漏掉重要信息；
 *  - 动画开关只影响观感，不影响功能。
 */
object DeviceProfile {

    /** 堆上限 ≤ 该值视为低内存（MB） */
    private const val LOW_MEMORY_CLASS_MB = 160

    /**
     * 分级结果。纯数据类，方便构造假数据做单测。
     */
    data class Profile(
        val isLowRam: Boolean,
        val memoryClassMb: Int,
        /** 列表一次从 Room 取多少条进内存 */
        val listLimit: Int,
        /** Room 缓存保留天数 */
        val cacheDays: Int,
        /** EEW 去重表最多保留多少个事件 */
        val dedupeLimit: Int,
        /**
         * 是否关闭装饰性动画（低端机掉帧明显）。
         * v0.0.1 当前 UI 没有动画，此字段是给后续加转场/微交互时预留的开关，
         * 现在读它不会影响任何渲染路径。
         */
        val reduceMotion: Boolean,
    ) {
        /** 缓存截止时间（毫秒时间戳），供 DAO 删除过期数据 */
        val cacheCutoffMs: Long
            get() = System.currentTimeMillis() - cacheDays * 24L * 3600L * 1000L
    }

    /** 纯函数：由两个信号推导分级，不依赖 Context，可单测 */
    fun derive(isLowRam: Boolean, memoryClassMb: Int): Profile {
        val low = isLowRam || memoryClassMb <= LOW_MEMORY_CLASS_MB
        return Profile(
            isLowRam = low,
            memoryClassMb = memoryClassMb,
            listLimit = if (low) 60 else 200,
            cacheDays = if (low) 3 else 7,
            dedupeLimit = if (low) 60 else 120,
            reduceMotion = low,
        )
    }

    /** 从系统读取信号。读不到就按「非低内存」的安全默认值处理 */
    fun from(context: Context): Profile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClass = runCatching { am?.memoryClass ?: 192 }.getOrDefault(192)
        val lowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        return derive(lowRam, memoryClass)
    }
}
