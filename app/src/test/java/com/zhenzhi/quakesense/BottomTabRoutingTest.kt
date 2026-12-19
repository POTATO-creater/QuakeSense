package com.zhenzhi.quakesense

import com.zhenzhi.quakesense.core.designsystem.BottomBarTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 底部栏高亮项与路由的映射（v0.1.6 全局底部栏） */
class BottomTabRoutingTest {

    @Test
    fun `首页与详情页不高亮任何一级tab`() {
        assertNull(bottomTabForRoute(Route.LIST))
        assertNull(bottomTabForRoute("${Route.DETAIL}/{id}"))
        assertNull(bottomTabForRoute(null))
    }

    @Test
    fun `一级页面各自高亮对应tab`() {
        assertEquals(BottomBarTab.HISTORY, bottomTabForRoute(Route.HISTORY))
        assertEquals(BottomBarTab.STATS, bottomTabForRoute(Route.STATS))
        assertEquals(BottomBarTab.STATION, bottomTabForRoute(Route.STATION))
        assertEquals(BottomBarTab.MAP, bottomTabForRoute(Route.MAP))
        assertEquals(BottomBarTab.SETTINGS, bottomTabForRoute(Route.SETTINGS))
    }

    @Test
    fun `带查询参数的地图路由与设置子页也能正确高亮`() {
        assertEquals(BottomBarTab.MAP, bottomTabForRoute("${Route.MAP}?focus={focus}"))
        assertEquals(BottomBarTab.SETTINGS, bottomTabForRoute(Route.PRIVACY))
    }

    @Test
    fun `刷新不是页面tab不会被任何路由高亮`() {
        val routes = listOf(
            Route.LIST, Route.HISTORY, Route.STATS, Route.STATION,
            Route.MAP, Route.SETTINGS, Route.PRIVACY, "detail/{id}",
        )
        routes.forEach { route ->
            assertEquals(false, bottomTabForRoute(route) == BottomBarTab.REFRESH)
        }
    }
}
