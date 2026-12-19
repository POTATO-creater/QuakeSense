package com.zhenzhi.quakesense.feature.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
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

    /**
     * Bitmap 缓存（v0.0.5 卡顿优化）。
     * 震中样式只由「震度档位 + 震级档位」决定，组合数有限（7 档 × ~20 级），
     * 缓存后一次数据刷新只需画十几个新 Bitmap，而不是给每条记录都重画一张。
     * 上限 96 张，按 28px 半径算内存占用 < 1MB。
     */
    private val bitmapCache = object : LruCache<Int, Bitmap>(96) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    /** 震级量化到 0.5 一档，作为缓存 key 的一部分 */
    private fun magnitudeBucket(magnitude: Double): Int = (magnitude * 2).roundToInt()

    private fun cacheKey(tier: Int, bucket: Int): Int = tier * 1000 + bucket

    fun create(context: Context, quake: Earthquake): Drawable {
        val tier = quake.intensity.tier
        val magnitude = quake.magnitudeValue ?: 3.0
        val bucket = magnitudeBucket(magnitude)
        val key = cacheKey(tier, bucket)

        bitmapCache.get(key)?.let { cached ->
            return BitmapDrawable(context.resources, cached)
        }

        val baseColor = intensityColor(tier).toArgb()
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        // 半径按震级线性映射：3 级约 12px，8 级约 26px，避免大震标把小震完全盖住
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

        bitmapCache.put(key, bitmap)
        return BitmapDrawable(context.resources, bitmap)
    }

    /** 用户位置标记：蓝底 + 白色精度圈 + 中心点，明显区别于震中的震度色阶靶心 */
    private var userBitmap: Bitmap? = null

    fun createUserLocation(context: Context): Drawable {
        userBitmap?.let { return BitmapDrawable(context.resources, it) }
        val size = 44
        val c = size / 2f
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 半透明蓝色精度圈（IP 粗定位，圈越大表示越不精确）
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(50, 33, 150, 243) // #2196F3 蓝
        canvas.drawCircle(c, c, 20f, paint)

        // 实心蓝点
        paint.color = Color.rgb(33, 150, 243)
        canvas.drawCircle(c, c, 8f, paint)

        // 白色描边，任何底图上都清晰
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 2f
        canvas.drawCircle(c, c, 8f, paint)

        // 中心白点
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(c, c, 2.5f, paint)

        userBitmap = bitmap
        return BitmapDrawable(context.resources, bitmap)
    }
}
