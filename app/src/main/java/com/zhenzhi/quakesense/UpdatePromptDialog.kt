package com.zhenzhi.quakesense

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zhenzhi.quakesense.core.update.UpdateManager
import com.zhenzhi.quakesense.core.update.UpdateUiState

/**
 * 全局更新提示框。
 *
 * 只处理 [UpdateUiState.Available] 和下载失败两种状态，
 * 其余（检查中/下载中/已最新）由设置页承担，避免在列表页弹一堆进度条。
 */
@Composable
fun UpdatePromptDialog(updateManager: UpdateManager) {
    val state by updateManager.state.collectAsStateWithLifecycle()

    when (val current = state) {
        is UpdateUiState.Available -> {
            // 显式声明类型，避免 if/else 返回 lambda 时类型推断歧义
            val dismissButton: (@Composable () -> Unit)? = if (current.mandatory) {
                null
            } else {
                {
                    TextButton(onClick = { updateManager.skipCurrentVersion() }) {
                        Text("跳过此版本")
                    }
                }
            }

            AlertDialog(
                onDismissRequest = {
                    if (!current.mandatory) updateManager.dismiss()
                },
                title = { Text("发现新版本 v${current.manifest.versionName}") },
                text = {
                    Column {
                        if (current.manifest.changelog.isNotEmpty()) {
                            current.manifest.changelog.take(5).forEach { line ->
                                Text("· $line")
                            }
                        } else {
                            Text("本次更新包含问题修复与体验优化。")
                        }
                        if (current.manifest.sizeText.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("安装包 ${current.manifest.sizeText}")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { updateManager.downloadAndInstall(current.manifest) }) {
                        Text("立即更新")
                    }
                },
                dismissButton = dismissButton,
            )
        }

        is UpdateUiState.Error -> AlertDialog(
            onDismissRequest = { updateManager.resetToIdle() },
            title = { Text("更新失败") },
            text = { Text(current.message) },
            confirmButton = {
                TextButton(onClick = { updateManager.resetToIdle() }) { Text("知道了") }
            },
        )

        else -> Unit
    }
}
