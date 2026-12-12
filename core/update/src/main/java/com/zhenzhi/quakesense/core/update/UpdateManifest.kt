package com.zhenzhi.quakesense.core.update

import kotlinx.serialization.Serializable

/**
 * update.json 的结构 —— 这是 App 与 CI 之间的「更新契约」。
 *
 * 文件放在仓库根目录，由 GitHub Actions 在打 tag 时自动生成并提交（见 .github/workflows/release.yml）。
 * App 默认通过 GitHub Pages（https://<owner>.github.io/<repo>/update.json）读取它，
 * 也支持用户在设置页自定义地址。
 *
 * ⚠️ 改动本类字段 = 改动契约，必须同步：
 *   1. scripts/gen_update_json.py（CI 生成脚本）
 *   2. update.json（仓库里当前的值）
 *   3. docs/RELEASE.md 的字段说明表
 */
@Serializable
data class UpdateManifest(
    /** 新包的 versionCode，必须大于手机里已装的才会提示 */
    val versionCode: Int = 0,
    /** 展示用版本名，如 "0.0.2" */
    val versionName: String = "",
    /**
     * 最低可运行版本。当手机里的 versionCode < 该值时强制更新
     * （用于修了严重 bug 或接口不兼容的老版本）
     */
    val minSupportedVersionCode: Int = 0,
    /** 发布时间，RFC3339，如 "2026-12-11T10:00:00Z" */
    val publishedAt: String = "",
    /** 渠道：beta / stable */
    val channel: String = "beta",
    /** APK 直链，一般指向 GitHub Release 资产 */
    val apkUrl: String = "",
    /** APK 的 SHA-256，下载后校验，防止下载到半截文件 */
    val sha256: String = "",
    /** 包大小（字节），用于展示与进度估算 */
    val sizeBytes: Long = 0,
    /** 更新说明，逐条列出 */
    val changelog: List<String> = emptyList(),
    /** 是否强制更新（用户不能点「以后再说」） */
    val forceUpdate: Boolean = false,
    /** Release 页面地址，方便用户看完整说明 */
    val releaseNotesUrl: String = "",
) {
    val isValid: Boolean
        get() = versionCode > 0 && apkUrl.isNotBlank()

    val sizeText: String
        get() = when {
            sizeBytes <= 0 -> ""
            sizeBytes < 1024 * 1024 -> "%.0f KB".format(sizeBytes / 1024.0)
            else -> "%.1f MB".format(sizeBytes / 1024.0 / 1024.0)
        }
}
