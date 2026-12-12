package com.zhenzhi.quakesense.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.zhenzhi.quakesense.core.common.AppLog
import java.io.File

/**
 * 调起系统安装器。
 *
 * 有两个坑必须处理：
 *  1. Android 7+ 必须用 FileProvider 传 content:// URI，直接传 file:// 会抛 FileUriExposedException
 *  2. Android 8+ 需要用户授权「安装未知来源应用」，没授权时 startActivity 会静默失败
 */
object ApkInstaller {

    /** 是否已获得「安装未知应用」权限（API 26+ 需要） */
    fun canInstallPackages(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return context.packageManager.canRequestPackageInstalls()
    }

    /** 打开系统的「安装未知应用」授权页 */
    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { AppLog.e("打开安装权限设置失败", it) }
    }

    /**
     * 安装 APK。
     * @return true 表示已经成功调起系统安装界面；false 表示缺少权限或被系统拒绝
     */
    fun install(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0) {
            AppLog.e("安装失败：文件不存在或大小为 0 -> ${apkFile.absolutePath}")
            return false
        }
        if (!canInstallPackages(context)) {
            AppLog.w("未获得安装未知应用权限")
            return false
        }

        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse { throwable ->
            AppLog.e("调起安装器失败", throwable)
            false
        }
    }
}
