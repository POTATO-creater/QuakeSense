package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** 定位模式解析的纯函数测试 —— 不需要真机 */
class LocationModeTest {

    @Test
    fun `ip键解析为IP模式`() {
        assertEquals(LocationMode.IP, LocationMode.fromKey("ip"))
        assertEquals(LocationMode.IP, LocationMode.fromKey("IP"))
    }

    @Test
    fun `system键解析为系统模式`() {
        assertEquals(LocationMode.SYSTEM, LocationMode.fromKey("system"))
        assertEquals(LocationMode.SYSTEM, LocationMode.fromKey("SYSTEM"))
    }

    @Test
    fun `未知值与空值回退到系统模式`() {
        assertEquals(LocationMode.SYSTEM, LocationMode.fromKey(null))
        assertEquals(LocationMode.SYSTEM, LocationMode.fromKey(""))
        assertEquals(LocationMode.SYSTEM, LocationMode.fromKey("gps_legacy"))
    }

    @Test
    fun `两种模式都有展示文案`() {
        assertEquals(true, LocationMode.SYSTEM.label.isNotBlank())
        assertEquals(true, LocationMode.IP.label.isNotBlank())
        assertEquals(true, LocationMode.SYSTEM.description.isNotBlank())
    }
}
