package com.devenlucaz.doscom.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * Lightweight holographic wall ladder rendered flush along a screen edge while DosCom climbs.
 */
class LadderOverlayView(
    context: Context,
    private val isLeftWall: Boolean
) : View(context) {

    private val density = context.resources.displayMetrics.density

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 0, 225, 255)
        style = Paint.Style.STROKE
        strokeWidth = 7f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 0, 240, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        strokeCap = Paint.Cap.ROUND
    }

    private val rungPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 165, 248, 255)
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
    }

    init {
        setWillNotDraw(false)
        alpha = 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padEdge = 5f * density
        val ladderW = 24f * density
        val rail1X = if (isLeftWall) padEdge else w - padEdge - ladderW
        val rail2X = rail1X + ladderW
        val topY = 6f * density
        val botY = (h - 6f * density).coerceAtLeast(topY + 12f)

        // Vertical wall rails
        canvas.drawLine(rail1X, topY, rail1X, botY, glowPaint)
        canvas.drawLine(rail2X, topY, rail2X, botY, glowPaint)
        canvas.drawLine(rail1X, topY, rail1X, botY, railPaint)
        canvas.drawLine(rail2X, topY, rail2X, botY, railPaint)

        // Horizontal climbing rungs spaced cleanly every 20dp
        val step = 20f * density
        var y = topY + step * 0.5f
        while (y < botY - 4f * density) {
            canvas.drawLine(rail1X, y, rail2X, y, glowPaint)
            canvas.drawLine(rail1X, y, rail2X, y, rungPaint)
            y += step
        }
    }
}
