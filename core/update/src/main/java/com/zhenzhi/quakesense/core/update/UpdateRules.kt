package com.zhenzhi.quakesense.core.update

/**
 * 纯函数形式的版本判定规则 —— 不碰网络、不碰 Context，所以能直接单测。
 *
 * 判定优先级：
 *  1. 远端 versionCode > 本地 → 有更新
 *  2. 远端 minSupportedVersionCode > 本地 → 强制更新（老版本接口可能已经不兼容）
 *  3. manifest.forceUpdate = true → 也按强制处理（用于紧急撤回版本）
 *  4. 否则 → 已是最新
 */
object UpdateRules {

    fun evaluate(manifest: UpdateManifest, currentVersionCode: Int): UpdateCheckResult {
        if (!manifest.isValid) {
            return UpdateCheckResult.Failed("更新信息不完整")
        }
        if (manifest.versionCode <= currentVersionCode) {
            return UpdateCheckResult.UpToDate(currentVersionCode)
        }
        val mandatory = manifest.forceUpdate || manifest.minSupportedVersionCode > currentVersionCode
        return UpdateCheckResult.Available(manifest, currentVersionCode, mandatory)
    }
}
