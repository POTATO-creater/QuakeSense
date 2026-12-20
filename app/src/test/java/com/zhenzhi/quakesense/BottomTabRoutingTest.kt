package com.zhenzhi.quakesense

import com.zhenzhi.quakesense.core.designsystem.BottomBarTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 底部栏高亮项与路由的映射（v0.1.7：5 栏 首页/地图/测站/时光机/设置） */
class BottomTabRoutingTest {

    @Test
    fun `首页高亮首页tab`() {
        assertEquals(BottomBarTab.HOME, bottomTabForRoute(Route.LIST))
    }

    @Test
    fun `详情页不高亮任何一级tab`() {
        assertNull(bottomTabForRoute("${Route.DETAIL}/{id}"))
        assertNull(bottomTabForRoute(null))
    }

    @Test
    fun `四个二级页面各自高亮对应tab`() {
        assertEquals(BottomBarTab.MAP, bottomTabForRoute(Route.MAP))
        assertEquals(BottomBarTab.STATION, bottomTabForRoute(Route.STATION))
        assertEquals(BottomBarTab.TIMEMACHINE, bottomTabForRoute(Route.TIMEMACHINE))
        assertEquals(BottomBarTab.SETTINGS, bottomTabForRoute(Route.SETTINGS))
    }

    @Test
    fun `带查询参数的地图路由与设置子页也能正确高亮`() {
        assertEquals(BottomBarTab.MAP, bottomTabForRoute("${Route.MAP}?focus={focus}"))
        assertEquals(BottomBarTab.SETTINGS, bottomTabForRoute(Route.PRIVACY))
        assertEquals(BottomBarTab.SETTINGS, bottomTabForRoute(Route.SOURCE_MANAGER))
    }

    @Test
    fun `海啸页作为下钻页不高亮一级tab`() {
        assertNull(bottomTabForRoute(Route.TSUNAMI))
    }

    @Test
    fun `底部栏只有5项且不含刷新与独立统计`() {
        assertEquals(5, BottomBarTab.entries.size)
        assertEquals(
            listOf("首页", "地图", "测站", "时光机", "设置"),
            BottomBarTab.entries.map { it.label },
        )
    }
}
