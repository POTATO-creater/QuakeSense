package com.zhenzhi.quakesense.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.network.model.Earthquake
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * 地震缓存表。
 *
 * 为什么存成「扁平字段」而不是直接存 JSON？
 *  - 能按 origin_time 排序、按 intensity_level 过滤（列表页要按时间倒序）
 *  - 升级字段时可控（Room 迁移），而不是整个 JSON 一起重写
 */
@Entity(
    tableName = "earthquakes",
    indices = [
        Index(value = ["origin_time"]),
        Index(value = ["source"]),
    ],
)
data class EarthquakeEntity(
    @PrimaryKey val id: String,
    val source: String,
    @ColumnInfo(name = "event_id") val eventId: String,
    val title: String,
    val place: String,
    @ColumnInfo(name = "magnitude_raw") val magnitudeRaw: String,
    @ColumnInfo(name = "magnitude_value") val magnitudeValue: Double?,
    @ColumnInfo(name = "depth_raw") val depthRaw: String,
    @ColumnInfo(name = "intensity_raw") val intensityRaw: String,
    @ColumnInfo(name = "intensity_level") val intensityLevel: Int,
    @ColumnInfo(name = "intensity_scale") val intensityScale: String,
    val latitude: Double?,
    val longitude: Double?,
    @ColumnInfo(name = "origin_time") val originTime: Long?,
    @ColumnInfo(name = "report_time") val reportTime: Long?,
    val info: String,
    @ColumnInfo(name = "is_reviewed") val isReviewed: Boolean,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)

/** 领域模型 ↔ 数据库实体 的转换。放在这里，避免 App 层写重复代码。 */
fun Earthquake.toEntity(now: Instant = Instant.now()): EarthquakeEntity = EarthquakeEntity(
    id = id,
    source = source.name,
    eventId = eventId,
    title = title,
    place = place,
    magnitudeRaw = magnitudeRaw,
    magnitudeValue = magnitudeValue,
    depthRaw = depthRaw,
    intensityRaw = intensity.raw,
    intensityLevel = intensity.level,
    intensityScale = intensity.scale.name,
    latitude = latitude,
    longitude = longitude,
    originTime = originTime?.toEpochMilli(),
    reportTime = reportTime?.toEpochMilli(),
    info = info,
    isReviewed = isReviewed,
    cachedAt = now.toEpochMilli(),
)

fun EarthquakeEntity.toDomain(): Earthquake = Earthquake(
    id = id,
    source = runCatching { QuakeSource.valueOf(source) }.getOrDefault(QuakeSource.UNKNOWN),
    eventId = eventId,
    title = title,
    place = place,
    magnitudeRaw = magnitudeRaw,
    magnitudeValue = magnitudeValue,
    depthRaw = depthRaw,
    intensity = SeismicIntensity(
        raw = intensityRaw,
        level = intensityLevel,
        scale = runCatching { com.zhenzhi.quakesense.core.common.IntensityScale.valueOf(intensityScale) }
            .getOrDefault(com.zhenzhi.quakesense.core.common.IntensityScale.UNKNOWN),
    ),
    latitude = latitude,
    longitude = longitude,
    originTime = originTime?.let(Instant::ofEpochMilli),
    reportTime = reportTime?.let(Instant::ofEpochMilli),
    info = info,
    isReviewed = isReviewed,
)

@Dao
interface EarthquakeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EarthquakeEntity>)

    @Query("SELECT * FROM earthquakes ORDER BY origin_time DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<EarthquakeEntity>>

    /**
     * 按单个数据源读取（v0.1.3）。
     *
     * 为什么需要它：列表页「全部」视图只取最近 limit 条，全球源条目多，
     * 会把 CENC/JMA 的记录挤出截断线；按源筛选时必须绕过这个全局截断，
     * 直接查该源自己的记录，才能看到该源的完整列表（如中国台网 50 条）。
     */
    @Query("SELECT * FROM earthquakes WHERE source = :source ORDER BY origin_time DESC LIMIT :limit")
    fun observeBySource(source: String, limit: Int = 50): Flow<List<EarthquakeEntity>>

    @Query("SELECT * FROM earthquakes WHERE id = :id")
    suspend fun findById(id: String): EarthquakeEntity?

    @Query("SELECT * FROM earthquakes ORDER BY origin_time DESC LIMIT :limit")
    suspend fun recent(limit: Int = 50): List<EarthquakeEntity>

    /** 导出用：读取全部缓存（不受列表条数限制） */
    @Query("SELECT * FROM earthquakes ORDER BY origin_time DESC")
    suspend fun all(): List<EarthquakeEntity>

    @Query("DELETE FROM earthquakes WHERE cached_at < :before")
    suspend fun deleteOlderThan(before: Long)

    /**
     * 删除所有不属于 [sources] 的缓存记录（v0.1.3）。
     * 用户在设置页关闭某数据源后，其残留缓存必须清掉，否则列表/地图仍显示已关闭源的数据。
     * 调用方保证 [sources] 非空（UserPreferences.setSources 至少保留一个源）。
     */
    @Query("DELETE FROM earthquakes WHERE source NOT IN (:sources)")
    suspend fun deleteSourcesNotIn(sources: List<String>)

    /**
     * 删除指定 id 的记录（v0.2.0 跨源去重：被合并掉的旧代表条目）。
     */
    @Query("DELETE FROM earthquakes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM earthquakes")
    suspend fun clear()
}

/**
 * 数据库定义。
 *
 * ⚠️ 改表结构必须：version +1，并在 [DatabaseMigrations] 里加迁移，
 * 否则已安装用户升级后打开 App 会直接崩（Room 会抛 IllegalStateException）。
 */
@Database(
    entities = [EarthquakeEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class QuakeDatabase : RoomDatabase() {
    abstract fun earthquakeDao(): EarthquakeDao

    companion object {
        const val NAME = "quake.db"
    }
}
