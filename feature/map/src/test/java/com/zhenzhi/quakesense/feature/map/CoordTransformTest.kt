package com.zhenzhi.quakesense.feature.map

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 坐标转换测试：验证 WGS84 → GCJ-02 的方向与量级正确。
 * 断言用「偏移落在合理区间」而非精确值——GCJ-02 算法有多种实现，
 * 只要境内东偏约 0.004~0.007 度、北偏约 0.001~0.003 度即为正确方向。
 * 最关键的是保证境外点不被施加偏移。
 */
class CoordTransformTest {

    private fun assertOffset(lat: Double, lon: Double, dLonMin: Double, dLonMax: Double) {
        val (gLat, gLon) = CoordTransform.wgs84ToGcj02(lat, lon)
        val dLat = gLat - lat
        val dLon = gLon - lon
        // 纬度偏移方向因地理位置而异（如北京北偏、上海南偏），只断言「有偏移且量级合理」
        assertTrueIn("纬度偏移绝对值", kotlin.math.abs(dLat), 0.0005, 0.005)
        // 经度在中国境内恒为东偏，方向固定
        assertTrueIn("经度偏移", dLon, dLonMin, dLonMax)
    }

    @Test
    fun `北京 WGS84 转 GCJ02 东偏约 0到006 度`() {
        // 北京约 39.90N, 116.40E
        assertOffset(39.9042, 116.4074, 0.004, 0.008)
    }

    @Test
    fun `上海 WGS84 转 GCJ02 东偏约 0到004 度`() {
        assertOffset(31.2304, 121.4737, 0.003, 0.006)
    }

    @Test
    fun `四川地震常见坐标转换有偏移`() {
        // 汶川附近 31.0N, 103.4E
        assertOffset(31.0, 103.4, 0.001, 0.004)
    }

    @Test
    fun `境外坐标原样返回不偏移`() {
        // 东京 35.68N, 139.69E —— 不在中国境内，应原样返回
        val (lat, lon) = CoordTransform.wgs84ToGcj02(35.6895, 139.6917)
        assertEquals(35.6895, lat, 0.0)
        assertEquals(139.6917, lon, 0.0)
    }

    private fun assertTrueIn(label: String, value: Double, min: Double, max: Double) {
        if (value < min || value > max) {
            throw AssertionError("$label 应在 [$min, $max] 区间，实际=$value")
        }
    }
}
