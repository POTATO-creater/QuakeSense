package com.zhenzhi.quakesense.core.database

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * 更新源档位（v0.1.1）。
 *
 * - [DIRECT]  GitHub 直连：Pages 清单 + Release 直链下载
 * - [GHPROXY] GHPROXY 加速：清单走 raw.githubusercontent.com、下载走 github.com，
 *             两者都拼 https://gh-proxy.com/ 前缀（实测 gh-proxy 不支持 github.io 域名）
 * - [CUSTOM]  自定义：用户自行填清单地址与下载代理前缀
 */
enum class UpdateSourceMode(
    val label: String,
    val description: String,
) {
    DIRECT("GitHub 直连", "直接从 GitHub Pages 读取清单、从 GitHub Release 下载安装包"),
    GHPROXY("GHPROXY 加速", "经 gh-proxy.com 镜像读取清单与下载安装包，GitHub 直连慢时可选"),
    CUSTOM("自定义", "自行填写更新清单地址与下载加速代理前缀");

    companion object {
        fun fromKey(key: String?): UpdateSourceMode =
            entries.firstOrNull { it.name == key } ?: DIRECT
    }
}

/**
 * 新装用户默认开启的台网。
 *
 * 说明：地方源 SC/FJ/CQ 只有实时预警、没有历史列表，默认开启会在列表里产生
 * 只有预警的孤立条目，因此默认关闭，用户可在设置页按需打开。
 * 4 个全球源（USGS/EMSC/CWA/HKO）都是免费免鉴权的正式数据源，默认全部开启，
 * 避免「新加的源默认关闭、用户以为没数据」的体验问题。
 */
val DEFAULT_SOURCES: Set<QuakeSource> = setOf(
    QuakeSource.CENC, QuakeSource.JMA,
    QuakeSource.USGS, QuakeSource.EMSC, QuakeSource.CWA, QuakeSource.HKO,
)

/** 需要一次性补齐到存量用户选择里的全球源（相对 v0.0.7 及之前新增） */
private val GLOBAL_SOURCES: Set<QuakeSource> = setOf(
    QuakeSource.USGS, QuakeSource.EMSC, QuakeSource.CWA, QuakeSource.HKO,
)

/**
 * 迁移合并规则（纯函数，便于单测）：把存量 source 名称集合与 4 个全球源取并集。
 * - 空/全非法 → 回退到新装默认（本身已含 4 个全球源）
 * - 保留用户原有合法选择，再补齐全球源
 */
internal fun mergeSourcesForMigration(stored: Set<String>?): Set<QuakeSource> {
    val existing = if (stored.isNullOrEmpty()) {
        DEFAULT_SOURCES
    } else {
        stored.mapNotNull { name ->
            runCatching { QuakeSource.valueOf(name) }.getOrNull()
        }.toSet().ifEmpty { DEFAULT_SOURCES }
    }
    return existing + GLOBAL_SOURCES
}

/**
 * 解析更新源档位（纯函数，便于单测）：
 * - 存了合法档位 → 用它；
 * - 没存（从 v0.1.0 及之前升级）→ 之前填过自定义地址或代理前缀的归到 CUSTOM，否则 DIRECT。
 */
internal fun resolveUpdateSourceMode(
    stored: String?,
    customUrl: String,
    proxyPrefix: String,
): UpdateSourceMode {
    if (!stored.isNullOrBlank()) {
        return runCatching { UpdateSourceMode.valueOf(stored) }.getOrDefault(UpdateSourceMode.DIRECT)
    }
    return if (customUrl.isNotBlank() || proxyPrefix.isNotBlank()) {
        UpdateSourceMode.CUSTOM
    } else {
        UpdateSourceMode.DIRECT
    }
}

/** 用户设置的内存快照。UI 直接读它，不直接读 DataStore。 */
data class UserSettings(
    /** 想知道哪些台网的地震（默认含中日 + 4 个全球源） */
    val sources: Set<QuakeSource> = DEFAULT_SOURCES,
    /** 是否后台常驻监听 EEW */
    val eewEnabled: Boolean = false,
    /** 是否允许发通知 */
    val notifyEnabled: Boolean = true,
    /** 通知阈值：震度视觉档位 >= 该值才提醒。2 = 约等于震度3 / 烈度3 */
    val minNotifyTier: Int = 2,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 用户点了「跳过此版本」的 versionCode，为 0 表示没跳过任何版本 */
    val skippedUpdateVersionCode: Int = 0,
    val lastUpdateCheckAt: Long = 0L,
    /** 更新源档位：GitHub 直连 / GHPROXY 加速 / 自定义 */
    val updateSourceMode: UpdateSourceMode = UpdateSourceMode.DIRECT,
    /**
     * 用户自定义的 update.json 地址。留空表示用编译期内置的 [DEFAULT_UPDATE_URL]。
     * 仅在 [updateSourceMode] 为 CUSTOM 时生效。
     */
    val customUpdateUrl: String = "",
    /**
     * GitHub Release 下载加速代理前缀，例如 "https://gh-proxy.com/"。
     * 留空表示直连 GitHub。只在下载 APK 时拼到 apkUrl 前面，不影响清单读取。
     */
    val updateProxyPrefix: String = "",
    /** 地图页定位方式：系统精确定位（默认）或 IP 粗略定位 */
    val locationMode: LocationMode = LocationMode.SYSTEM,
) {
    companion object {
        /** 内置兜底更新源，仅在用户未自定义且 BuildConfig 也未注入时使用 */
        const val DEFAULT_UPDATE_URL = ""
    }

    val sourceLabels: String
        get() = sources.sortedBy { it.ordinal }.joinToString("、") { it.displayName }
}

/**
 * 用户偏好的持久化。
 *
 * 用 DataStore 而不是 SharedPreferences：它是协程友好、可观察的，
 * 设置页改完值，列表页的 Flow 会自动收到新值。
 */
class UserPreferences(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val SOURCES = stringSetPreferencesKey("sources")
        val EEW_ENABLED = booleanPreferencesKey("eew_enabled")
        val NOTIFY_ENABLED = booleanPreferencesKey("notify_enabled")
        val MIN_NOTIFY_TIER = intPreferencesKey("min_notify_tier")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SKIPPED_UPDATE_VERSION_CODE = intPreferencesKey("skipped_update_version_code")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val UPDATE_SOURCE_MODE = stringPreferencesKey("update_source_mode")
        val CUSTOM_UPDATE_URL = stringPreferencesKey("custom_update_url")
        val UPDATE_PROXY_PREFIX = stringPreferencesKey("update_proxy_prefix")
        val LOCATION_MODE = stringPreferencesKey("location_mode")
        /** v0.0.8 一次性迁移标记：是否已把 4 个全球源并入存量用户选择 */
        val SOURCES_MIGRATED_V008 = booleanPreferencesKey("sources_migrated_v008")
    }

    val settings: Flow<UserSettings> = dataStore.data
        .catch { throwable ->
            // 读失败（比如文件损坏）不能让 App 崩，退回默认值
            if (throwable is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw throwable
        }
        .map { prefs -> prefs.toSettings() }

    private fun Preferences.toSettings(): UserSettings {
        val storedSources = this[Keys.SOURCES]
        val sources = if (storedSources.isNullOrEmpty()) {
            DEFAULT_SOURCES
        } else {
            storedSources.mapNotNull { name ->
                runCatching { QuakeSource.valueOf(name) }.getOrNull()
            }.toSet().ifEmpty { DEFAULT_SOURCES }
        }

        return UserSettings(
            sources = sources,
            eewEnabled = this[Keys.EEW_ENABLED] ?: false,
            notifyEnabled = this[Keys.NOTIFY_ENABLED] ?: true,
            minNotifyTier = (this[Keys.MIN_NOTIFY_TIER] ?: 2).coerceIn(0, 6),
            themeMode = runCatching { ThemeMode.valueOf(this[Keys.THEME_MODE] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            skippedUpdateVersionCode = this[Keys.SKIPPED_UPDATE_VERSION_CODE] ?: 0,
            lastUpdateCheckAt = this[Keys.LAST_UPDATE_CHECK_AT] ?: 0L,
            updateSourceMode = resolveUpdateSourceMode(
                stored = this[Keys.UPDATE_SOURCE_MODE],
                customUrl = this[Keys.CUSTOM_UPDATE_URL] ?: "",
                proxyPrefix = this[Keys.UPDATE_PROXY_PREFIX] ?: "",
            ),
            customUpdateUrl = this[Keys.CUSTOM_UPDATE_URL] ?: "",
            updateProxyPrefix = this[Keys.UPDATE_PROXY_PREFIX] ?: "",
            locationMode = LocationMode.fromKey(this[Keys.LOCATION_MODE]),
        )
    }

    /**
     * v0.0.8 一次性迁移：把 4 个全球源并入存量用户的数据源选择。
     *
     * 背景：v0.0.7 及之前的用户，DataStore 里存的是旧 sources（CENC/JMA/SC/FJ/CQ），
     * 不包含 v0.0.8 新增的 USGS/EMSC/CWA/HKO。若不迁移，这些源在设置页显示为关闭，
     * 也永远不会被拉取，用户看到的就是「新加的几个源都没有数据」。
     *
     * 策略：仅执行一次（[Keys.SOURCES_MIGRATED_V008] 标记）。
     *  - 存量源与 4 个全球源取并集，保留用户原有选择；
     *  - 迁移后用户可自由关闭任意源，标记确保不再被重新打开。
     * 幂等：重复调用安全。
     */
    suspend fun migrateGlobalSourcesOnce() = edit { prefs ->
        if (prefs[Keys.SOURCES_MIGRATED_V008] == true) return@edit
        val merged = mergeSourcesForMigration(prefs[Keys.SOURCES])
        prefs[Keys.SOURCES] = merged.map { it.name }.toSet()
        prefs[Keys.SOURCES_MIGRATED_V008] = true
    }

    suspend fun setSources(sources: Set<QuakeSource>) = edit { prefs ->
        // 至少保留一个数据源，否则列表永远是空的
        val safe = sources.ifEmpty { setOf(QuakeSource.CENC) }
        prefs[Keys.SOURCES] = safe.map { it.name }.toSet()
        // 用户主动改过 choice，视为已完成迁移，避免下次又把源加回来
        prefs[Keys.SOURCES_MIGRATED_V008] = true
    }

    suspend fun setEewEnabled(enabled: Boolean) = edit { it[Keys.EEW_ENABLED] = enabled }

    suspend fun setNotifyEnabled(enabled: Boolean) = edit { it[Keys.NOTIFY_ENABLED] = enabled }

    suspend fun setMinNotifyTier(tier: Int) = edit { it[Keys.MIN_NOTIFY_TIER] = tier.coerceIn(0, 6) }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setSkippedUpdateVersionCode(code: Int) =
        edit { it[Keys.SKIPPED_UPDATE_VERSION_CODE] = code }

    suspend fun setLastUpdateCheckAt(timestamp: Long) =
        edit { it[Keys.LAST_UPDATE_CHECK_AT] = timestamp }

    /** 设置更新源档位（GitHub 直连 / GHPROXY 加速 / 自定义） */
    suspend fun setUpdateSourceMode(mode: UpdateSourceMode) =
        edit { it[Keys.UPDATE_SOURCE_MODE] = mode.name }

    /** 用户自定义的更新清单地址；传空串即恢复使用编译期内置地址 */
    suspend fun setCustomUpdateUrl(url: String) =
        edit { it[Keys.CUSTOM_UPDATE_URL] = url.trim() }

    /** 下载加速代理前缀，如 https://gh-proxy.com/ ；传空串即直连 GitHub */
    suspend fun setUpdateProxyPrefix(prefix: String) =
        edit { it[Keys.UPDATE_PROXY_PREFIX] = prefix.trim() }

    /** 设置地图页定位方式 */
    suspend fun setLocationMode(mode: LocationMode) =
        edit { it[Keys.LOCATION_MODE] = mode.name }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit { prefs -> block(prefs) }
    }
}
