package com.devenlucaz.doscom.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Playful bezel Peek-a-Boo view (`0 KB` pure Canvas):
 * DosCom hides behind the left or right screen edge with one glowing eye peeking out until tapped.
 */
class PeekABooOverlayView(
    context: Context,
    private val isLeftEdge: Boolean,
    private val eyeColor: Int = Color.parseColor("#00F0FF")
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A0E1A")
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = eyeColor
        alpha = 110
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val eyeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = eyeColor
        alpha = 90
        style = Paint.Style.FILL
    }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = eyeColor
        style = Paint.Style.FILL
    }
    private val oval = RectF()
    private var blinkFactor = 1f
    private var animator: ValueAnimator? = null

    init {
        setWillNotDraw(false)
        animator = ValueAnimator.ofFloat(0.25f, 1f, 1f, 0.25f, 1f).apply {
            duration = 2800L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                blinkFactor = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (isLeftEdge) {
            oval.set(-w * 0.85f, 2f * density, w * 0.88f, h - 2f * density)
        } else {
            oval.set(w * 0.12f, 2f * density, w * 1.85f, h - 2f * density)
        }
        canvas.drawOval(oval, bodyPaint)
        canvas.drawOval(oval, rimPaint)

        val eyeX = if (isLeftEdge) w * 0.44f else w * 0.56f
        val eyeY = h * 0.5f
        val eyeRx = 6.5f * density
        val eyeRy = 8f * density * blinkFactor
        canvas.drawCircle(eyeX, eyeY, eyeRx * 1.8f, eyeGlowPaint)
        canvas.drawOval(eyeX - eyeRx, eyeY - eyeRy, eyeX + eyeRx, eyeY + eyeRy, eyePaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
        animator = null
    }
}
