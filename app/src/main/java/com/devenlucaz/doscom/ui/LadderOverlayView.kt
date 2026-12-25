package com.devenlucaz.doscom.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View

/**
 * Minimal translucent micro-rail along the screen bezel while DosCom climbs.
 * Kept intentionally hairline-thin and low-alpha so it never dwarfs the companion
 * or covers underlying app content.
 */
class LadderOverlayView(
    context: Context,
    private val isLeftWall: Boolean
) : View(context) {

    private val density = context.resources.displayMetrics.density

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 120, 232, 255)
        strokeWidth = 3.2f * density
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }

    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(105, 165, 248, 255)
        strokeWidth = 1.0f * density
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }

    private val rungPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 195, 252, 255)
        strokeWidth = 1.1f * density
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }

    private var lastHeight = -1

    private fun updateShadersIfNeeded(h: Float) {
        val hInt = h.toInt()
        if (hInt == lastHeight || h <= 4f) return
        lastHeight = hInt
        val fadeStop = ((20f * density) / h).coerceIn(0.05f, 0.3f)
        val railShader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb(0, 165, 248, 255),
                Color.argb(105, 165, 248, 255),
                Color.argb(105, 165, 248, 255),
                Color.argb(0, 165, 248, 255)
            ),
            floatArrayOf(0f, fadeStop, 1f - fadeStop, 1f),
            Shader.TileMode.CLAMP
        )
        val rungShader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb(0, 195, 252, 255),
                Color.argb(95, 195, 252, 255),
                Color.argb(95, 195, 252, 255),
                Color.argb(0, 195, 252, 255)
            ),
            floatArrayOf(0f, fadeStop, 1f - fadeStop, 1f),
            Shader.TileMode.CLAMP
        )
        railPaint.shader = railShader
        rungPaint.shader = rungShader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        updateShadersIfNeeded(h)

        val padEdge = 1.5f * density
        val trackW = (4.2f * density).coerceAtMost((w - padEdge * 2f).coerceAtLeast(2.5f * density))
        val rail1X = if (isLeftWall) padEdge else (w - padEdge - trackW)
        val rail2X = rail1X + trackW
        val topY = 2f * density
        val botY = (h - 2f * density).coerceAtLeast(topY + 8f)

        canvas.drawLine(rail1X, topY, rail1X, botY, glowPaint)
        canvas.drawLine(rail2X, topY, rail2X, botY, glowPaint)
        canvas.drawLine(rail1X, topY, rail1X, botY, railPaint)
        canvas.drawLine(rail2X, topY, rail2X, botY, railPaint)

        val step = 11f * density
        var y = topY + step * 0.5f
        while (y < botY - 2f * density) {
            canvas.drawLine(rail1X + 0.5f, y, rail2X - 0.5f, y, rungPaint)
            y += step
        }
    }
}
