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
import com.zhenzhi.quakesense.core.common.AccentColor
import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AlertVibrationPattern
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.common.parseWatchArea
import com.zhenzhi.quakesense.core.common.parseWatchAreas
import com.zhenzhi.quakesense.core.common.serialize
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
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
    QuakeSource.GEONET, QuakeSource.BMKG,
    // v0.2.0 聚合情报源：覆盖面广的几家默认开启；预警/海啸源由独立迁移补开（见下）
    QuakeSource.GFZ, QuakeSource.INGV, QuakeSource.AFAD, QuakeSource.PHIVOLCS,
    QuakeSource.JMA_REPORT,
)

/**
 * v0.2.0 一次性补齐的新增源（相对 v0.1.7）：
 *  - 全覆盖聚合情报源（默认开启的那批）
 *  - 预警源 + 海啸源（也默认开启，走独立通道，不会混进地震列表）
 * 用户可在多源管理页逐个关闭。
 */
private val SOURCES_ADDED_V020: Set<QuakeSource> = setOf(
    QuakeSource.GFZ, QuakeSource.INGV, QuakeSource.AFAD, QuakeSource.PHIVOLCS,
    QuakeSource.JMA_REPORT,
    QuakeSource.CEA, QuakeSource.CEA_PR, QuakeSource.CWA_EEW, QuakeSource.JMA_EEW,
    QuakeSource.JMA_TSUNAMI, QuakeSource.NOAA_TSUNAMI, QuakeSource.NMEFC_TSUNAMI,
)

/** v0.2.0 迁移合并规则（纯函数）：存量源与新增源取并集，保留用户原有选择。 */
internal fun mergeSourcesForMigrationV020(stored: Set<String>?): Set<QuakeSource> {
    val existing = if (stored.isNullOrEmpty()) {
        DEFAULT_SOURCES
    } else {
        stored.mapNotNull { name ->
            runCatching { QuakeSource.valueOf(name) }.getOrNull()
        }.toSet().ifEmpty { DEFAULT_SOURCES }
    }
    return existing + SOURCES_ADDED_V020
}

/** v0.0.8 一次性补齐的全球源（相对 v0.0.7 及之前新增） */
private val GLOBAL_SOURCES_V008: Set<QuakeSource> = setOf(
    QuakeSource.USGS, QuakeSource.EMSC, QuakeSource.CWA, QuakeSource.HKO,
)

/** v0.1.2 一次性补齐的新增源（GeoNet + BMKG） */
private val GLOBAL_SOURCES_V012: Set<QuakeSource> = setOf(
    QuakeSource.GEONET, QuakeSource.BMKG,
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
    return existing + GLOBAL_SOURCES_V008
}

/**
 * v0.1.2 迁移合并规则（纯函数）：把存量 source 与 GeoNet/BMKG 取并集。
 * - 空/全非法 → 回退到新装默认（本身已含 GeoNet/BMKG）
 * - 保留用户原有合法选择，再补齐两个新源
 */
internal fun mergeSourcesForMigrationV012(stored: Set<String>?): Set<QuakeSource> {
    val existing = if (stored.isNullOrEmpty()) {
        DEFAULT_SOURCES
    } else {
        stored.mapNotNull { name ->
            runCatching { QuakeSource.valueOf(name) }.getOrNull()
        }.toSet().ifEmpty { DEFAULT_SOURCES }
    }
    return existing + GLOBAL_SOURCES_V012
}

/** 免打扰判定（纯函数）：当前小时是否落在免打扰时段。支持跨午夜（如 23:00-07:00）。 */
internal fun isQuietHour(hour: Int, startHour: Int, endHour: Int): Boolean {
    val h = hour.coerceIn(0, 23)
    val start = ((startHour % 24) + 24) % 24
    val end = ((endHour % 24) + 24) % 24
    return if (start == end) {
        false // 起止相同视为不启用免打扰
    } else if (start < end) {
        h in start until end
    } else {
        h >= start || h < end // 跨午夜
    }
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
    /** 是否后台常驻监听 EEW（v0.2.4 起默认开启，配合开机自启实现持续在线） */
    val eewEnabled: Boolean = true,
    /** 是否允许发通知 */
    val notifyEnabled: Boolean = true,
    /** 通知阈值：震度视觉档位 >= 该值才提醒。2 = 约等于震度3 / 烈度3 */
    val minNotifyTier: Int = 2,
    /** 通知最低震级：震级 >= 该值才提醒（v0.1.2）。0 表示不按震级过滤 */
    val minNotifyMagnitude: Float = 0f,
    /** 预警是否播放音效（v0.2.1） */
    val alertSoundEnabled: Boolean = true,
    /** 预警音效类型（v0.2.1；v0.2.1 默认改为内置的日本真实预警音） */
    val alertSoundType: AlertSoundType = AlertSoundType.JAPAN_EEW,
    /** 预警是否震动（v0.2.1） */
    val alertVibrationEnabled: Boolean = true,
    /** 预警震动模式（v0.2.1） */
    val alertVibrationPattern: AlertVibrationPattern = AlertVibrationPattern.LONG,
    /** 预警是否中文语音播报震级/到达时间（v0.2.2） */
    val alertVoiceEnabled: Boolean = true,
    /** 紧急预警时是否亮屏并把闹钟音量临时拉到最大（v0.2.2） */
    val emergencyScreenWakeEnabled: Boolean = true,
    /** 免打扰时段是否启用（v0.1.2） */
    val quietHoursEnabled: Boolean = false,
    /** 免打扰起始小时 0-23（v0.1.2） */
    val quietStartHour: Int = 23,
    /** 免打扰结束小时 0-23（v0.1.2） */
    val quietEndHour: Int = 7,
    /** 关注区域（v0.1.2） */
    val watchAreas: Set<WatchArea> = emptySet(),
    /** 仅 Wi-Fi 下载更新（v0.1.2），避免流量下载大安装包 */
    val wifiOnlyDownload: Boolean = false,
    /** 发现新版本后后台静默下载（v0.1.2），下载完仅提示安装不自动装 */
    val silentDownload: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 主题强调色（v0.1.4），默认品牌红 */
    val accentColor: AccentColor = AccentColor.CRIMSON,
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
        val MIN_NOTIFY_MAGNITUDE = intPreferencesKey("min_notify_magnitude_x10") // 震级×10 存整数
        val ALERT_SOUND_ENABLED = booleanPreferencesKey("alert_sound_enabled")
        val ALERT_SOUND_TYPE = stringPreferencesKey("alert_sound_type")
        val ALERT_VIBRATION_ENABLED = booleanPreferencesKey("alert_vibration_enabled")
        val ALERT_VIBRATION_PATTERN = stringPreferencesKey("alert_vibration_pattern")
        val ALERT_VOICE_ENABLED = booleanPreferencesKey("alert_voice_enabled")
        val EMERGENCY_SCREEN_WAKE_ENABLED = booleanPreferencesKey("emergency_screen_wake_enabled")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val WATCH_AREAS = stringSetPreferencesKey("watch_areas")
        val WIFI_ONLY_DOWNLOAD = booleanPreferencesKey("wifi_only_download")
        val SILENT_DOWNLOAD = booleanPreferencesKey("silent_download")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val SKIPPED_UPDATE_VERSION_CODE = intPreferencesKey("skipped_update_version_code")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val UPDATE_SOURCE_MODE = stringPreferencesKey("update_source_mode")
        val CUSTOM_UPDATE_URL = stringPreferencesKey("custom_update_url")
        val UPDATE_PROXY_PREFIX = stringPreferencesKey("update_proxy_prefix")
        val LOCATION_MODE = stringPreferencesKey("location_mode")
        /** v0.0.8 一次性迁移标记：是否已把 4 个全球源并入存量用户选择 */
        val SOURCES_MIGRATED_V008 = booleanPreferencesKey("sources_migrated_v008")
        /** v0.1.2 一次性迁移标记：是否已把 GeoNet/BMKG 并入存量用户选择 */
        val SOURCES_MIGRATED_V012 = booleanPreferencesKey("sources_migrated_v012")
        /** v0.2.0 一次性迁移标记：是否已把聚合情报/预警/海啸源并入存量用户选择 */
        val SOURCES_MIGRATED_V020 = booleanPreferencesKey("sources_migrated_v020")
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
            eewEnabled = this[Keys.EEW_ENABLED] ?: true,
            notifyEnabled = this[Keys.NOTIFY_ENABLED] ?: true,
            minNotifyTier = (this[Keys.MIN_NOTIFY_TIER] ?: 2).coerceIn(0, 6),
            minNotifyMagnitude = ((this[Keys.MIN_NOTIFY_MAGNITUDE] ?: 0) / 10f).coerceIn(0f, 9f),
            alertSoundEnabled = this[Keys.ALERT_SOUND_ENABLED] ?: true,
            alertSoundType = AlertSoundType.fromKey(this[Keys.ALERT_SOUND_TYPE]),
            alertVibrationEnabled = this[Keys.ALERT_VIBRATION_ENABLED] ?: true,
            alertVibrationPattern = AlertVibrationPattern.fromKey(this[Keys.ALERT_VIBRATION_PATTERN]),
            alertVoiceEnabled = this[Keys.ALERT_VOICE_ENABLED] ?: true,
            emergencyScreenWakeEnabled = this[Keys.EMERGENCY_SCREEN_WAKE_ENABLED] ?: true,
            quietHoursEnabled = this[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = (this[Keys.QUIET_START_HOUR] ?: 23).coerceIn(0, 23),
            quietEndHour = (this[Keys.QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
            watchAreas = parseWatchAreas(this[Keys.WATCH_AREAS]),
            wifiOnlyDownload = this[Keys.WIFI_ONLY_DOWNLOAD] ?: false,
            silentDownload = this[Keys.SILENT_DOWNLOAD] ?: false,
            themeMode = runCatching { ThemeMode.valueOf(this[Keys.THEME_MODE] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            accentColor = AccentColor.fromKey(this[Keys.ACCENT_COLOR]),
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

    /**
     * v0.1.2 一次性迁移：把 GeoNet/BMKG 并入存量用户的数据源选择。
     * 与 v0.0.8 迁移独立标记：老用户升级后两个新源默认打开，之后可自由关闭。
     * 幂等：重复调用安全。
     */
    suspend fun migrateNewSourcesOnceV012() = edit { prefs ->
        if (prefs[Keys.SOURCES_MIGRATED_V012] == true) return@edit
        val merged = mergeSourcesForMigrationV012(prefs[Keys.SOURCES])
        prefs[Keys.SOURCES] = merged.map { it.name }.toSet()
        prefs[Keys.SOURCES_MIGRATED_V012] = true
    }

    /**
     * v0.2.0 一次性迁移：把聚合情报/预警/海啸源并入存量用户选择。
     * 与历史迁移独立标记，老用户升级后这些源默认打开，之后可自由关闭。
     * 幂等：重复调用安全。
     */
    suspend fun migrateNewSourcesOnceV020() = edit { prefs ->
        if (prefs[Keys.SOURCES_MIGRATED_V020] == true) return@edit
        val merged = mergeSourcesForMigrationV020(prefs[Keys.SOURCES])
        prefs[Keys.SOURCES] = merged.map { it.name }.toSet()
        prefs[Keys.SOURCES_MIGRATED_V020] = true
    }

    suspend fun setSources(sources: Set<QuakeSource>) = edit { prefs ->
        // 至少保留一个数据源，否则列表永远是空的
        val safe = sources.ifEmpty { setOf(QuakeSource.CENC) }
        prefs[Keys.SOURCES] = safe.map { it.name }.toSet()
        // 用户主动改过 choice，视为已完成迁移，避免下次又把源加回来
        prefs[Keys.SOURCES_MIGRATED_V008] = true
        prefs[Keys.SOURCES_MIGRATED_V012] = true
        prefs[Keys.SOURCES_MIGRATED_V020] = true
    }

    suspend fun setEewEnabled(enabled: Boolean) = edit { it[Keys.EEW_ENABLED] = enabled }

    suspend fun setNotifyEnabled(enabled: Boolean) = edit { it[Keys.NOTIFY_ENABLED] = enabled }

    suspend fun setMinNotifyTier(tier: Int) = edit { it[Keys.MIN_NOTIFY_TIER] = tier.coerceIn(0, 6) }

    suspend fun setMinNotifyMagnitude(value: Float) = edit {
        it[Keys.MIN_NOTIFY_MAGNITUDE] = (value.coerceIn(0f, 9f) * 10).toInt()
    }

    suspend fun setAlertSoundEnabled(enabled: Boolean) = edit {
        it[Keys.ALERT_SOUND_ENABLED] = enabled
    }

    suspend fun setAlertSoundType(type: AlertSoundType) = edit {
        it[Keys.ALERT_SOUND_TYPE] = type.name
    }

    suspend fun setAlertVibrationEnabled(enabled: Boolean) = edit {
        it[Keys.ALERT_VIBRATION_ENABLED] = enabled
    }

    suspend fun setAlertVibrationPattern(pattern: AlertVibrationPattern) = edit {
        it[Keys.ALERT_VIBRATION_PATTERN] = pattern.name
    }

    suspend fun setAlertVoiceEnabled(enabled: Boolean) = edit {
        it[Keys.ALERT_VOICE_ENABLED] = enabled
    }

    suspend fun setEmergencyScreenWakeEnabled(enabled: Boolean) = edit {
        it[Keys.EMERGENCY_SCREEN_WAKE_ENABLED] = enabled
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) =
        edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }

    suspend fun setQuietHours(startHour: Int, endHour: Int) = edit { prefs ->
        prefs[Keys.QUIET_START_HOUR] = startHour.coerceIn(0, 23)
        prefs[Keys.QUIET_END_HOUR] = endHour.coerceIn(0, 23)
        prefs[Keys.QUIET_HOURS_ENABLED] = true
    }

    suspend fun setWatchAreas(areas: Set<WatchArea>) = edit { prefs ->
        prefs[Keys.WATCH_AREAS] = areas.map { it.serialize() }.toSet()
    }

    suspend fun setWifiOnlyDownload(enabled: Boolean) =
        edit { it[Keys.WIFI_ONLY_DOWNLOAD] = enabled }

    suspend fun setSilentDownload(enabled: Boolean) =
        edit { it[Keys.SILENT_DOWNLOAD] = enabled }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setAccentColor(color: AccentColor) = edit { it[Keys.ACCENT_COLOR] = color.name }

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

    /**
     * 导出设置为 JSON（v0.1.2）。不导出更新检查时间戳等运行时状态，只导出用户偏好。
     * 用 org.json（Android 内置，零新依赖）。
     */
    suspend fun exportSettingsJson(): String {
        val s = settings.first()
        val root = org.json.JSONObject()
        root.put("sources", org.json.JSONArray(s.sources.map { it.name }))
        root.put("eewEnabled", s.eewEnabled)
        root.put("notifyEnabled", s.notifyEnabled)
        root.put("minNotifyTier", s.minNotifyTier)
        root.put("minNotifyMagnitudeX10", (s.minNotifyMagnitude * 10).toInt())
        root.put("alertSoundEnabled", s.alertSoundEnabled)
        root.put("alertSoundType", s.alertSoundType.name)
        root.put("alertVibrationEnabled", s.alertVibrationEnabled)
        root.put("alertVibrationPattern", s.alertVibrationPattern.name)
        root.put("alertVoiceEnabled", s.alertVoiceEnabled)
        root.put("emergencyScreenWakeEnabled", s.emergencyScreenWakeEnabled)
        root.put("quietHoursEnabled", s.quietHoursEnabled)
        root.put("quietStartHour", s.quietStartHour)
        root.put("quietEndHour", s.quietEndHour)
        root.put("watchAreas", org.json.JSONArray(s.watchAreas.map { it.serialize() }))
        root.put("wifiOnlyDownload", s.wifiOnlyDownload)
        root.put("silentDownload", s.silentDownload)
        root.put("themeMode", s.themeMode.name)
        root.put("accentColor", s.accentColor.name)
        root.put("locationMode", s.locationMode.name)
        root.put("updateSourceMode", s.updateSourceMode.name)
        root.put("customUpdateUrl", s.customUpdateUrl)
        root.put("updateProxyPrefix", s.updateProxyPrefix)
        return root.toString()
    }

    /**
     * 从 JSON 恢复设置（v0.1.2）。逐字段容错：字段缺失或类型不符则跳过、保留现状，
     * 绝不因为一个坏字段让整次恢复失败。返回实际恢复的字段数，供 UI 反馈。
     */
    suspend fun importSettingsJson(json: String): Int {
        val root = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return 0
        var count = 0
        edit { prefs ->
            fun optString(key: String): String? = runCatching { root.optString(key) }.getOrNull()?.takeIf { it.isNotBlank() }
            fun optBool(key: String): Boolean? = if (root.has(key)) runCatching { root.getBoolean(key) }.getOrNull() else null
            fun optInt(key: String): Int? = if (root.has(key)) runCatching { root.getInt(key) }.getOrNull() else null

            optString("sources")?.let { _ ->
                runCatching {
                    val arr = root.getJSONArray("sources")
                    val set = (0 until arr.length()).mapNotNull { i ->
                        runCatching { QuakeSource.valueOf(arr.getString(i)) }.getOrNull()
                    }.toSet()
                    if (set.isNotEmpty()) {
                        prefs[Keys.SOURCES] = set.map { it.name }.toSet()
                        prefs[Keys.SOURCES_MIGRATED_V008] = true
                        prefs[Keys.SOURCES_MIGRATED_V012] = true
                        count++
                    }
                }
            }
            optBool("eewEnabled")?.let { prefs[Keys.EEW_ENABLED] = it; count++ }
            optBool("notifyEnabled")?.let { prefs[Keys.NOTIFY_ENABLED] = it; count++ }
            optInt("minNotifyTier")?.let { prefs[Keys.MIN_NOTIFY_TIER] = it.coerceIn(0, 6); count++ }
            optInt("minNotifyMagnitudeX10")?.let { prefs[Keys.MIN_NOTIFY_MAGNITUDE] = it.coerceIn(0, 90); count++ }
            optBool("alertSoundEnabled")?.let { prefs[Keys.ALERT_SOUND_ENABLED] = it; count++ }
            optString("alertSoundType")?.let { v ->
                runCatching { AlertSoundType.valueOf(v) }.getOrNull()?.let { prefs[Keys.ALERT_SOUND_TYPE] = it.name; count++ }
            }
            optBool("alertVibrationEnabled")?.let { prefs[Keys.ALERT_VIBRATION_ENABLED] = it; count++ }
            optString("alertVibrationPattern")?.let { v ->
                runCatching { AlertVibrationPattern.valueOf(v) }.getOrNull()?.let { prefs[Keys.ALERT_VIBRATION_PATTERN] = it.name; count++ }
            }
            optBool("alertVoiceEnabled")?.let { prefs[Keys.ALERT_VOICE_ENABLED] = it; count++ }
            optBool("emergencyScreenWakeEnabled")?.let { prefs[Keys.EMERGENCY_SCREEN_WAKE_ENABLED] = it; count++ }
            optBool("quietHoursEnabled")?.let { prefs[Keys.QUIET_HOURS_ENABLED] = it; count++ }
            optInt("quietStartHour")?.let { prefs[Keys.QUIET_START_HOUR] = it.coerceIn(0, 23); count++ }
            optInt("quietEndHour")?.let { prefs[Keys.QUIET_END_HOUR] = it.coerceIn(0, 23); count++ }
            optString("watchAreas")?.let { _ ->
                runCatching {
                    val arr = root.getJSONArray("watchAreas")
                    val set = (0 until arr.length()).mapNotNull { i -> parseWatchArea(arr.getString(i)) }.toSet()
                    prefs[Keys.WATCH_AREAS] = set.map { it.serialize() }.toSet()
                    count++
                }
            }
            optBool("wifiOnlyDownload")?.let { prefs[Keys.WIFI_ONLY_DOWNLOAD] = it; count++ }
            optBool("silentDownload")?.let { prefs[Keys.SILENT_DOWNLOAD] = it; count++ }
            optString("themeMode")?.let { v ->
                runCatching { ThemeMode.valueOf(v) }.getOrNull()?.let { prefs[Keys.THEME_MODE] = it.name; count++ }
            }
            optString("accentColor")?.let { v ->
                runCatching { AccentColor.valueOf(v) }.getOrNull()?.let { prefs[Keys.ACCENT_COLOR] = it.name; count++ }
            }
            optString("locationMode")?.let { v ->
                runCatching { LocationMode.valueOf(v) }.getOrNull()?.let { prefs[Keys.LOCATION_MODE] = it.name; count++ }
            }
            optString("updateSourceMode")?.let { v ->
                runCatching { UpdateSourceMode.valueOf(v) }.getOrNull()?.let { prefs[Keys.UPDATE_SOURCE_MODE] = it.name; count++ }
            }
            optString("customUpdateUrl")?.let { prefs[Keys.CUSTOM_UPDATE_URL] = it; count++ }
            optString("updateProxyPrefix")?.let { prefs[Keys.UPDATE_PROXY_PREFIX] = it; count++ }
        }
        return count
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit { prefs -> block(prefs) }
    }
}
