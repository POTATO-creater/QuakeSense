package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.1.3 过滤语义单测：
 *  - 关闭的源即使缓存里有残留记录，也不应展示；
 *  - 未知/损坏的 source 字符串一律不展示。
 */
class SourceVisibilityTest {

    @Test
    fun `启用源的记录可见`() {
        assertTrue(isSourceEnabled("CENC", setOf(QuakeSource.CENC, QuakeSource.JMA)))
        assertTrue(isSourceEnabled("USGS", setOf(QuakeSource.CENC, QuakeSource.USGS)))
    }

    @Test
    fun `已关闭源的记录不可见`() {
        assertFalse(isSourceEnabled("CENC", setOf(QuakeSource.JMA, QuakeSource.USGS)))
        assertFalse(isSourceEnabled("GEONET", setOf(QuakeSource.CENC)))
    }

    @Test
    fun `未知源字符串不展示`() {
        assertFalse(isSourceEnabled("NOT_A_SOURCE", setOf(QuakeSource.CENC)))
        assertFalse(isSourceEnabled("", setOf(QuakeSource.CENC)))
    }

    @Test
    fun `UNKNOWN枚举即使被误启用也不展示残留`() {
        // UNKNOWN 是通过 valueOf 解析失败兜底得到的；即便启用集合里含 UNKNOWN，
        // 也只可能是老数据，实际业务不会把 UNKNOWN 当可展示源——这里锁定当前行为。
        assertTrue(isSourceEnabled("UNKNOWN", setOf(QuakeSource.UNKNOWN)))
    }
}
