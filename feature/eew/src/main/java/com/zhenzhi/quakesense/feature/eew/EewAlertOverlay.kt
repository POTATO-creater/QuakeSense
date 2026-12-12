package com.zhenzhi.quakesense.feature.eew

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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.designsystem.intensityColor
import com.zhenzhi.quakesense.core.designsystem.intensityOnColor
import com.zhenzhi.quakesense.core.network.model.EewAlert
import kotlinx.coroutines.flow.collectLatest

/**
 * 全屏预警浮层。
 *
 * 用 Compose 覆盖在导航宿主外层，而不是单独开一个 Activity：
 *  - 不需要在新的 Activity 里重建状态
 *  - App 在前台时用户能立刻看到，无需等待页面切换
 * 后台时靠通知提醒（见 EewNotifier）。
 */
@Composable
fun EewAlertOverlay(content: @Composable () -> Unit) {
    var alert by remember { mutableStateOf<EewAlert?>(null) }

    LaunchedEffect(Unit) {
        EewCenter.alerts.collectLatest { incoming ->
            if (incoming.shouldNotify) alert = incoming
        }
    }

    Box(Modifier.fillMaxSize()) {
        content()
        alert?.let { current ->
            EewAlertScreen(alert = current, onDismiss = { alert = null })
        }
    }
}

@Composable
private fun EewAlertScreen(alert: EewAlert, onDismiss: () -> Unit) {
    val tier = alert.maxIntensity.tier
    val baseColor = intensityColor(tier)
    val onColor = intensityOnColor(tier)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(baseColor, baseColor.copy(alpha = 0.88f), Color(0xFF0B0E12)),
                ),
            )
            .systemBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (alert.isWarning) "紧急地震速报" else "地震速报",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = onColor.copy(alpha = 0.85f),
                letterSpacing = 4.sp,
            )

            Spacer(Modifier.height(40.dp))

            Text(
                text = alert.maxIntensity.shortLabel,
                fontSize = 132.sp,
                fontWeight = FontWeight.Black,
                color = onColor,
                textAlign = TextAlign.Center,
            )
            Text(
                text = alert.maxIntensity.displayName,
                style = MaterialTheme.typography.titleLarge,
                color = onColor.copy(alpha = 0.9f),
            )

            Spacer(Modifier.height(32.dp))

            Text(
                text = alert.place,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                EewMetric("震级", Formatters.magnitude(alert.magnitude), onColor)
                EewMetric("深度", Formatters.depth(alert.depth), onColor)
                EewMetric("报数", "第${alert.serial}报", onColor)
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "发震时刻 ${TimeFormats.toDisplayFull(alert.originTime)}",
                style = MaterialTheme.typography.bodyMedium,
                color = onColor.copy(alpha = 0.8f),
            )

            Spacer(Modifier.weight(1f))

            Text(
                text = "预测震度，非实测结果。请立即就近避险，以官方发布为准。",
                style = MaterialTheme.typography.labelSmall,
                color = onColor.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.18f),
                    contentColor = Color.White,
                ),
            ) {
                Text("我已知晓", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EewMetric(label: String, value: String, onColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = onColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = onColor.copy(alpha = 0.7f),
        )
    }
}
