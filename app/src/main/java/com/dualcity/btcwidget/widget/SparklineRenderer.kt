package com.dualcity.btcwidget.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.dualcity.btcwidget.model.WidgetTheme

data class NormalizedPoint(val x: Float, val y: Float)

object SparklineRenderer {

    /**
     * Pure JVM-testable helper that maps raw price points into normalized [0f..1f] coordinates
     * where y=0f is top (max price) and y=1f is bottom (min price).
     */
    fun normalizePoints(values: List<Double>): List<NormalizedPoint> {
        val finite = values.filter { it.isFinite() }
        if (finite.isEmpty()) return emptyList()
        if (finite.size == 1) {
            return listOf(NormalizedPoint(0f, 0.5f), NormalizedPoint(1f, 0.5f))
        }
        val minVal = finite.min()
        val maxVal = finite.max()
        val range = maxVal - minVal
        val denom = (finite.size - 1).toFloat()

        return finite.mapIndexed { index, v ->
            val x = index / denom
            val y = if (range <= 1e-9) {
                0.5f
            } else {
                (1.0 - ((v - minVal) / range)).toFloat().coerceIn(0f, 1f)
            }
            NormalizedPoint(x, y)
        }
    }

    fun renderBitmap(
        values: List<Double>,
        isPositive: Boolean,
        theme: WidgetTheme,
        widthPx: Int = 162,
        heightPx: Int = 60
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val points = normalizePoints(values)
        if (points.size < 2) return bitmap

        val strokeColor = sparkColor(isPositive, theme)
        val padX = 6f
        val padY = 8f
        val drawW = (widthPx - padX * 2f).coerceAtLeast(1f)
        val drawH = (heightPx - padY * 2f).coerceAtLeast(1f)

        val linePath = Path()
        val fillPath = Path()

        var lastX = padX
        var lastY = padY
        points.forEachIndexed { idx, pt ->
            val px = padX + pt.x * drawW
            val py = padY + pt.y * drawH
            if (idx == 0) {
                linePath.moveTo(px, py)
                fillPath.moveTo(px, heightPx - 2f)
                fillPath.lineTo(px, py)
            } else {
                linePath.lineTo(px, py)
                fillPath.lineTo(px, py)
            }
            lastX = px
            lastY = py
        }
        fillPath.lineTo(lastX, heightPx - 2f)
        fillPath.close()

        val fillAlpha = if (theme == WidgetTheme.LIGHT) 72 else 56
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                padY,
                0f,
                heightPx.toFloat(),
                Color.argb(fillAlpha, Color.red(strokeColor), Color.green(strokeColor), Color.blue(strokeColor)),
                Color.argb(0, Color.red(strokeColor), Color.green(strokeColor), Color.blue(strokeColor)),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, fillPaint)

        // Subtle shadow behind the line so it stands out cleanly on a 0% transparent widget
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = if (theme == WidgetTheme.LIGHT) Color.argb(120, 0, 0, 0) else Color.argb(120, 255, 255, 255)
        }
        canvas.drawPath(linePath, shadowPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = strokeColor
        }
        canvas.drawPath(linePath, strokePaint)

        // Highlight latest point with a crisp dot
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = strokeColor
        }
        canvas.drawCircle(lastX, lastY, 4.5f, dotPaint)

        return bitmap
    }

    fun sparkColor(isPositive: Boolean, theme: WidgetTheme): Int = when (theme) {
        WidgetTheme.LIGHT -> if (isPositive) Color.parseColor("#4ADE80") else Color.parseColor("#F87171")
        WidgetTheme.DARK -> if (isPositive) Color.parseColor("#15803D") else Color.parseColor("#B91C1C")
    }
}
