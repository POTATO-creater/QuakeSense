package com.zhenzhi.quakesense.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * 线程调度抽象。
 *
 * 之所以包一层而不是到处写 Dispatchers.IO：
 * 单元测试里可以换成 TestDispatcher，让协程测试变成确定性的。
 * 这就是「手动依赖注入」的第一个受益点，见 docs/ARCHITECTURE.md。
 */
interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}

class DefaultAppDispatchers : AppDispatchers {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
}
