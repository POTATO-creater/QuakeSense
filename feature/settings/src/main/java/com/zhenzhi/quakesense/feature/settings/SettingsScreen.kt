package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zhenzhi.quakesense.core.common.AccessibilityHelper
import com.zhenzhi.quakesense.core.common.AccentColor
import com.zhenzhi.quakesense.core.common.BatteryOptimizationHelper
import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AlertVibrationPattern
import com.zhenzhi.quakesense.core.common.LocationMode
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.database.ThemeMode
import com.zhenzhi.quakesense.core.database.UpdateSourceMode
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.designsystem.IconActionButton
import com.zhenzhi.quakesense.core.designsystem.PrimaryButton
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import com.zhenzhi.quakesense.core.update.UpdateUiState

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenSourceManager: () -> Unit,
    onOpenFeedback: () -> Unit,
    onEewToggle: (Boolean) -> Unit,
    onSimulateAlert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 无障碍权限不是本 App 能自己授予的，这里只读系统状态并展示，引导用户去系统设置开启
    val accessibilityEnabled = remember(settings) {
        AccessibilityHelper.isEmergencyServiceEnabled(context)
    }
    // v0.2.4：电池优化白名单状态，返回设置页时自动刷新
    var batteryOptimized by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryOptimized = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }

    SettingsScreen(
        settings = settings,
        updateState = updateState,
        currentVersionName = viewModel.currentVersionName,
        onBack = onBack,
        onOpenPrivacy = onOpenPrivacy,
        onOpenSourceManager = onOpenSourceManager,
        onOpenFeedback = onOpenFeedback,
        onToggleSource = viewModel::toggleSource,
        onEewToggle = { enabled ->
            viewModel.setEewEnabled(enabled)
            onEewToggle(enabled)
        },
        onNotifyToggle = viewModel::setNotifyEnabled,
        onTierChange = viewModel::setMinNotifyTier,
        onMinMagnitudeChange = viewModel::setMinNotifyMagnitude,
        onAlertSoundEnabledChange = viewModel::setAlertSoundEnabled,
        onAlertSoundTypeChange = viewModel::setAlertSoundType,
        onAlertVibrationEnabledChange = viewModel::setAlertVibrationEnabled,
        onAlertVibrationPatternChange = viewModel::setAlertVibrationPattern,
        onAlertVoiceEnabledChange = viewModel::setAlertVoiceEnabled,
        onEmergencyWakeEnabledChange = viewModel::setEmergencyScreenWakeEnabled,
        accessibilityEnabled = accessibilityEnabled,
        onOpenAccessibilitySettings = { AccessibilityHelper.openAccessibilitySettings(context) },
        batteryOptimized = batteryOptimized,
        onRequestBatteryOptimization = {
            BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(context)
                .onFailure { BatteryOptimizationHelper.openBatterySettings(context) }
            batteryOptimized = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
        },
        onSimulateAlert = onSimulateAlert,
        onQuietEnabledChange = viewModel::setQuietHoursEnabled,
        onQuietHoursChange = viewModel::setQuietHours,
        onAddWatchArea = viewModel::addWatchArea,
        onRemoveWatchArea = viewModel::removeWatchArea,
        onWifiOnlyChange = viewModel::setWifiOnlyDownload,
        onSilentDownloadChange = viewModel::setSilentDownload,
        onExportCsv = { viewModel.exportCsv() },
        onExportSettings = { viewModel.exportSettingsJson() },
        onImportSettings = { viewModel.importSettingsJson(it) },
        onThemeChange = viewModel::setThemeMode,
        onAccentColorChange = viewModel::setAccentColor,
        onLocationModeChange = viewModel::setLocationMode,
        onCheckUpdate = viewModel::checkUpdate,
        onDownloadUpdate = viewModel::downloadUpdate,
        onSkipUpdate = viewModel::skipUpdate,
        onDismissUpdate = viewModel::dismissUpdate,
        onOpenInstallPermission = viewModel::openInstallPermission,
        onCustomUpdateUrlChange = viewModel::setCustomUpdateUrl,
        onUpdateProxyPrefixChange = viewModel::setUpdateProxyPrefix,
        onUpdateSourceModeChange = viewModel::setUpdateSourceMode,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    updateState: UpdateUiState,
    currentVersionName: String,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenSourceManager: () -> Unit,
    onOpenFeedback: () -> Unit,
    onToggleSource: (QuakeSource, Boolean) -> Unit,
    onEewToggle: (Boolean) -> Unit,
    onNotifyToggle: (Boolean) -> Unit,
    onTierChange: (Int) -> Unit,
    onMinMagnitudeChange: (Float) -> Unit,
    onAlertSoundEnabledChange: (Boolean) -> Unit,
    onAlertSoundTypeChange: (AlertSoundType) -> Unit,
    onAlertVibrationEnabledChange: (Boolean) -> Unit,
    onAlertVibrationPatternChange: (AlertVibrationPattern) -> Unit,
    onAlertVoiceEnabledChange: (Boolean) -> Unit,
    onEmergencyWakeEnabledChange: (Boolean) -> Unit,
    accessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    batteryOptimized: Boolean,
    onRequestBatteryOptimization: () -> Unit,
    onSimulateAlert: () -> Unit,
    onQuietEnabledChange: (Boolean) -> Unit,
    onQuietHoursChange: (Int, Int) -> Unit,
    onAddWatchArea: (WatchArea) -> Unit,
    onRemoveWatchArea: (WatchArea) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onSilentDownloadChange: (Boolean) -> Unit,
    onExportCsv: suspend () -> String,
    onExportSettings: suspend () -> String,
    onImportSettings: suspend (String) -> Int,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (AccentColor) -> Unit,
    onLocationModeChange: (LocationMode) -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onSkipUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onCustomUpdateUrlChange: (String) -> Unit,
    onUpdateProxyPrefixChange: (String) -> Unit,
    onUpdateSourceModeChange: (UpdateSourceMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    // v0.1.5 性能：滑块拖动只更新本地草稿，松手（onValueChangeFinished）才写入 DataStore，
    // 避免每拖动一帧就写盘 + 触发整页重组
    var tierDraft by remember(settings.minNotifyTier) {
        mutableStateOf(settings.minNotifyTier.toFloat())
    }
    var magnitudeDraft by remember(settings.minNotifyMagnitude) {
        mutableStateOf(settings.minNotifyMagnitude)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        // v0.1.5：整页改为 LazyColumn 只组合可见区域，低端机进入设置页不再一次性组合所有分组
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            item {
            // ---------------- 数据源（v0.2.0：入口进入独立管理页，覆盖全部 50+ 源） ----------------
            SectionCard(title = "数据源", icon = QuakeIcons.Shield) {
                Text(
                    text = "已开启 ${settings.sources.size} / ${QuakeSource.entries.size} 个数据源。情报源进列表与地图，预警源进全屏弹窗，海啸源进海啸页；多源同震自动去重。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Button(onClick = onOpenSourceManager) {
                    Text("管理数据源（逐源开关 / 连接状态 / 搜索）")
                }
            }
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
            // ---------------- 地震预警 ----------------
            SectionCard(title = "地震预警", icon = QuakeIcons.Bell) {
                SwitchRow(
                    title = "后台持续监听",
                    subtitle = "常驻通知栏，开机自启、断网自动重连，保持持续在线",
                    checked = settings.eewEnabled,
                    onCheckedChange = onEewToggle,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (batteryOptimized) "后台保活：已加入电池优化白名单"
                    else "后台保活：建议关闭电池优化，避免系统冻结预警长连接",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (batteryOptimized) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = onRequestBatteryOptimization,
                    modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)),
                ) {
                    Text(if (batteryOptimized) "查看电池优化设置" else "设置后台保活（关闭电池优化）")
                }
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "允许通知",
                    subtitle = "关闭后仍会记录，但不再提醒",
                    checked = settings.notifyEnabled,
                    enabled = settings.eewEnabled,
                    onCheckedChange = onNotifyToggle,
                )

                Spacer(Modifier.height(16.dp))
                val tierValue = tierDraft.toInt().coerceIn(0, 6)
                Text(
                    text = "提醒阈值：${SettingsViewModel.tierLabel(tierValue)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = tierDraft,
                    onValueChange = { tierDraft = it },
                    onValueChangeFinished = { onTierChange(tierDraft.toInt().coerceIn(0, 6)) },
                    valueRange = 0f..6f,
                    steps = 5,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                )
                Text(
                    text = "低于该震度的预警不会弹窗打扰你。建议保持默认（震度 3 以上）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "最低震级：${String.format(java.util.Locale.US, "%.1f", magnitudeDraft)}" +
                        if (magnitudeDraft == 0f) "（不过滤）" else " 以上",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = magnitudeDraft,
                    onValueChange = { magnitudeDraft = (it * 10).toInt() / 10f },
                    onValueChangeFinished = { onMinMagnitudeChange(magnitudeDraft) },
                    valueRange = 0f..8f,
                    steps = 16,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                )
                Text(
                    text = "进一步按震级过滤。0 表示只看震度，不额外限制震级。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // ---------------- 预警音效 / 震动（v0.2.1） ----------------
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "提醒方式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = "预警音效",
                    subtitle = "收到预警时播放警报声（走闹钟通道，静音下也响）",
                    checked = settings.alertSoundEnabled,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                    onCheckedChange = onAlertSoundEnabledChange,
                )
                if (settings.alertSoundEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "音效类型",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlertSoundType.entries.forEach { type ->
                            FilterChip(
                                selected = settings.alertSoundType == type,
                                onClick = { onAlertSoundTypeChange(type) },
                                label = { Text(type.label) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "震动提醒",
                    subtitle = "收到预警时震动，可与音效同时开启",
                    checked = settings.alertVibrationEnabled,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                    onCheckedChange = onAlertVibrationEnabledChange,
                )
                if (settings.alertVibrationEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "震动节奏",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlertVibrationPattern.entries.forEach { pattern ->
                            FilterChip(
                                selected = settings.alertVibrationPattern == pattern,
                                onClick = { onAlertVibrationPatternChange(pattern) },
                                label = { Text(pattern.label) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "中文语音播报",
                    subtitle = "播报震级、最大震度、震源位置与地震波预计到达时间（内置离线中文语音，无需系统语音包）",
                    checked = settings.alertVoiceEnabled,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                    onCheckedChange = onAlertVoiceEnabledChange,
                )

                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "紧急预警亮屏并调大音量",
                    subtitle = "仅紧急预警生效：点亮屏幕并把闹钟音量临时拉到最大，60 秒后恢复",
                    checked = settings.emergencyScreenWakeEnabled,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                    onCheckedChange = onEmergencyWakeEnabledChange,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (accessibilityEnabled) "无障碍增强：已开启" else "无障碍增强：未开启（可选，用于后台兜底）",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (accessibilityEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)),
                ) {
                    Text(if (accessibilityEnabled) "关闭无障碍权限" else "开启无障碍权限")
                }
                Text(
                    text = "无障碍服务只接收本应用的紧急广播，不读取屏幕、不代替操作；关闭后亮屏与增音仍会直接执行。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = onSimulateAlert,
                    modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)),
                ) {
                    Text("模拟预警 · 试听音效/语音/震动")
                }
                Text(
                    text = "不会真的上报地震，仅用一条演示数据预览全屏弹窗、音效、语音播报与震动效果。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "免打扰时段",
                    subtitle = "时段内只提醒紧急预警，其余静默记录",
                    checked = settings.quietHoursEnabled,
                    onCheckedChange = onQuietEnabledChange,
                )
                if (settings.quietHoursEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "免打扰：${settings.quietStartHour}:00 — ${settings.quietEndHour}:00（支持跨午夜）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.quietStartHour == 23 && settings.quietEndHour == 7,
                            onClick = { onQuietHoursChange(23, 7) },
                            label = { Text("23:00–07:00") },
                        )
                        FilterChip(
                            selected = settings.quietStartHour == 22 && settings.quietEndHour == 6,
                            onClick = { onQuietHoursChange(22, 6) },
                            label = { Text("22:00–06:00") },
                        )
                        FilterChip(
                            selected = settings.quietStartHour == 1 && settings.quietEndHour == 6,
                            onClick = { onQuietHoursChange(1, 6) },
                            label = { Text("01:00–06:00") },
                        )
                    }
                }
            }
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
                WatchAreaSection(
                    watchAreas = settings.watchAreas,
                    onAdd = onAddWatchArea,
                    onRemove = onRemoveWatchArea,
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
                // ---------------- 数据 ----------------
                DataSection(
                    onExportCsv = onExportCsv,
                    onExportSettings = onExportSettings,
                    onImportSettings = onImportSettings,
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
                // ---------------- 外观 ----------------
                AppearanceSection(
                    themeMode = settings.themeMode,
                    accentColor = settings.accentColor,
                    onThemeChange = onThemeChange,
                    onAccentColorChange = onAccentColorChange,
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
            // ---------------- 定位 ----------------
            SectionCard(title = "地图定位", icon = QuakeIcons.Epicenter) {
                Text(
                    text = "选择地图页上「我的位置」如何获取。系统定位精度高需授权；IP 定位免权限但只有城市级精度。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                LocationMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = settings.locationMode == mode,
                            onClick = { onLocationModeChange(mode) },
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(text = mode.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
                // ---------------- 更新 ----------------
                UpdateSection(
                    currentVersionName = currentVersionName,
                    state = updateState,
                    updateSourceMode = settings.updateSourceMode,
                    customUpdateUrl = settings.customUpdateUrl,
                    updateProxyPrefix = settings.updateProxyPrefix,
                    onCheck = onCheckUpdate,
                    onDownload = onDownloadUpdate,
                    onSkip = onSkipUpdate,
                    onDismiss = onDismissUpdate,
                    onOpenPermission = onOpenInstallPermission,
                    onCustomUpdateUrlChange = onCustomUpdateUrlChange,
                    onUpdateProxyPrefixChange = onUpdateProxyPrefixChange,
                    onUpdateSourceModeChange = onUpdateSourceModeChange,
                    wifiOnlyDownload = settings.wifiOnlyDownload,
                    silentDownload = settings.silentDownload,
                    onWifiOnlyChange = onWifiOnlyChange,
                    onSilentDownloadChange = onSilentDownloadChange,
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            item {
                // ---------------- 关于 ----------------
                SectionCard(title = "关于", icon = QuakeIcons.Info) {
                    InfoLine("版本", currentVersionName)
                    Spacer(Modifier.height(8.dp))
                    InfoLine("数据来源", "Wolfx Open API")
                    Spacer(Modifier.height(8.dp))
                    InfoLine("项目性质", "个人学习项目 · 非官方应用")
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onOpenPrivacy) { Text("隐私政策") }
                    TextButton(onClick = onOpenFeedback) { Text("问题反馈") }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "本应用的预警与地震信息仅供参考，不构成任何安全保证。" +
                            "紧急情况下请以当地官方机构发布的权威信息为准。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun UpdateSection(
    currentVersionName: String,
    state: UpdateUiState,
    updateSourceMode: UpdateSourceMode,
    customUpdateUrl: String,
    updateProxyPrefix: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    onOpenPermission: () -> Unit,
    onCustomUpdateUrlChange: (String) -> Unit,
    onUpdateProxyPrefixChange: (String) -> Unit,
    onUpdateSourceModeChange: (UpdateSourceMode) -> Unit,
    wifiOnlyDownload: Boolean,
    silentDownload: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    onSilentDownloadChange: (Boolean) -> Unit,
) {
    // 输入框用本地 state 承接，失焦/点保存时才写入 DataStore，避免每敲一个字就写盘
    var urlDraft by remember(customUpdateUrl) {
        mutableStateOf(customUpdateUrl)
    }
    var proxyDraft by remember(updateProxyPrefix) {
        mutableStateOf(updateProxyPrefix)
    }

    SectionCard(title = "版本更新", icon = QuakeIcons.Download) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "当前版本 v$currentVersionName",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "通过 GitHub 发布通道检查",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (state) {
                is UpdateUiState.Checking -> CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.height(22.dp).width(22.dp),
                )
                else -> TextButton(onClick = onCheck) { Text("检查更新") }
            }
        }

        Spacer(Modifier.height(12.dp))
        SwitchRow(
            title = "仅 Wi-Fi 下载",
            subtitle = "避免用移动流量下载安装包",
            checked = wifiOnlyDownload,
            onCheckedChange = onWifiOnlyChange,
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "后台静默下载",
            subtitle = "发现新版本自动下载，完成后仅提示安装",
            checked = silentDownload,
            onCheckedChange = onSilentDownloadChange,
        )

        when (state) {
            is UpdateUiState.UpToDate -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "已是最新版本",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            is UpdateUiState.Available -> {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "发现新版本 v${state.manifest.versionName}" +
                        if (state.mandatory) "（必须更新）" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (state.manifest.changelog.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    state.manifest.changelog.forEach { line ->
                        Text(
                            text = "· $line",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.manifest.sizeText.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "安装包 ${state.manifest.sizeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(text = "立即更新", onClick = onDownload, icon = QuakeIcons.Download)
                    if (!state.mandatory) {
                        TextButton(onClick = onSkip) { Text("跳过此版本") }
                    }
                }
            }

            is UpdateUiState.Downloading -> {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { state.percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "下载中 ${state.percent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is UpdateUiState.ReadyToInstall -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "安装包已就绪，正在调起系统安装程序…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            is UpdateUiState.NeedsInstallPermission -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "需要允许「安装未知应用」才能完成更新",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(text = "去授权", onClick = onOpenPermission)
            }

            is UpdateUiState.Error -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { onDismiss(); onCheck() }) { Text("重试") }
            }

            else -> Unit
        }

            // ---------------- 更新源配置 ----------------
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))
            Text(
                text = "更新源设置",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "选择从哪个通道检查更新与下载安装包。GitHub 直连超时或失败时，可切换到 GHPROXY 加速。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))

            UpdateSourceMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.RadioButton(
                        selected = updateSourceMode == mode,
                        onClick = { onUpdateSourceModeChange(mode) },
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(text = mode.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (updateSourceMode == UpdateSourceMode.CUSTOM) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text("更新清单地址（update.json）") },
                    placeholder = { Text("留空使用内置 GitHub 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = proxyDraft,
                    onValueChange = { proxyDraft = it },
                    label = { Text("下载加速代理前缀") },
                    placeholder = { Text("如 https://gh-proxy.com/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "代理前缀会拼在 APK 下载地址前，用于国内加速；留空则直连 GitHub。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "保存",
                        onClick = {
                            onCustomUpdateUrlChange(urlDraft)
                            onUpdateProxyPrefixChange(proxyDraft)
                        },
                    )
                    TextButton(onClick = {
                        urlDraft = ""
                        proxyDraft = ""
                        onCustomUpdateUrlChange("")
                        onUpdateProxyPrefixChange("")
                        onUpdateSourceModeChange(UpdateSourceMode.DIRECT)
                    }) {
                        Text("恢复直连默认")
                    }
                }
            }
        }
    }

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * 数据卡片（v0.1.2）：导出 CSV、备份/恢复设置。
 * 导出走 ACTION_SEND 分享文本（用户可存到网盘/文件管理器），导入走 SAF GetContent 读文本。
 */
@Composable
private fun DataSection(
    onExportCsv: suspend () -> String,
    onExportSettings: suspend () -> String,
    onImportSettings: suspend (String) -> Int,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var toastText by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                toastText = "读取文件失败"
            } else {
                val count = onImportSettings(text)
                toastText = if (count > 0) "已恢复 $count 项设置" else "文件格式不正确，未做更改"
            }
        }
    }

    fun shareText(content: String, type: String, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    SectionCard(title = "数据", icon = QuakeIcons.Shield) {
        Text(
            text = "导出本地地震记录为 CSV，或备份/恢复设置。数据只在本机处理，不上传。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = "导出地震记录 CSV",
            onClick = {
                scope.launch {
                    val csv = onExportCsv()
                    if (csv.lines().size <= 1) {
                        toastText = "暂无地震记录可导出"
                    } else {
                        shareText(csv, "text/csv", "震知地震记录")
                    }
                }
            },
            icon = QuakeIcons.Download,
            enabled = true,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    scope.launch { shareText(onExportSettings(), "application/json", "震知设置备份") }
                },
                modifier = Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)),
            ) {
                Text("备份设置")
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { importLauncher.launch("application/json") },
                modifier = Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)),
            ) {
                Text("恢复设置")
            }
        }
        if (toastText != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = toastText!!,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
