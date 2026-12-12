package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 设备分级的纯函数测试 —— 不需要真机 */
class DeviceProfileTest {

    @Test
    fun `正常内存设备用宽松参数`() {
        val p = DeviceProfile.derive(isLowRam = false, memoryClassMb = 256)
        assertFalse(p.isLowRam)
        assertEquals(200, p.listLimit)
        assertEquals(7, p.cacheDays)
        assertEquals(120, p.dedupeLimit)
        assertFalse(p.reduceMotion)
    }

    @Test
    fun `系统标记为低内存时用收紧参数`() {
        val p = DeviceProfile.derive(isLowRam = true, memoryClassMb = 192)
        assertTrue(p.isLowRam)
        assertEquals(60, p.listLimit)
        assertEquals(3, p.cacheDays)
        assertEquals(60, p.dedupeLimit)
        assertTrue(p.reduceMotion)
    }

    @Test
    fun `堆上限低于160MB也判定为低内存`() {
        // 有些 8.1 机型没进系统低内存白名单，但堆只有 128MB，必须靠 memoryClass 兜住
        val p = DeviceProfile.derive(isLowRam = false, memoryClassMb = 128)
        assertTrue(p.isLowRam)
        assertEquals(60, p.listLimit)
    }

    @Test
    fun `堆上限正好等于阈值算低内存`() {
        val p = DeviceProfile.derive(isLowRam = false, memoryClassMb = 160)
        assertTrue(p.isLowRam)
    }

    @Test
    fun `边界值161MB算正常`() {
        val p = DeviceProfile.derive(isLowRam = false, memoryClassMb = 161)
        assertFalse(p.isLowRam)
    }

    @Test
    fun `缓存截止时间随分级变化`() {
        val normal = DeviceProfile.derive(false, 256)
        val low = DeviceProfile.derive(true, 128)
        // 低内存的截止时间更靠后（保留天数更少 → 减去的毫秒更小 → 时间戳更大）
        assertTrue(low.cacheCutoffMs > normal.cacheCutoffMs)
    }
}
