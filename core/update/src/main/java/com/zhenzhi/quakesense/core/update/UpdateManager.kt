package com.zhenzhi.quakesense.core.update

import android.content.Context
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/** 更新流程的 UI 状态。所有页面共用一份，避免重复弹窗。 */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val versionName: String) : UpdateUiState
    data class Available(val manifest: UpdateManifest, val mandatory: Boolean) : UpdateUiState
    data class Downloading(val percent: Int) : UpdateUiState
    data class ReadyToInstall(val file: File) : UpdateUiState
    data class NeedsInstallPermission(val file: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * 更新流程的调度中枢。
 *
 * 三种入口：
 *  - [checkOnLaunch]  启动时静默检查（6 小时内不重复请求，且尊重用户「跳过此版本」）
 *  - [checkManually]  设置页「检查更新」，无论结果都反馈
 *  - [downloadAndInstall] 用户点「立即更新」
 *
 * 更新源两级：设置里填的地址 [UserSettings.customUpdateUrl] 优先，
 * 没填则用编译期注入的 [builtInManifestUrl]（BuildConfig）。换清单地址不用重新打包。
 */
class UpdateManager(
    private val context: Context,
    private val checker: UpdateChecker,
    private val downloader: ApkDownloader,
    private val preferences: UserPreferences,
    private val scope: CoroutineScope,
    private val builtInManifestUrl: String,
    private val currentVersionCode: Int,
    val currentVersionName: String,
) {

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var pendingManifest: UpdateManifest? = null

    /** 当前实际使用的清单地址（设置页展示用） */
    fun resolveManifestUrl(settings: UserSettings): String =
        UpdateUrls.resolveManifestUrl(settings.customUpdateUrl, builtInManifestUrl)

    /**
     * 启动时静默检查。
     * @param throttleMillis 距上次检查小于该间隔则跳过，默认 6 小时
     */
    fun checkOnLaunch(throttleMillis: Long = 6 * 60 * 60 * 1000L) {
        scope.launch {
            val settings = preferences.settings.first()
            val elapsed = System.currentTimeMillis() - settings.lastUpdateCheckAt
            if (settings.lastUpdateCheckAt > 0 && elapsed < throttleMillis) {
                AppLog.d("跳过启动检查：距上次检查仅 ${elapsed / 60_000} 分钟")
                return@launch
            }
            runCheck(isManual = false, settings = settings)
        }
    }

    fun checkManually() {
        scope.launch {
            runCheck(isManual = true, settings = preferences.settings.first())
        }
    }

    private suspend fun runCheck(isManual: Boolean, settings: UserSettings) {
        _state.value = UpdateUiState.Checking
        val manifestUrl = resolveManifestUrl(settings)
        val result = checker.check(manifestUrl, currentVersionCode)
        preferences.setLastUpdateCheckAt(System.currentTimeMillis())

        when (result) {
            is UpdateCheckResult.Available -> {
                // 用户主动检查时，即使之前跳过过也要提示（他显然改主意了）
                if (!isManual && result.manifest.versionCode == settings.skippedUpdateVersionCode) {
                    _state.value = UpdateUiState.Idle
                    return
                }
                pendingManifest = result.manifest
                _state.value = UpdateUiState.Available(result.manifest, result.isMandatory)
            }

            is UpdateCheckResult.UpToDate -> {
                _state.value = if (isManual) {
                    UpdateUiState.UpToDate(currentVersionName)
                } else {
                    UpdateUiState.Idle
                }
            }

            is UpdateCheckResult.Failed -> {
                // 静默检查失败不打扰用户
                _state.value = if (isManual) {
                    UpdateUiState.Error(result.message)
                } else {
                    UpdateUiState.Idle
                }
            }
        }
    }

    /** 用户选择「跳过此版本」 */
    fun skipCurrentVersion() {
        val manifest = pendingManifest ?: return
        scope.launch {
            preferences.setSkippedUpdateVersionCode(manifest.versionCode)
            pendingManifest = null
            _state.value = UpdateUiState.Idle
        }
    }

    /** 用户选择「以后再说」（非强制更新时） */
    fun dismiss() {
        if (_state.value is UpdateUiState.ReadyToInstall) return
        pendingManifest = null
        _state.value = UpdateUiState.Idle
    }

    /**
     * 下载并安装指定版本。
     *
     * 注意：这里不能写成 `manifest: UpdateManifest = pendingManifest ?: return`。
     * Kotlin 的默认参数表达式里不允许 return，编译会直接报
     * "'return' is prohibited here"。所以拆成两个重载。
     */
    fun downloadAndInstall(manifest: UpdateManifest) {
        scope.launch {
            val proxyPrefix = preferences.settings.first().updateProxyPrefix
            _state.value = UpdateUiState.Downloading(0)
            when (val result = downloader.download(manifest, proxyPrefix) { percent ->
                _state.value = UpdateUiState.Downloading(percent)
            }) {
                is DownloadResult.Success -> {
                    if (ApkInstaller.canInstallPackages(context)) {
                        _state.value = UpdateUiState.ReadyToInstall(result.file)
                        if (!ApkInstaller.install(context, result.file)) {
                            _state.value = UpdateUiState.Error("无法启动安装程序")
                        }
                    } else {
                        _state.value = UpdateUiState.NeedsInstallPermission(result.file)
                    }
                }

                is DownloadResult.Failure -> {
                    _state.value = UpdateUiState.Error(result.message)
                }
            }
        }
    }

    /** 没有显式传版本时，用当前挂起的那个（设置页「立即更新」走这条） */
    fun downloadAndInstall() {
        pendingManifest?.let { downloadAndInstall(it) }
    }

    /** 从「需要授权」状态返回后，继续安装已下载的文件 */
    fun installPending(file: File) {
        if (!ApkInstaller.canInstallPackages(context)) {
            _state.value = UpdateUiState.NeedsInstallPermission(file)
            return
        }
        if (ApkInstaller.install(context, file)) {
            _state.value = UpdateUiState.ReadyToInstall(file)
        } else {
            _state.value = UpdateUiState.Error("安装失败，请手动到文件管理器安装")
        }
    }

    fun openInstallPermissionSettings() = ApkInstaller.openInstallPermissionSettings(context)

    fun resetToIdle() {
        _state.value = UpdateUiState.Idle
    }
}
