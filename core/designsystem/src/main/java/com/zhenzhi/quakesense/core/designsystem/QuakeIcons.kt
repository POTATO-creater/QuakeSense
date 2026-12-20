package com.zhenzhi.quakesense.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// 自绘图标集
//
// 为什么不直接用 material-icons-extended：
//   1. 那个包会给 APK 增加 4MB 以上（几千个图标全打进去，R8 也裁不干净）
//   2. 图标风格统一不了：我们要的是"地震监测"的视觉语言（波形、震中靶心、深度）
//   3. 自绘 ImageVector 是纯代码，没有图片资源，任意尺寸不糊，也不吃密度桶
//
// 全部图标基于 24x24 画布、1.9dp 描边、圆角端点，随 Icon() 的 tint 自动变色。
// 想改某个图标，只改它自己的 path，不影响别人。
// ============================================================================

/** 内部构造器：统一画布尺寸，避免每个图标重复写样板 */
private fun quakeIcon(
    name: String,
    autoMirror: Boolean = false,
    builder: ImageVector.Builder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror,
).apply(builder).build()

/** 描边路径：线性图标用这个 */
private fun ImageVector.Builder.stroke(
    width: Float = 1.9f,
    pathBuilder: PathBuilder.() -> Unit,
) = path(
    fill = null,
    stroke = SolidColor(Color.Black),
    strokeLineWidth = width,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = pathBuilder,
)

/** 填充路径：实心点、箭头头部用这个 */
private fun ImageVector.Builder.solid(pathBuilder: PathBuilder.() -> Unit) = path(
    fill = SolidColor(Color.Black),
    stroke = null,
    pathBuilder = pathBuilder,
)

/**
 * 用折线逼近圆弧。
 *
 * ImageVector 的 arcTo 参数（rx, ry, rotation, largeArc, sweep, x, y）在 24dp 画布上
 * 极容易算错，一个符号错就画成怪形状，而且没有任何报错。
 * 折线近似没有这个问题：坐标是直接算出来的，肉眼可控。
 * 48 段在 24dp 画布上肉眼看不出多边形，圆角端点会把接缝抹平。
 */
private fun PathBuilder.arc(
    cx: Float,
    cy: Float,
    r: Float,
    startDeg: Float,
    sweepDeg: Float,
    moveToStart: Boolean = true,
    fullCircle: Boolean = false,
) {
    val count = (abs(sweepDeg) / 360f * 56f).toInt().coerceAtLeast(8)
    for (i in 0..count) {
        val deg = startDeg + sweepDeg * i / count
        val rad = deg * PI.toFloat() / 180f
        val x = cx + r * cos(rad)
        val y = cy + r * sin(rad)
        if (i == 0 && moveToStart) moveTo(x, y) else lineTo(x, y)
    }
    if (fullCircle) close()
}

object QuakeIcons {

    // ------------------------------------------------------------------
    // 品牌标记：地震波形。App 图标、顶栏、关于页共用同一条折线，
    // 保证"图标"和"应用内 Logo"是同一个东西。
    // ------------------------------------------------------------------
    val WaveMark: ImageVector by lazy {
        quakeIcon("QuakeWaveMark") {
            stroke(2.1f) {
                moveTo(2.6f, 12.8f)
                lineTo(5.9f, 12.8f)
                lineTo(7.8f, 8.0f)
                lineTo(9.9f, 17.9f)
                lineTo(12.0f, 4.8f)
                lineTo(14.1f, 16.0f)
                lineTo(16.1f, 10.2f)
                lineTo(17.8f, 12.8f)
                lineTo(21.4f, 12.8f)
            }
        }
    }

    /** 震中：同心圆 + 实心中心，表示"震源就在这" */
    val Epicenter: ImageVector by lazy {
        quakeIcon("QuakeEpicenter") {
            stroke(1.8f) {
                arc(12f, 12f, 8.4f, 0f, 360f, fullCircle = true)
                arc(12f, 12f, 4.8f, 0f, 360f)
            }
            solid {
                arc(12f, 12f, 1.9f, 0f, 360f, fullCircle = true)
            }
        }
    }

    /** 震源深度：地表线 + 向下箭头 */
    val Depth: ImageVector by lazy {
        quakeIcon("QuakeDepth") {
            stroke(1.9f) {
                moveTo(3.2f, 6.4f)
                lineTo(20.8f, 6.4f)
                moveTo(12f, 9.6f)
                lineTo(12f, 19.8f)
                moveTo(7.9f, 15.6f)
                lineTo(12f, 19.8f)
                lineTo(16.1f, 15.6f)
            }
        }
    }

    /** 震级：更密集的波形，和 [WaveMark] 区分开 */
    val Magnitude: ImageVector by lazy {
        quakeIcon("QuakeMagnitude") {
            stroke(1.7f) {
                moveTo(2.6f, 12.2f)
                lineTo(5.4f, 12.2f)
                lineTo(7.0f, 8.4f)
                lineTo(8.6f, 15.8f)
                lineTo(10.2f, 5.4f)
                lineTo(11.8f, 18.2f)
                lineTo(13.4f, 7.4f)
                lineTo(15.0f, 14.2f)
                lineTo(16.6f, 10.0f)
                lineTo(18.2f, 12.2f)
                lineTo(21.4f, 12.2f)
            }
        }
    }

    /** 首页：简笔房子（屋顶 + 房身 + 门） */
    val Home: ImageVector by lazy {
        quakeIcon("QuakeHome") {
            stroke(1.9f) {
                moveTo(3.4f, 10.8f)
                lineTo(12f, 3.8f)
                lineTo(20.6f, 10.8f)
                moveTo(5.8f, 9.6f)
                lineTo(5.8f, 20.2f)
                lineTo(18.2f, 20.2f)
                lineTo(18.2f, 9.6f)
                moveTo(9.8f, 20.2f)
                lineTo(9.8f, 14.2f)
                lineTo(14.2f, 14.2f)
                lineTo(14.2f, 20.2f)
            }
        }
    }

    /** 时光机：时钟外圈 + 逆时针回转箭头，表示"回到过去查地震" */
    val TimeMachine: ImageVector by lazy {
        quakeIcon("QuakeTimeMachine") {
            stroke(1.8f) {
                arc(12f, 12f, 7.4f, 50f, 300f)
                moveTo(12f, 7.4f)
                lineTo(12f, 12.2f)
                lineTo(15.6f, 14.4f)
                // 回转箭头尖（左上）
                moveTo(8.9f, 4.9f)
                lineTo(5.2f, 6.4f)
                lineTo(6.3f, 10.1f)
            }
        }
    }

    /** 时间 */
    val Clock: ImageVector by lazy {
        quakeIcon("QuakeClock") {
            stroke(1.9f) {
                arc(12f, 12f, 8.3f, 0f, 360f, fullCircle = true)
                moveTo(12f, 6.9f)
                lineTo(12f, 12.2f)
                lineTo(16.1f, 14.4f)
            }
        }
    }

    /** 位置：水滴形定位针 */
    val Location: ImageVector by lazy {
        quakeIcon("QuakeLocation") {
            stroke(1.9f) {
                arc(12f, 9.5f, 6.6f, 150f, 240f)
                lineTo(12f, 21.4f)
                close()
                arc(12f, 9.5f, 2.4f, 0f, 360f)
            }
        }
    }

    /** 警示三角：EEW、错误提示共用 */
    val Alert: ImageVector by lazy {
        quakeIcon("QuakeAlert") {
            stroke(1.9f) {
                moveTo(12f, 3.6f)
                lineTo(21.3f, 20.2f)
                lineTo(2.7f, 20.2f)
                close()
                moveTo(12f, 9.2f)
                lineTo(12f, 14.2f)
            }
            solid {
                arc(12f, 17.2f, 1.0f, 0f, 360f, fullCircle = true)
            }
        }
    }

    /** 刷新：缺口在右上的圆弧 + 箭头 */
    val Refresh: ImageVector by lazy {
        quakeIcon("QuakeRefresh") {
            stroke(1.9f) {
                arc(12f, 12f, 7.2f, 310f, 300f)
                // 箭头尖落在弧的终点 (9.54, 5.24)，两臂沿切线反方向张开
                moveTo(7.48f, 8.19f)
                lineTo(9.54f, 5.24f)
                lineTo(6.06f, 4.31f)
            }
        }
    }

    /** 设置：外环 + 八个齿 + 中心孔 */
    val Settings: ImageVector by lazy {
        quakeIcon("QuakeSettings") {
            stroke(1.8f) {
                arc(12f, 12f, 6.2f, 0f, 360f, fullCircle = true)
                for (i in 0 until 8) {
                    val deg = i * 45f
                    val rad = deg * PI.toFloat() / 180f
                    moveTo(12f + 6.4f * cos(rad), 12f + 6.4f * sin(rad))
                    lineTo(12f + 9.1f * cos(rad), 12f + 9.1f * sin(rad))
                }
                arc(12f, 12f, 2.7f, 0f, 360f)
            }
        }
    }

    /** 返回 */
    val ArrowBack: ImageVector by lazy {
        quakeIcon("QuakeArrowBack", autoMirror = true) {
            stroke(2.0f) {
                moveTo(19.5f, 12f)
                lineTo(4.6f, 12f)
                moveTo(10.6f, 5.6f)
                lineTo(4.4f, 12f)
                lineTo(10.6f, 18.4f)
            }
        }
    }

    /** 下载（应用内更新） */
    val Download: ImageVector by lazy {
        quakeIcon("QuakeDownload") {
            stroke(1.9f) {
                moveTo(12f, 3.6f)
                lineTo(12f, 15.2f)
                moveTo(7.2f, 10.6f)
                lineTo(12f, 15.6f)
                lineTo(16.8f, 10.6f)
                moveTo(4.4f, 17.4f)
                lineTo(4.4f, 20.0f)
                lineTo(19.6f, 20.0f)
                lineTo(19.6f, 17.4f)
            }
        }
    }

    val Close: ImageVector by lazy {
        quakeIcon("QuakeClose") {
            stroke(2.0f) {
                moveTo(6.0f, 6.0f)
                lineTo(18.0f, 18.0f)
                moveTo(18.0f, 6.0f)
                lineTo(6.0f, 18.0f)
            }
        }
    }

    val Check: ImageVector by lazy {
        quakeIcon("QuakeCheck") {
            stroke(2.1f) {
                moveTo(4.6f, 12.6f)
                lineTo(9.4f, 17.4f)
                lineTo(19.4f, 6.6f)
            }
        }
    }

    val Info: ImageVector by lazy {
        quakeIcon("QuakeInfo") {
            stroke(1.9f) {
                arc(12f, 12f, 8.4f, 0f, 360f, fullCircle = true)
                moveTo(12f, 11.0f)
                lineTo(12f, 16.4f)
            }
            solid {
                arc(12f, 7.9f, 1.0f, 0f, 360f, fullCircle = true)
            }
        }
    }

    /** 通知铃铛 */
    val Bell: ImageVector by lazy {
        quakeIcon("QuakeBell") {
            stroke(1.8f) {
                moveTo(6.0f, 16.4f)
                lineTo(6.0f, 11.2f)
                // 关键：moveToStart=false，让顶部弧和左壁连成一条子路径。
                // 若用默认的 true，弧会另起一条子路径，末尾 close() 会从右下角
                // 斜着拉回弧的起点，铃铛就变成一个歪三角。
                arc(12f, 11.2f, 6.0f, 180f, 180f, moveToStart = false)
                lineTo(18.0f, 16.4f)
                lineTo(20.0f, 18.2f)
                lineTo(4.0f, 18.2f)
                close()
                // 铃舌：向下凸的小弧
                moveTo(9.6f, 18.2f)
                arc(12f, 18.2f, 2.4f, 180f, -180f, moveToStart = false)
            }
        }
    }

    /** 统计：三根高低不同的柱子 */
    val Chart: ImageVector by lazy {
        quakeIcon("QuakeChart") {
            stroke(1.9f) {
                moveTo(3.6f, 20.4f)
                lineTo(20.4f, 20.4f)
                moveTo(6.6f, 20.4f)
                lineTo(6.6f, 13.0f)
                moveTo(12.0f, 20.4f)
                lineTo(12.0f, 6.4f)
                moveTo(17.4f, 20.4f)
                lineTo(17.4f, 10.2f)
            }
        }
    }

    /** 盾牌：数据源/隐私分组用 */
    val Shield: ImageVector by lazy {
        quakeIcon("QuakeShield") {
            stroke(1.8f) {
                moveTo(12f, 3.2f)
                lineTo(20.0f, 6.2f)
                lineTo(20.0f, 12.2f)
                curveTo(20.0f, 16.6f, 16.6f, 19.6f, 12.0f, 21.2f)
                curveTo(7.4f, 19.6f, 4.0f, 16.6f, 4.0f, 12.2f)
                lineTo(4.0f, 6.2f)
                close()
                moveTo(8.6f, 12.0f)
                lineTo(11.2f, 14.6f)
                lineTo(15.6f, 10.2f)
            }
        }
    }
}
