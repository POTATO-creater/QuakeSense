package com.zhenzhi.quakesense.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateUrlsTest {

    private val builtIn = "https://raw.githubusercontent.com/o/r/main/update.json"

    @Test
    fun `用户填了合法地址就用用户的`() {
        val custom = "https://mirror.example.com/update.json"
        assertEquals(custom, UpdateUrls.resolveManifestUrl(custom, builtIn))
    }

    @Test
    fun `用户没填或填了非法地址就回退内置地址`() {
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl("", builtIn))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl("   ", builtIn))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl("ftp://x/y", builtIn))
        assertEquals(builtIn, UpdateUrls.resolveManifestUrl("not a url", builtIn))
    }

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
