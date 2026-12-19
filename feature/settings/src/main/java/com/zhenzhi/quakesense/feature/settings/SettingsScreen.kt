package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.zhenzhi.quakesense.core.common.LocationMode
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
    onEewToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    SettingsScreen(
        settings = settings,
        updateState = updateState,
        currentVersionName = viewModel.currentVersionName,
        onBack = onBack,
        onOpenPrivacy = onOpenPrivacy,
        onToggleSource = viewModel::toggleSource,
        onEewToggle = { enabled ->
            viewModel.setEewEnabled(enabled)
            onEewToggle(enabled)
        },
        onNotifyToggle = viewModel::setNotifyEnabled,
        onTierChange = viewModel::setMinNotifyTier,
        onThemeChange = viewModel::setThemeMode,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    updateState: UpdateUiState,
    currentVersionName: String,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onToggleSource: (QuakeSource, Boolean) -> Unit,
    onEewToggle: (Boolean) -> Unit,
    onNotifyToggle: (Boolean) -> Unit,
    onTierChange: (Int) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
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
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconActionButton(
                        icon = QuakeIcons.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // ---------------- 数据源 ----------------
            SectionCard(title = "数据源", icon = QuakeIcons.Shield) {
                Text(
                    text = "勾选的台网会出现在地震列表与地图上。地方台网仅提供实时预警；全球源（USGS/EMSC 等）免鉴权、覆盖中日之外地区，震度体系不同不作混算。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                DATA_SOURCE_OPTIONS.forEachIndexed { index, (source, subtitle) ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    SwitchRow(
                        title = source.displayName,
                        subtitle = subtitle,
                        checked = source in settings.sources,
                        onCheckedChange = { onToggleSource(source, it) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ---------------- 地震预警 ----------------
            SectionCard(title = "地震预警", icon = QuakeIcons.Bell) {
                SwitchRow(
                    title = "后台持续监听",
                    subtitle = "常驻通知栏，可收到紧急地震速报",
                    checked = settings.eewEnabled,
                    onCheckedChange = onEewToggle,
                )
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "允许通知",
                    subtitle = "关闭后仍会记录，但不再提醒",
                    checked = settings.notifyEnabled,
                    enabled = settings.eewEnabled,
                    onCheckedChange = onNotifyToggle,
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "提醒阈值：${SettingsViewModel.tierLabel(settings.minNotifyTier)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = settings.minNotifyTier.toFloat(),
                    onValueChange = { onTierChange(it.toInt()) },
                    valueRange = 0f..6f,
                    steps = 5,
                    enabled = settings.eewEnabled && settings.notifyEnabled,
                )
                Text(
                    text = "低于该震度的预警不会弹窗打扰你。建议保持默认（震度 3 以上）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---------------- 外观 ----------------
            SectionCard(title = "外观", icon = QuakeIcons.Epicenter) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "跟随系统"
                                        ThemeMode.LIGHT -> "浅色"
                                        ThemeMode.DARK -> "深色"
                                    },
                                )
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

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

            Spacer(Modifier.height(12.dp))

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
            )

            Spacer(Modifier.height(12.dp))

            // ---------------- 关于 ----------------
            SectionCard(title = "关于", icon = QuakeIcons.Info) {
                InfoLine("版本", currentVersionName)
                Spacer(Modifier.height(8.dp))
                InfoLine("数据来源", "Wolfx Open API")
                Spacer(Modifier.height(8.dp))
                InfoLine("项目性质", "个人学习项目 · 非官方应用")
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onOpenPrivacy) { Text("隐私政策") }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "本应用的预警与地震信息仅供参考，不构成任何安全保证。" +
                        "紧急情况下请以当地官方机构发布的权威信息为准。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(32.dp))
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

/** 数据源开关的文案表：标题取 QuakeSource.displayName，副标题说明体系与能力 */
private val DATA_SOURCE_OPTIONS: List<Pair<QuakeSource, String>> = listOf(
    QuakeSource.CENC to "CENC · 历史列表 · 烈度体系 · UTC+8",
    QuakeSource.JMA to "JMA · 历史列表 · 震度体系 · UTC+9",
    QuakeSource.USGS to "USGS · 全球 M4.5+ · 免鉴权 · 每分钟更新",
    QuakeSource.EMSC to "EMSC · 全球/欧洲 · 免鉴权 · FDSN 标准",
    QuakeSource.CWA to "中国台湾地区 · ExpTech 转发 · 免鉴权",
    QuakeSource.HKO to "中国香港天文台 · 全球 M6+ 速报 · 免鉴权",
    QuakeSource.SC to "四川 · 仅实时预警 · UTC+8",
    QuakeSource.FJ to "福建 · 仅实时预警 · UTC+8",
    QuakeSource.CQ to "重庆 · 仅实时预警 · UTC+8",
)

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
