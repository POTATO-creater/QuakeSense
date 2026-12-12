package com.zhenzhi.quakesense.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ApkVerifierTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun fileWith(content: String): File =
        temp.newFile("update.apk").apply { writeText(content) }

    @Test
    fun `大小与指纹都正确时通过`() {
        val file = fileWith("fake-apk-bytes")
        val sha = ApkVerifier.sha256Of(file)
        assertTrue(ApkVerifier.verify(file, file.length(), sha) is ApkVerifier.Result.Ok)
    }

    @Test
    fun `清单没给大小或指纹时跳过对应项`() {
        val file = fileWith("fake-apk-bytes")
        // sizeBytes = 0 → 跳过大小校验；sha256 空 → 跳过指纹校验
        assertTrue(ApkVerifier.verify(file, 0L, "") is ApkVerifier.Result.Ok)
    }

    @Test
    fun `大小明显不符时判为 SizeMismatch 挡住404网页`() {
        val file = fileWith("<html>404 Not Found</html>")
        val result = ApkVerifier.verify(file, 18_000_000L, "")
        assertTrue(result is ApkVerifier.Result.SizeMismatch)
        assertEquals(file.length(), (result as ApkVerifier.Result.SizeMismatch).actual)
    }

    @Test
    fun `1 percent 以内的大小误差可接受`() {
        val file = fileWith("1234567890") // 10 字节
        // 期望 10 字节，允许 ±1%，给 10 一定通过
        assertTrue(ApkVerifier.verify(file, 10L, "") is ApkVerifier.Result.Ok)
    }

    @Test
    fun `指纹不符时判为 HashMismatch`() {
        val file = fileWith("fake-apk-bytes")
        val result = ApkVerifier.verify(file, file.length(), "0000000000000000")
        assertTrue(result is ApkVerifier.Result.HashMismatch)
    }

    @Test
    fun `文件不存在时判为大小不符`() {
        val missing = File(temp.root, "none.apk")
        assertTrue(
            ApkVerifier.verify(missing, 100L, "") is ApkVerifier.Result.SizeMismatch,
        )
    }
}
