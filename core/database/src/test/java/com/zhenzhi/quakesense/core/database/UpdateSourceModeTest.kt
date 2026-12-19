package com.zhenzhi.quakesense.core.database

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v0.1.1 更新源档位解析单测：
 * 新装默认 DIRECT；老用户之前填过自定义地址/代理前缀的自动归到 CUSTOM；
 * 已存合法档位按存档来；非法存档回退 DIRECT。
 */
class UpdateSourceModeTest {

    @Test
    fun `新装无任何存储时默认 GitHub 直连`() {
        assertEquals(
            UpdateSourceMode.DIRECT,
            resolveUpdateSourceMode(stored = null, customUrl = "", proxyPrefix = ""),
        )
    }

    @Test
    fun `老用户填过自定义地址或代理前缀归为自定义档`() {
        assertEquals(
            UpdateSourceMode.CUSTOM,
            resolveUpdateSourceMode(null, customUrl = "https://mirror.example.com/update.json", proxyPrefix = ""),
        )
        assertEquals(
            UpdateSourceMode.CUSTOM,
            resolveUpdateSourceMode(null, customUrl = "", proxyPrefix = "https://gh-proxy.com/"),
        )
    }

    @Test
    fun `已存合法档位优先`() {
        assertEquals(
            UpdateSourceMode.GHPROXY,
            resolveUpdateSourceMode("GHPROXY", customUrl = "", proxyPrefix = ""),
        )
        assertEquals(
            UpdateSourceMode.CUSTOM,
            resolveUpdateSourceMode("CUSTOM", customUrl = "", proxyPrefix = ""),
        )
    }

    @Test
    fun `非法存档回退直连`() {
        assertEquals(
            UpdateSourceMode.DIRECT,
            resolveUpdateSourceMode("BOGUS", customUrl = "", proxyPrefix = ""),
        )
    }
}
