package com.zhenzhi.quakesense.feature.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.toArgb
import com.zhenzhi.quakesense.core.designsystem.intensityColor
import com.zhenzhi.quakesense.core.network.model.Earthquake
import kotlin.math.roundToInt

/**
 * 自绘震中标记 —— 沿用 App 的震度色阶，不用任何图片资源。
 *
 * 视觉语义（和列表的 IntensityBadge 一致，用户一眼就能对应上）：
 *  - 颜色 = 震度档位（灰/蓝/黄/橙/红/深红）
 *  - 半径 = 震级，越大震级越高
 *  - 靶心圆 = 和 QuakeIcons.Epicenter「震中」图标同形
 *
 * 为什么用代码画 Drawable 而不是放 PNG：
 *  1. 无需为不同震度切 7 套图，颜色是从 [intensityColor] 单一来源取的
 *  2. 任意密度不糊，也不吃 APK 体积（低配机的存储/内存都敏感）
 *  3. 改色阶只改 Theme.kt，地图自动跟着变
 */
internal object QuakeMarker {

    fun create(context: Context, quake: Earthquake): Drawable {
        val tier = quake.intensity.tier
        val baseColor = intensityColor(tier).toArgb()
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        // 半径按震级线性映射：3 级约 12px，8 级约 26px，避免大震标把小震完全盖住
        val magnitude = quake.magnitudeValue ?: 3.0
        val radiusPx = (10 + magnitude * 2.2).roundToInt().coerceIn(9, 28)
        val size = radiusPx * 2 + 8 // 给外圈留白，避免被裁切
        val c = size / 2f

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 外圈光晕：半透明，让密集区域的震中也能分辨
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(60, r, g, b)
        canvas.drawCircle(c, c, radiusPx.toFloat(), paint)

        // 实心圆：震度主色
        paint.color = Color.rgb(r, g, b)
        canvas.drawCircle(c, c, radiusPx * 0.62f, paint)

        // 白色描边：任何底图（浅色/深色）上都清晰可见
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 1.6f
        canvas.drawCircle(c, c, radiusPx * 0.62f, paint)

        // 中心小点：和震中图标呼应
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(c, c, 2.2f, paint)

        return BitmapDrawable(context.resources, bitmap)
    }
}
