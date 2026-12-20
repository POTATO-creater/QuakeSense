package com.zhenzhi.quakesense.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.AccentColor
import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AlertVibrationPattern
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.database.ThemeMode
import com.zhenzhi.quakesense.core.database.UpdateSourceMode
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.update.UpdateManager
import com.zhenzhi.quakesense.core.update.UpdateUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 设置页 ViewModel。
 *
 * 这里直接持有 [UserPreferences] 而不是经过 Repository：
 * 设置本身就是「偏好数据」，多绕一层没有收益。
 * 但地震数据仍然必须走 Repository —— 边界要一致。
 */
class SettingsViewModel(
    private val preferences: UserPreferences,
    private val updateManager: UpdateManager,
    val currentVersionName: String,
    private val repository: EarthquakeRepository? = null,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserSettings(),
    )

    val updateState: StateFlow<UpdateUiState> = updateManager.state

    fun toggleSource(source: QuakeSource, enabled: Boolean) {
        viewModelScope.launch {
            val current = settings.value.sources.toMutableSet()
            if (enabled) current += source else current -= source
            if (current.isEmpty()) return@launch // 至少保留一个数据源
            preferences.setSources(current)
            // 开关变更后立刻拉一次，避免用户回到列表页仍是旧数据、误以为「源没数据」。
            // 失败不影响设置保存（刷新内部已隔离各源错误），列表页下次进入仍会重试。
            repository?.refresh(force = true)
        }
    }

    fun setEewEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setEewEnabled(enabled) }
    }

    fun setNotifyEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyEnabled(enabled) }
    }

    fun setMinNotifyTier(tier: Int) {
        viewModelScope.launch { preferences.setMinNotifyTier(tier) }
    }

    fun setMinNotifyMagnitude(value: Float) {
        viewModelScope.launch { preferences.setMinNotifyMagnitude(value) }
    }

    fun setAlertSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAlertSoundEnabled(enabled) }
    }

    fun setAlertSoundType(type: AlertSoundType) {
        viewModelScope.launch { preferences.setAlertSoundType(type) }
    }

    fun setAlertVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAlertVibrationEnabled(enabled) }
    }

    fun setAlertVibrationPattern(pattern: AlertVibrationPattern) {
        viewModelScope.launch { preferences.setAlertVibrationPattern(pattern) }
    }

    fun setAlertVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAlertVoiceEnabled(enabled) }
    }

    fun setEmergencyScreenWakeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setEmergencyScreenWakeEnabled(enabled) }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setQuietHoursEnabled(enabled) }
    }

    fun setQuietHours(startHour: Int, endHour: Int) {
        viewModelScope.launch { preferences.setQuietHours(startHour, endHour) }
    }

    fun addWatchArea(area: WatchArea) {
        viewModelScope.launch { preferences.setWatchAreas(settings.value.watchAreas + area) }
    }

    fun removeWatchArea(area: WatchArea) {
        viewModelScope.launch { preferences.setWatchAreas(settings.value.watchAreas - area) }
    }

    fun setWifiOnlyDownload(enabled: Boolean) {
        viewModelScope.launch { preferences.setWifiOnlyDownload(enabled) }
    }

    fun setSilentDownload(enabled: Boolean) {
        viewModelScope.launch { preferences.setSilentDownload(enabled) }
    }

    suspend fun exportCsv(): String = repository?.exportCsv() ?: ""

    suspend fun exportSettingsJson(): String = preferences.exportSettingsJson()

    suspend fun importSettingsJson(json: String): Int = preferences.importSettingsJson(json)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAccentColor(color: AccentColor) {
        viewModelScope.launch { preferences.setAccentColor(color) }
    }

    fun setLocationMode(mode: LocationMode) {
        viewModelScope.launch { preferences.setLocationMode(mode) }
    }

    fun checkUpdate() = updateManager.checkManually()

    /** 当前实际生效的清单地址（设置页展示用） */
    fun effectiveUpdateUrl(): String = updateManager.resolveManifestUrl(settings.value)

    /** 切换更新源档位（GitHub 直连 / GHPROXY 加速 / 自定义） */
    fun setUpdateSourceMode(mode: UpdateSourceMode) {
        viewModelScope.launch { preferences.setUpdateSourceMode(mode) }
    }

    /** 保存用户自定义的更新源地址；传空串恢复内置地址 */
    fun setCustomUpdateUrl(url: String) {
        viewModelScope.launch {
            preferences.setCustomUpdateUrl(url)
            preferences.setUpdateSourceMode(UpdateSourceMode.CUSTOM)
        }
    }

    /** 保存下载加速代理前缀；传空串恢复直连 */
    fun setUpdateProxyPrefix(prefix: String) {
        viewModelScope.launch { preferences.setUpdateProxyPrefix(prefix) }
    }

    fun downloadUpdate() = updateManager.downloadAndInstall()

    fun skipUpdate() = updateManager.skipCurrentVersion()

    fun dismissUpdate() = updateManager.dismiss()

    fun openInstallPermission() = updateManager.openInstallPermissionSettings()

    companion object {
        /** 阈值档位对应的中文说明，UI 与通知都用它 */
        fun tierLabel(tier: Int): String = when (tier.coerceIn(0, 6)) {
            0 -> "所有地震"
            1 -> "震度 1 以上"
            2 -> "震度 3 以上（推荐）"
            3 -> "震度 4 以上"
            4 -> "震度 5 弱以上"
            5 -> "震度 5 强以上"
            else -> "震度 6 弱以上"
        }
    }
}
