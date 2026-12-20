package com.zhenzhi.quakesense.core.data

import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 跨台网地震去重器（v0.2.0）。
 *
 * 同一个物理地震常被多家台网同时报道（如 CENC/USGS/GFZ 报同一次），
 * 接入 37+46 个源后如果不去重，列表会出现一排几乎相同的条目。
 *
 * 判定「同一地震」的时空条件（三个同时满足）：
 *  - 发震时刻差 ≤ [TIME_WINDOW_MS]
 *  - 震中距离 ≤ [DISTANCE_KM]
 *  - 震级差 ≤ [MAG_DIFF]
 *
 * 同簇只保留一条「最优」记录，选择顺序：
 *  1. 人工确认（reviewed）优先于自动测定
 *  2. 来源权威度（[sourceAuthority]）高者优先
 *  3. 字段完整度（有坐标/有震级/有烈度）高者优先
 *  4. 发布时刻新者优先
 *
 * 全部为纯函数，便于单测。
 */
object EarthquakeDeduplicator {

    const val TIME_WINDOW_MS = 120_000L   // 2 分钟
    const val DISTANCE_KM = 200.0
    const val MAG_DIFF = 1.0

    /**
     * 去重结果：保留条目 + 被合并掉的原始 id（用于从数据库删除旧代表）。
     */
    data class Result(
        val kept: List<Earthquake>,
        val removedIds: Set<String>,
    )

    /**
     * 对 [items] 做跨源去重。items 应当包含「新到条目 + 数据库已有条目」的并集。
     * 返回的 kept 是每簇代表，removedIds 是需要从库里删掉的旧 id。
     */
    fun deduplicate(items: List<Earthquake>): Result {
        if (items.size <= 1) return Result(items, emptySet())
        val clusters = cluster(items)
        val kept = mutableListOf<Earthquake>()
        val removed = mutableSetOf<String>()
        for (cluster in clusters) {
            val best = cluster.maxWith(compareBy<Earthquake> { it.isReviewed }
                .thenBy { sourceAuthority(it.source) }
                .thenBy { completeness(it) }
                .thenBy { it.reportTime?.toEpochMilli() ?: 0L })
            kept += best
            for (item in cluster) {
                if (item.id != best.id) removed += item.id
            }
        }
        return Result(kept, removed)
    }

    /** 把条目按时空邻近聚类（并查集简化版：O(n²) 两两比较，n 为近期条目数，规模可控）。 */
    private fun cluster(items: List<Earthquake>): List<List<Earthquake>> {
        val parent = IntArray(items.size) { it }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) r = parent[r]
            var cur = x
            while (parent[cur] != cur) {
                val next = parent[cur]
                parent[cur] = r
                cur = next
            }
            return r
        }
        fun union(a: Int, b: Int) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (sameEvent(items[i], items[j])) union(i, j)
            }
        }
        val groups = mutableMapOf<Int, MutableList<Earthquake>>()
        for (i in items.indices) {
            groups.getOrPut(find(i)) { mutableListOf() } += items[i]
        }
        return groups.values.toList()
    }

    /** 判断是否同一地震（纯函数，供单测直接调用）。 */
    fun sameEvent(a: Earthquake, b: Earthquake): Boolean {
        // 时间：任一方缺时刻则退到「不履行」——时间不明不做去重，宁可多显示也不误合并
        val ta = a.originTime?.toEpochMilli() ?: return false
        val tb = b.originTime?.toEpochMilli() ?: return false
        if (abs(ta - tb) > TIME_WINDOW_MS) return false
        // 震级：缺震级不强求，有则差不能太大
        val ma = a.magnitudeValue
        val mb = b.magnitudeValue
        if (ma != null && mb != null && abs(ma - mb) > MAG_DIFF) return false
        // 距离：坐标齐全才判距离；缺坐标时靠时间+震级也足以判定
        val la = a.latitude; val oa = a.longitude
        val lb = b.latitude; val ob = b.longitude
        if (la != null && oa != null && lb != null && ob != null) {
            if (distanceKm(la, oa, lb, ob) > DISTANCE_KM) return false
        }
        return true
    }

    /** 来源权威度：数字越大越优先作为代表。 */
    internal fun sourceAuthority(source: QuakeSource): Int = when (source) {
        QuakeSource.CENC, QuakeSource.JMA -> 100
        QuakeSource.USGS, QuakeSource.EMSC -> 90
        QuakeSource.CEA, QuakeSource.CEA_PR -> 85
        QuakeSource.HKO, QuakeSource.CWA, QuakeSource.JMA_REPORT -> 80
        QuakeSource.GFZ, QuakeSource.INGV -> 70
        else -> 50
    }

    private fun completeness(q: Earthquake): Int =
        (if (q.hasLocation) 4 else 0) +
            (if (q.magnitudeValue != null) 2 else 0) +
            (if (q.intensity.isKnown) 1 else 0)

    /** 球面距离（Haversine），单位 km。 */
    internal fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        // Haversine 用 asin（不是 acos）：acos 会把微小距离算成半个地球周长
        val c = 2 * kotlin.math.asin(sqrt(a).coerceIn(0.0, 1.0))
        return r * c
    }
}
