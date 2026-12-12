package com.zhenzhi.quakesense.core.update

/**
 * 更新 URL 的纯函数集合 —— 不碰网络、不碰 Context，可直接单测。
 *
 * 负责两件事：
 *  1. 两级更新源：用户在设置里填的地址优先，没填就用编译期注入的 BuildConfig 地址。
 *     这样换清单地址不用重新打包，raw.githubusercontent.com 连不上时也能手动救回来。
 *  2. 下载加速代理：把 GitHub Release 直链前面拼上 gh-proxy 之类的镜像前缀。
 *     前缀为空就直连，前缀非法（不是 http/https）就忽略，防止被诱导到 file:// 之类的协议。
 */
object UpdateUrls {

    /**
     * 解析实际要请求的 update.json 地址。
     * 用户自定义地址必须是合法的 http(s) URL 才会被采纳。
     */
    fun resolveManifestUrl(custom: String, builtIn: String): String {
        val candidate = custom.trim()
        return if (isHttpUrl(candidate)) candidate else builtIn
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
