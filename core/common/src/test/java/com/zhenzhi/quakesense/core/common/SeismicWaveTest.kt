package com.zhenzhi.quakesense.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SeismicWaveTest {

    @Test
    fun `波前半径按波速线性增长且P波快于S波`() {
        assertEquals(60.0, SeismicWave.radiusKm(SeismicWave.Phase.P, 10.0), 1e-9)
        assertEquals(35.0, SeismicWave.radiusKm(SeismicWave.Phase.S, 10.0), 1e-9)
        assertTrue(SeismicWave.radiusKm(SeismicWave.Phase.P, 10.0) > SeismicWave.radiusKm(SeismicWave.Phase.S, 10.0))
    }

    @Test
    fun `负时间与非正距离返回零`() {
        assertEquals(0.0, SeismicWave.radiusKm(SeismicWave.Phase.P, -5.0), 1e-9)
        assertEquals(0.0, SeismicWave.arrivalSeconds(0.0, SeismicWave.Phase.S), 1e-9)
        assertEquals(0.0, SeismicWave.arrivalSeconds(-10.0, SeismicWave.Phase.S), 1e-9)
    }

    @Test
    fun `到达时间等于距离除以波速`() {
        assertEquals(10.0, SeismicWave.arrivalSeconds(60.0, SeismicWave.Phase.P), 1e-9)
        assertEquals(20.0, SeismicWave.arrivalSeconds(70.0, SeismicWave.Phase.S), 1e-9)
    }

    @Test
    fun `大圆距离对同一点为零且对已知城市合理`() {
        assertEquals(0.0, SeismicWave.distanceKm(31.23, 121.47, 31.23, 121.47), 1e-9)
        // 北京 → 上海约 1067 km
        val dist = SeismicWave.distanceKm(39.90, 116.40, 31.23, 121.47)
        assertTrue("距离应在 1000~1150km 之间，实际 $dist", dist in 1000.0..1150.0)
    }

    @Test
    fun `圆点列闭合且半径与纬度偏移一致`() {
        val pts = SeismicWave.circlePoints(30.0, 120.0, 60.0, steps = 36)
        assertEquals(36, pts.size)
        // 60km 约 0.54° 纬度，北向顶点 (theta=pi/2) 应接近 30.54°
        val north = pts.maxOf { it.first }
        assertEquals(30.54, north, 0.02)
        assertTrue(SeismicWave.circlePoints(30.0, 120.0, 0.0).isEmpty())
    }
}
