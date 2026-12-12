package com.zhenzhi.quakesense.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// ============================================================================
// 插画：全部用 Canvas 现场绘制，没有一张 PNG
//
// 这么做的好处：
//   - 暗色/亮色主题自动跟随（颜色都是主题色，不是写死的图片像素）
//   - 任意屏幕密度都清晰，APK 里不占资源体积
//   - 波形本身就是这个产品的视觉语言，和 App 图标是同一套折线
// ============================================================================

/** 波形的归一化坐标：x 是 0~1 的横向位置，y 是 0~1 的纵向位置（0 在顶部） */
private val WAVE_HEAD = listOf(
    0.02f to 0.54f, 0.11f to 0.54f, 0.16f to 0.40f, 0.21f to 0.68f,
    0.26f to 0.22f, 0.31f to 0.84f, 0.36f to 0.32f, 0.41f to 0.64f,
    0.46f to 0.46f, 0.51f to 0.54f, 0.57f to 0.54f,
)

private val WAVE_TAIL = listOf(
    0.65f to 0.54f, 0.71f to 0.44f, 0.76f to 0.62f, 0.81f to 0.50f,
    0.87f to 0.54f, 0.98f to 0.54f,
)

/**
 * 空态插画：一条平缓的地震波形，说明"这里本来该有数据，只是现在没有"。
 */
@Composable
fun EmptyWaveIllustration(modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val dot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    Canvas(modifier.size(width = 168.dp, height = 96.dp)) {
        drawDotGrid(dot)
        drawWave(WAVE_HEAD + WAVE_TAIL, line, 2.2.dp.toPx())
    }
}

/**
 * 错误态插画：波形在中间断掉，后半段用错误色，读起来就是"信号中断"。
 */
@Composable
fun ErrorWaveIllustration(modifier: Modifier = Modifier) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val error = MaterialTheme.colorScheme.error
    val dot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    Canvas(modifier.size(width = 168.dp, height = 96.dp)) {
        drawDotGrid(dot)
        drawWave(WAVE_HEAD, dim, 2.2.dp.toPx())
        drawWave(WAVE_TAIL, error, 2.2.dp.toPx())
        // 断口：一道竖线 + 两侧短横，表示信号中断
        val x = size.width * 0.605f
        val y0 = size.height * 0.30f
        val y1 = size.height * 0.78f
        drawLine(
            color = error.copy(alpha = 0.7f),
            start = Offset(x, y0),
            end = Offset(x, y1),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        val gap = 4.dp.toPx()
        drawLine(error, Offset(x - gap, size.height * 0.54f), Offset(x - gap - 6.dp.toPx(), size.height * 0.54f), 1.6.dp.toPx(), StrokeCap.Round)
        drawLine(error, Offset(x + gap, size.height * 0.54f), Offset(x + gap + 6.dp.toPx(), size.height * 0.54f), 1.6.dp.toPx(), StrokeCap.Round)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDotGrid(color: Color) {
    val step = 12.dp.toPx()
    val r = 1.1.dp.toPx()
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) {
            drawCircle(color = color, radius = r, center = Offset(x, y))
            x += step
        }
        y += step
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWave(
    points: List<Pair<Float, Float>>,
    color: Color,
    strokeWidth: Float,
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { index, (nx, ny) ->
        val x = nx * size.width
        val y = ny * size.height
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
