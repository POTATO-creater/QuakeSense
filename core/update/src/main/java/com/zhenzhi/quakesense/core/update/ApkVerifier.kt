package com.zhenzhi.quakesense.core.update

import java.io.File
import java.security.MessageDigest

/**
 * APK 下载后的双重校验 —— 纯文件操作，无网络无 Context。
 *
 * 为什么要双重：
 *  - 大小快筛：挡住"下到一个 404 网页却当 APK 装"。网页可能几百字节到几十 KB，
 *    与清单声明的十几 MB 差之千里，一眼识破。
 *  - SHA-256：挡住"大小碰巧相同但内容损坏/被篡改"的包。GitHub Release 会 302 到
 *    objects.githubusercontent.com，中途断流会得到半截文件。
 *
 * 两者任一不通过都应删包重下，绝不能把可疑文件交给系统安装器。
 */
object ApkVerifier {

    /** 大小允许的相对误差：1%（统计信息、CDN 压缩等可能造成极小偏差） */
    const val SIZE_TOLERANCE = 0.01

    sealed interface Result {
        data object Ok : Result
        /** 文件大小与清单声明不符 */
        data class SizeMismatch(val actual: Long, val expected: Long) : Result
        /** SHA-256 指纹不符 */
        data class HashMismatch(val actual: String, val expected: String) : Result
    }

    /**
     * 校验文件。清单里没给 sizeBytes / sha256 时对应项自动跳过（兼容旧清单）。
     */
    fun verify(file: File, expectedSize: Long, expectedSha256: String): Result {
        if (!file.exists() || file.length() <= 0L) {
            return Result.SizeMismatch(actual = 0L, expected = expectedSize)
        }

        if (expectedSize > 0) {
            val actual = file.length()
            val diff = kotlin.math.abs(actual - expectedSize).toDouble() / expectedSize
            if (diff > SIZE_TOLERANCE) {
                return Result.SizeMismatch(actual, expectedSize)
            }
        }

        if (expectedSha256.isNotBlank()) {
            val actual = sha256Of(file)
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                return Result.HashMismatch(actual, expectedSha256)
            }
        }

        return Result.Ok
    }

    fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
