package com.zhenzhi.quakesense.core.network

import com.zhenzhi.quakesense.core.common.LocationSource
import com.zhenzhi.quakesense.core.network.model.UserLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 用户位置模型的展示逻辑测试：确保 IP 与系统定位被如实标注，不误导用户 */
class UserLocationTest {

    @Test
    fun `IP定位标注为粗略且不显示精度半径`() {
        val loc = UserLocation(
            provinceNameZh = "四川省", cityZh = "成都市",
            latitude = 30.5, longitude = 104.0,
            source = LocationSource.IP,
        )
        assertTrue(loc.hasCoordinate)
        assertEquals("IP 粗略定位", loc.accuracyLabel)
        assertEquals("四川省成都市", loc.displayName)
    }

    @Test
    fun `GPS定位标注精度半径`() {
        val loc = UserLocation(
            latitude = 30.5, longitude = 104.0,
            source = LocationSource.GPS, accuracyMeters = 12.6f,
        )
        assertTrue(loc.hasCoordinate)
        assertEquals("GPS 精确定位 · ±12 米", loc.accuracyLabel)
        // 无省市名时退到来源文案，而不是空白
        assertEquals("GPS 精确定位", loc.displayName)
    }

    @Test
    fun `网络定位标注来源`() {
        val loc = UserLocation(
            latitude = 30.5, longitude = 104.0,
            source = LocationSource.NETWORK, accuracyMeters = 48f,
        )
        assertEquals("网络辅助定位 · ±48 米", loc.accuracyLabel)
    }

    @Test
    fun `无坐标时hasCoordinate为false`() {
        val loc = UserLocation(latitude = null, longitude = 104.0)
        assertFalse(loc.hasCoordinate)
        val loc2 = UserLocation(latitude = 30.5, longitude = null)
        assertFalse(loc2.hasCoordinate)
    }

    @Test
    fun `系统定位无省市名时退到国家名`() {
        // 反向兜底：系统定位一般无省市，displayName 用 source；IP 定位用它
        val ip = UserLocation(countryNameZh = "日本", latitude = 35.0, longitude = 139.0)
        assertEquals("日本", ip.displayName)
    }
}
