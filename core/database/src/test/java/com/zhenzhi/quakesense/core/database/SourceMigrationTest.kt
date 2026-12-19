package com.zhenzhi.quakesense.core.database

import com.zhenzhi.quakesense.core.network.model.QuakeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.0.8 全球源迁移规则单测。
 *
 * 覆盖「老用户升级后新加的源没数据」的根因修复：
 * 存量 sources 必须补齐 USGS/EMSC/CWA/HKO，同时保留用户原有选择。
 */
class SourceMigrationTest {

    private val globals = setOf(
        QuakeSource.USGS, QuakeSource.EMSC, QuakeSource.CWA, QuakeSource.HKO,
    )

    @Test
    fun `老用户旧选择补齐全部全球源且保留原选择`() {
        // v0.0.7 存量：CENC/JMA + 三个地方源，没有任何全球源
        val stored = setOf("CENC", "JMA", "SC", "FJ", "CQ")
        val merged = mergeSourcesForMigration(stored)

        assertTrue(globals.all { it in merged })          // 4 个全球源全部补齐
        assertTrue(setOf(QuakeSource.CENC, QuakeSource.JMA, QuakeSource.SC,
            QuakeSource.FJ, QuakeSource.CQ).all { it in merged }) // 原选择保留
    }

    @Test
    fun `已含部分全球源时补齐缺失的`() {
        // 有些用户可能已经手动开过 USGS
        val stored = setOf("CENC", "JMA", "USGS")
        val merged = mergeSourcesForMigration(stored)

        assertTrue(globals.all { it in merged })
        assertEquals(6, merged.size) // CENC, JMA + 4 全球源
    }

    @Test
    fun `空或非法存储回退到新装默认`() {
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigration(null))
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigration(emptySet()))
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigration(setOf("???", "BOGUS")))
        assertTrue(globals.all { it in DEFAULT_SOURCES })
    }

    @Test
    fun `新装默认包含全部四个全球源`() {
        assertTrue(globals.all { it in DEFAULT_SOURCES })
        // 地方源依赖实时预警，默认不开，避免列表出现孤立条目
        assertTrue(QuakeSource.SC !in DEFAULT_SOURCES)
        assertTrue(QuakeSource.FJ !in DEFAULT_SOURCES)
        assertTrue(QuakeSource.CQ !in DEFAULT_SOURCES)
    }

    @Test
    fun `合并幂等：重复迁移结果不变`() {
        val first = mergeSourcesForMigration(setOf("CENC", "JMA"))
        val second = mergeSourcesForMigration(first.map { it.name }.toSet())
        assertEquals(first, second)
    }

    // ---------------- v0.1.2 新增源迁移 ----------------

    @Test
    fun `v012 老用户补齐 GeoNet 与 BMKG 且保留原选择`() {
        val stored = setOf("CENC", "JMA", "USGS", "EMSC", "CWA", "HKO")
        val merged = mergeSourcesForMigrationV012(stored)
        assertTrue(QuakeSource.GEONET in merged)
        assertTrue(QuakeSource.BMKG in merged)
        assertTrue(setOf(QuakeSource.CENC, QuakeSource.JMA, QuakeSource.USGS).all { it in merged })
        assertEquals(8, merged.size)
    }

    @Test
    fun `v012 空或非法存储回退到新装默认（已含新源）`() {
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigrationV012(null))
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigrationV012(emptySet()))
        assertEquals(DEFAULT_SOURCES, mergeSourcesForMigrationV012(setOf("BOGUS")))
        assertTrue(QuakeSource.GEONET in DEFAULT_SOURCES)
        assertTrue(QuakeSource.BMKG in DEFAULT_SOURCES)
    }

    @Test
    fun `v012 迁移幂等`() {
        val first = mergeSourcesForMigrationV012(setOf("CENC", "JMA"))
        val second = mergeSourcesForMigrationV012(first.map { it.name }.toSet())
        assertEquals(first, second)
    }

    // ---------------- 免打扰时段判定 ----------------

    @Test
    fun `免打扰同小时段视为不启用`() {
        org.junit.Assert.assertFalse(isQuietHour(10, 10, 10))
    }

    @Test
    fun `免打扰普通区间 start小于end`() {
        org.junit.Assert.assertTrue(isQuietHour(23, 22, 6)) // 跨午夜
        org.junit.Assert.assertTrue(isQuietHour(1, 22, 6))
        org.junit.Assert.assertFalse(isQuietHour(10, 22, 6))
    }

    @Test
    fun `免打扰白天区间`() {
        org.junit.Assert.assertTrue(isQuietHour(12, 12, 13))
        org.junit.Assert.assertFalse(isQuietHour(14, 12, 13))
    }
}
