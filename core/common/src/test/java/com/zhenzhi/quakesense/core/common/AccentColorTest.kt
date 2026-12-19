package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 主题强调色解析的纯函数测试 —— 不需要真机 */
class AccentColorTest {

    @Test
    fun `各强调色键正确解析`() {
        assertEquals(AccentColor.CRIMSON, AccentColor.fromKey("CRIMSON"))
        assertEquals(AccentColor.OCEAN, AccentColor.fromKey("OCEAN"))
        assertEquals(AccentColor.FOREST, AccentColor.fromKey("FOREST"))
        assertEquals(AccentColor.VIOLET, AccentColor.fromKey("VIOLET"))
    }

    @Test
    fun `未知值与空值回退到品牌红`() {
        assertEquals(AccentColor.CRIMSON, AccentColor.fromKey(null))
        assertEquals(AccentColor.CRIMSON, AccentColor.fromKey(""))
        assertEquals(AccentColor.CRIMSON, AccentColor.fromKey("rainbow"))
    }

    @Test
    fun `每套色都有文案与完整色值`() {
        AccentColor.entries.forEach { color ->
            assertTrue(color.label.isNotBlank())
            assertTrue(color.description.isNotBlank())
            // 色值须是有效 ARGB（高字节非 0）
            assertTrue(color.darkPrimary shr 24 != 0L)
            assertTrue(color.lightPrimary shr 24 != 0L)
        }
    }

    @Test
    fun `强调色数量为四套`() {
        assertEquals(4, AccentColor.entries.size)
    }
}
