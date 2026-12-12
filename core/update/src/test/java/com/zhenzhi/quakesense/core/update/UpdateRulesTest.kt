package com.zhenzhi.quakesense.core.update

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {

    private fun manifest(
        versionCode: Int = 2,
        minSupported: Int = 0,
        force: Boolean = false,
        apkUrl: String = "https://example.com/app.apk",
    ) = UpdateManifest(
        versionCode = versionCode,
        versionName = "0.0.$versionCode",
        minSupportedVersionCode = minSupported,
        apkUrl = apkUrl,
        forceUpdate = force,
    )

    @Test
    fun `远端版本更高时应提示更新`() {
        val result = UpdateRules.evaluate(manifest(versionCode = 2), currentVersionCode = 1)
        assertTrue(result is UpdateCheckResult.Available)
        assertEquals(1, (result as UpdateCheckResult.Available).versionsBehind)
        assertFalse(result.isMandatory)
    }

    @Test
    fun `版本相同不应提示`() {
        assertTrue(UpdateRules.evaluate(manifest(versionCode = 1), 1) is UpdateCheckResult.UpToDate)
    }

    @Test
    fun `本地版本比远端更高时不降级`() {
        // 用户从 CI 装了内测包（versionCode 更高）后又去装商店包，不能提示"更新"到旧版
        assertTrue(UpdateRules.evaluate(manifest(versionCode = 1), 5) is UpdateCheckResult.UpToDate)
    }

    @Test
    fun `minSupportedVersionCode 高于本地时强制更新`() {
        val result = UpdateRules.evaluate(
            manifest(versionCode = 5, minSupported = 3),
            currentVersionCode = 2,
        ) as UpdateCheckResult.Available
        assertTrue(result.isMandatory)
    }

    @Test
    fun `forceUpdate 标记强制更新`() {
        val result = UpdateRules.evaluate(manifest(versionCode = 5, force = true), 2)
            as UpdateCheckResult.Available
        assertTrue(result.isMandatory)
    }

    @Test
    fun `信息不完整时判定失败`() {
        assertTrue(UpdateRules.evaluate(manifest(apkUrl = ""), 1) is UpdateCheckResult.Failed)
        assertTrue(
            UpdateRules.evaluate(UpdateManifest(versionCode = 0, apkUrl = "https://a.b/c.apk"), 1)
                is UpdateCheckResult.Failed,
        )
    }

    @Test
    fun `update json 缺失字段时用默认值解析`() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        val minimal = """{"versionCode": 3, "apkUrl": "https://example.com/a.apk"}"""
        val parsed = json.decodeFromString(UpdateManifest.serializer(), minimal)
        assertEquals(3, parsed.versionCode)
        assertEquals("beta", parsed.channel) // 默认值生效
        assertTrue(parsed.changelog.isEmpty())
        assertTrue(parsed.isValid)
    }

    @Test
    fun `update json 带未知字段不应崩`() {
        val json = Json { ignoreUnknownKeys = true }
        val withExtra = """
            {"versionCode": 3, "apkUrl": "https://x/a.apk", "futureField": "whatever", "nested": {"a":1}}
        """.trimIndent()
        val parsed = json.decodeFromString(UpdateManifest.serializer(), withExtra)
        assertEquals(3, parsed.versionCode)
    }

    @Test
    fun `包大小展示文本正确`() {
        assertEquals("", UpdateManifest().sizeText)
        assertEquals("512 KB", UpdateManifest(versionCode = 1, sizeBytes = 524_288).sizeText)
        assertEquals("2.5 MB", UpdateManifest(versionCode = 1, sizeBytes = 2_621_440).sizeText)
    }
}
