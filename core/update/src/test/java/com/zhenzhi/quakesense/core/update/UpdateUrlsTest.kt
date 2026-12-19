package com.zhenzhi.quakesense.core.update

import com.zhenzhi.quakesense.core.database.UpdateSourceMode
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateUrlsTest {

    private val builtIn = "https://o.github.io/r/update.json"
    private val raw = "https://raw.githubusercontent.com/o/r/main/docs/update.json"

    // ---------------- 清单地址：三档解析 ----------------

    @Test
    fun `GitHub 直连使用内置 Pages 地址`() {
        assertEquals(
            builtIn,
            UpdateUrls.resolveManifestUrl(UpdateSourceMode.DIRECT, builtIn, raw, "https://mirror.example.com/update.json"),
        )
    }

    @Test
    fun `GHPROXY 档把 raw 清单拼上加速前缀`() {
        assertEquals(
            "https://gh-proxy.com/$raw",
            UpdateUrls.resolveManifestUrl(UpdateSourceMode.GHPROXY, builtIn, raw, ""),
        )
    }

    @Test
    fun `自定义档填了合法地址就用用户的`() {
        val custom = "https://mirror.example.com/update.json"
        assertEquals(
            custom,
            UpdateUrls.resolveManifestUrl(UpdateSourceMode.CUSTOM, builtIn, raw, custom),
        )
    }

    @Test
    fun `自定义档没填或填了非法地址就回退内置地址`() {
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl(UpdateSourceMode.CUSTOM, builtIn, raw, ""))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl(UpdateSourceMode.CUSTOM, builtIn, raw, "   "))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl(UpdateSourceMode.CUSTOM, builtIn, raw, "ftp://x/y"))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl(UpdateSourceMode.CUSTOM, builtIn, raw, "not a url"))
    }

    // ---------------- 下载代理前缀：三档解析 ----------------

    @Test
    fun `三档代理前缀解析`() {
        assertEquals("", UpdateUrls.resolveProxyPrefix(UpdateSourceMode.DIRECT, "https://ignored/"))
        assertEquals(UpdateUrls.GHPROXY_PREFIX, UpdateUrls.resolveProxyPrefix(UpdateSourceMode.GHPROXY, ""))
        assertEquals("https://my.proxy/", UpdateUrls.resolveProxyPrefix(UpdateSourceMode.CUSTOM, " https://my.proxy/ "))
    }

    // ---------------- applyProxy 拼接规则 ----------------

    @Test
    fun `代理前缀为空时直连`() {
        val url = "https://github.com/o/r/releases/download/v1/a.apk"
        assertEquals(url, UpdateUrls.applyProxy(url, ""))
        assertEquals(url, UpdateUrls.applyProxy(url, "   "))
    }

    @Test
    fun `普通代理前缀正确拼接`() {
        val url = "https://github.com/o/r/releases/download/v1/a.apk"
        assertEquals(
            "https://gh-proxy.com/https://github.com/o/r/releases/download/v1/a.apk",
            UpdateUrls.applyProxy(url, "https://gh-proxy.com/"),
        )
        // 末尾没有斜杠也能正确拼
        assertEquals(
            "https://gh-proxy.com/https://github.com/o/r/releases/download/v1/a.apk",
            UpdateUrls.applyProxy(url, "https://gh-proxy.com"),
        )
    }

    @Test
    fun `带查询参数的代理前缀直接跟原链接`() {
        val url = "https://github.com/o/r/a.apk"
        assertEquals(
            "https://ghfast.top/?url=https://github.com/o/r/a.apk",
            UpdateUrls.applyProxy(url, "https://ghfast.top/?url="),
        )
    }

    @Test
    fun `非法代理前缀被忽略且不会重复套用`() {
        val url = "https://github.com/o/r/a.apk"
        assertEquals(url, UpdateUrls.applyProxy(url, "file:///tmp/"))
        assertEquals(url, UpdateUrls.applyProxy(url, "javascript:alert(1)"))
        // 已经套过代理的不重复拼接
        val proxied = "https://gh-proxy.com/$url"
        assertEquals(proxied, UpdateUrls.applyProxy(url, "https://gh-proxy.com/").let {
            UpdateUrls.applyProxy(it, "https://gh-proxy.com/")
        })
    }
}
