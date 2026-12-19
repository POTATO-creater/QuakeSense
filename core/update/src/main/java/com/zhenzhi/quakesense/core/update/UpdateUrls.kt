package com.zhenzhi.quakesense.core.update

import com.zhenzhi.quakesense.core.database.UpdateSourceMode

/**
 * 更新 URL 的纯函数集合 —— 不碰网络、不碰 Context，可直接单测。
 *
 * 更新源三档（v0.1.1）：
 *  - DIRECT  GitHub 直连：清单用编译期注入的 Pages 地址，下载用 Release 直链；
 *  - GHPROXY 加速：清单改用 raw.githubusercontent.com、下载仍用 Release 地址，
 *    两者都拼 `https://gh-proxy.com/` 前缀（实测 gh-proxy 不支持 *.github.io，所以清单不能走 Pages）；
 *  - CUSTOM  自定义：用户填的清单地址优先，没填/非法回退内置 Pages 地址；下载前缀也由用户填。
 *
 * 另含下载加速代理拼接：[applyProxy] 把镜像前缀拼到 APK 直链前，前缀非法则忽略，
 * 防止被诱导到 file:// 之类的协议。
 */
object UpdateUrls {

    /** 内置的 GHPROXY 加速前缀（实测 2026-12-19 可访问 raw 与 Release） */
    const val GHPROXY_PREFIX = "https://gh-proxy.com/"

    /**
     * 按档位解析实际要请求的 update.json 地址。
     * @param builtIn    编译期注入的 Pages 清单地址（DIRECT 用）
     * @param rawBuiltIn 编译期注入的 raw.githubusercontent.com 清单地址（GHPROXY 用）
     * @param custom     CUSTOM 档用户填写的地址
     */
    fun resolveManifestUrl(
        mode: UpdateSourceMode,
        builtIn: String,
        rawBuiltIn: String,
        custom: String,
    ): String = when (mode) {
        UpdateSourceMode.DIRECT -> builtIn
        UpdateSourceMode.GHPROXY ->
            applyProxy(rawBuiltIn.ifBlank { builtIn }, GHPROXY_PREFIX)
        UpdateSourceMode.CUSTOM -> {
            val candidate = custom.trim()
            if (isHttpUrl(candidate)) candidate else builtIn
        }
    }

    /** 按档位解析下载加速代理前缀；返回空串表示直连 */
    fun resolveProxyPrefix(mode: UpdateSourceMode, customPrefix: String): String = when (mode) {
        UpdateSourceMode.DIRECT -> ""
        UpdateSourceMode.GHPROXY -> GHPROXY_PREFIX
        UpdateSourceMode.CUSTOM -> customPrefix.trim()
    }

    /**
     * 给 APK 下载直链套上加速代理前缀。
     *
     * 支持两种主流写法：
     *  - 普通前缀 `https://gh-proxy.com` → `https://gh-proxy.com/<原链接>`
     *  - 带查询参数 `https://ghfast.top/?url=` → 原链接直接跟在后面
     *
     * 前缀为空或非法时原样返回，保证断网/镜像失效时能退回官方直链。
     */
    fun applyProxy(apkUrl: String, proxyPrefix: String): String {
        val prefix = proxyPrefix.trim()
        if (prefix.isEmpty() || apkUrl.isEmpty()) return apkUrl
        if (!isHttpUrl(prefix) && !prefix.startsWith("?")) return apkUrl
        // 已经套过代理，避免重复拼接
        if (apkUrl.startsWith(prefix)) return apkUrl
        return if (prefix.endsWith("=")) {
            prefix + apkUrl
        } else {
            prefix.trimEnd('/') + "/" + apkUrl
        }
    }

    /** 只接受 http/https，拒绝 file/content 等协议 */
    fun isHttpUrl(value: String): Boolean =
        value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("http://", ignoreCase = true)
}
