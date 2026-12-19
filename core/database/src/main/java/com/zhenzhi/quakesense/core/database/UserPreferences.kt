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

/** 用户设置的内存快照。UI 直接读它，不直接读 DataStore。 */
data class UserSettings(
    /** 想知道哪些台网的地震（默认含一个全球源 USGS，覆盖中日之外的地震） */
    val sources: Set<QuakeSource> = setOf(QuakeSource.CENC, QuakeSource.JMA, QuakeSource.USGS),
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
    /**
     * 用户自定义的 update.json 地址。留空表示用编译期内置的 [DEFAULT_UPDATE_URL]。
     * 好处：换清单地址（如 raw 被墙时切自建镜像）不用重新编译 APK。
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
        val CUSTOM_UPDATE_URL = stringPreferencesKey("custom_update_url")
        val UPDATE_PROXY_PREFIX = stringPreferencesKey("update_proxy_prefix")
        val LOCATION_MODE = stringPreferencesKey("location_mode")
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
        val defaultSources = setOf(QuakeSource.CENC, QuakeSource.JMA, QuakeSource.USGS)
        val sources = if (storedSources.isNullOrEmpty()) {
            defaultSources
        } else {
            storedSources.mapNotNull { name ->
                runCatching { QuakeSource.valueOf(name) }.getOrNull()
            }.toSet().ifEmpty { defaultSources }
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
            customUpdateUrl = this[Keys.CUSTOM_UPDATE_URL] ?: "",
            updateProxyPrefix = this[Keys.UPDATE_PROXY_PREFIX] ?: "",
            locationMode = LocationMode.fromKey(this[Keys.LOCATION_MODE]),
        )
    }

    suspend fun setSources(sources: Set<QuakeSource>) = edit { prefs ->
        // 至少保留一个数据源，否则列表永远是空的
        val safe = sources.ifEmpty { setOf(QuakeSource.CENC) }
        prefs[Keys.SOURCES] = safe.map { it.name }.toSet()
    }

    suspend fun setEewEnabled(enabled: Boolean) = edit { it[Keys.EEW_ENABLED] = enabled }

    suspend fun setNotifyEnabled(enabled: Boolean) = edit { it[Keys.NOTIFY_ENABLED] = enabled }

    suspend fun setMinNotifyTier(tier: Int) = edit { it[Keys.MIN_NOTIFY_TIER] = tier.coerceIn(0, 6) }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setSkippedUpdateVersionCode(code: Int) =
        edit { it[Keys.SKIPPED_UPDATE_VERSION_CODE] = code }

    suspend fun setLastUpdateCheckAt(timestamp: Long) =
        edit { it[Keys.LAST_UPDATE_CHECK_AT] = timestamp }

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
