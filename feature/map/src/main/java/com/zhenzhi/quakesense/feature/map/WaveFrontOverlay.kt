package com.zhenzhi.quakesense.feature.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Typeface
import com.zhenzhi.quakesense.core.common.SeismicWave
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.roundToInt

/**
 * 震中 P 波 / S 波前等时圈图层（v0.2.4）。
 *
 * 以震中为圆心，按 [SeismicWave] 的波速随时间扩散：
 *  - P 波（蓝，6.0 km/s）：先到、半径大
 *  - S 波（橙红，3.5 km/s）：后到、主要致灾波
 *
 * 性能要点：绘制完全在 osmdroid 的 [draw] 里按「当前时间 - 发震时刻」现算，
 * 只由每秒一次 mapView.invalidate() 驱动，不触发任何 Compose 重组、不重建 Marker。
 * 超过 [SeismicWave.MAX_PROPAGATION_SEC] 自动停止绘制，避免无意义的大圆长期占用画布。
 */
internal class WaveFrontOverlay(
    private val epicenterGcj: GeoPoint,
    private val originTimeMs: Long,
    private val userPointGcj: GeoPoint?,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : Overlay() {

    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        alpha = 200
    }
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")
        style = Paint.Style.FILL
        alpha = 24
    }
    private val sStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5722")
        style = Paint.Style.STROKE
        strokeWidth = 2.8f
        alpha = 220
    }
    private val sFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5722")
        style = Paint.Style.FILL
        alpha = 34
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107")
        style = Paint.Style.FILL
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9E9E9E")
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        alpha = 160
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        typeface = Typeface.DEFAULT_BOLD
    }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC212121")
    }
    private val bounds = Rect()
    private val scratch = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val elapsedSec = (nowMs() - originTimeMs) / 1000.0
        if (elapsedSec < 0.0 || elapsedSec > SeismicWave.MAX_PROPAGATION_SEC) return

        val density = mapView.resources.displayMetrics.density
        pStroke.strokeWidth = 2.4f * density
        sStroke.strokeWidth = 2.8f * density
        guidePaint.strokeWidth = 1.4f * density
        labelPaint.textSize = 11f * density

        val pRadius = SeismicWave.radiusKm(SeismicWave.Phase.P, elapsedSec)
        val sRadius = SeismicWave.radiusKm(SeismicWave.Phase.S, elapsedSec)

        // 先画 P 波（大圈，蓝），再画 S 波（小圈，橙红），保证 S 波压在上层
        drawRing(canvas, mapView, pRadius, pStroke, pFill, "P 波", density)
        drawRing(canvas, mapView, sRadius, sStroke, sFill, "S 波", density)

        // 震中点
        mapView.projection.toPixels(epicenterGcj, scratch)
        val ex = scratch.x.toFloat()
        val ey = scratch.y.toFloat()
        canvas.drawCircle(ex, ey, 4f * density, centerPaint)

        // 到用户位置的 P/S 到时标注（虚线 + 气泡）
        if (userPointGcj != null) {
            val distance = SeismicWave.distanceKm(
                epicenterGcj.latitude, epicenterGcj.longitude,
                userPointGcj.latitude, userPointGcj.longitude,
            )
            mapView.projection.toPixels(userPointGcj, scratch)
            val ux = scratch.x.toFloat()
            val uy = scratch.y.toFloat()
            canvas.drawLine(ex, ey, ux, uy, guidePaint)

            val pSec = SeismicWave.arrivalSeconds(distance, SeismicWave.Phase.P).roundToInt()
            val sSec = SeismicWave.arrivalSeconds(distance, SeismicWave.Phase.S).roundToInt()
            val text = when {
                elapsedSec >= sSec -> "P/S 波已到达"
                elapsedSec >= pSec -> "S 波约 ${(sSec - elapsedSec.toInt()).coerceAtLeast(0)} 秒后到达"
                else -> "P ${(pSec - elapsedSec.toInt()).coerceAtLeast(0)}s / S ${(sSec - elapsedSec.toInt()).coerceAtLeast(0)}s"
            }
            drawBubble(canvas, ux, uy, text, density)
        }
    }

    private fun drawRing(
        canvas: Canvas,
        mapView: MapView,
        radiusKm: Double,
        stroke: Paint,
        fill: Paint,
        label: String,
        density: Float,
    ) {
        val pts = SeismicWave.circlePoints(epicenterGcj.latitude, epicenterGcj.longitude, radiusKm)
        if (pts.isEmpty()) return
        val path = Path()
        val p = Point()
        pts.forEachIndexed { index, (lat, lon) ->
            mapView.projection.toPixels(GeoPoint(lat, lon), p)
            if (index == 0) path.moveTo(p.x.toFloat(), p.y.toFloat())
            else path.lineTo(p.x.toFloat(), p.y.toFloat())
        }
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)

        // 在东北 45° 方向的圈上标相位，避免与震中重叠
        val labelIdx = pts.size / 8
        val (lat, lon) = pts[labelIdx]
        mapView.projection.toPixels(GeoPoint(lat, lon), p)
        drawBubble(canvas, p.x.toFloat(), p.y.toFloat(), label, density, stroke.color)
    }

    private fun drawBubble(
        canvas: Canvas,
        x: Float,
        y: Float,
        text: String,
        density: Float,
        accent: Int? = null,
    ) {
        labelPaint.getTextBounds(text, 0, text.length, bounds)
        val pad = 5f * density
        val left = x - bounds.width() / 2f - pad
        val top = y - bounds.height() / 2f - pad
        val right = x + bounds.width() / 2f + pad
        val bottom = y + bounds.height() / 2f + pad
        val radius = 6f * density
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, labelBg)
        if (accent != null) {
            canvas.drawRoundRect(
                left, top, left + 3f * density, bottom, radius, radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent },
            )
        }
        canvas.drawText(text, x - bounds.width() / 2f, y + bounds.height() / 2f, labelPaint)
    }
}
