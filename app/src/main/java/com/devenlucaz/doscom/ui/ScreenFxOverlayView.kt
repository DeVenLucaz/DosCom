package com.devenlucaz.doscom.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight transparent particle FX overlay (`FLAG_NOT_TOUCHABLE`) drawing:
 * - Fading glowing cyan footprints along the floor
 * - Sparkle & heart bursts for headpats, discoveries, and twin high-fives
 */
class ScreenFxOverlayView(context: Context) : View(context) {

    private data class Particle(
        val kind: Int, // 0 = footprint, 1 = sparkle, 2 = heart
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        val bornMs: Long,
        val lifeMs: Long,
        val sizePx: Float,
        val color: Int
    )

    private val density = context.resources.displayMetrics.density
    private val particles = ArrayList<Particle>(64)
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            particles.removeAll { now - it.bornMs >= it.lifeMs }
            if (particles.isEmpty()) {
                running = false
                invalidate()
                return
            }
            for (p in particles) {
                p.x += p.vx
                p.y += p.vy
            }
            invalidate()
            handler.postDelayed(this, 33L)
        }
    }

    init {
        setWillNotDraw(false)
    }

    fun addFootprint(x: Float, y: Float, color: Int = Color.parseColor("#00E5FF")) {
        if (particles.size >= 60) particles.removeAt(0)
        particles.add(
            Particle(
                kind = 0,
                x = x,
                y = y,
                vx = 0f,
                vy = 0f,
                bornMs = SystemClock.uptimeMillis(),
                lifeMs = 2600L,
                sizePx = 4.5f * density,
                color = color
            )
        )
        ensureTicking()
    }

    fun burstHeartsAndSparkles(cx: Float, cy: Float, includeHearts: Boolean = true) {
        val now = SystemClock.uptimeMillis()
        val count = if (includeHearts) 8 else 6
        for (i in 0 until count) {
            if (particles.size >= 60) particles.removeAt(0)
            val angle = (i.toDouble() / count) * Math.PI * 2.0
            val speed = (0.8f + (i % 3) * 0.45f) * density
            val isHeart = includeHearts && (i % 2 == 0)
            particles.add(
                Particle(
                    kind = if (isHeart) 2 else 1,
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed * 0.7f).toFloat(),
                    vy = (sin(angle) * speed * 0.5f - 1.3f * density).toFloat(),
                    bornMs = now,
                    lifeMs = if (isHeart) 1300L else 950L,
                    sizePx = (if (isHeart) 13f else 6f) * density,
                    color = if (isHeart) Color.parseColor("#FF6B9E") else Color.parseColor("#00F0FF")
                )
            )
        }
        ensureTicking()
    }

    private fun ensureTicking() {
        if (!running) {
            running = true
            handler.post(tick)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (particles.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        for (p in particles) {
            val t = ((now - p.bornMs).toFloat() / p.lifeMs).coerceIn(0f, 1f)
            val alpha = ((1f - t) * (if (p.kind == 0) 135f else 245f)).toInt().coerceIn(0, 255)
            paint.color = p.color
            paint.alpha = alpha
            when (p.kind) {
                0 -> {
                    canvas.drawOval(
                        p.x - p.sizePx,
                        p.y - p.sizePx * 0.55f,
                        p.x + p.sizePx,
                        p.y + p.sizePx * 0.55f,
                        paint
                    )
                }
                1 -> {
                    canvas.drawCircle(p.x, p.y, p.sizePx * (1f - 0.3f * t), paint)
                }
                2 -> {
                    paint.textSize = p.sizePx
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("♥", p.x, p.y, paint)
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        handler.removeCallbacksAndMessages(null)
        particles.clear()
    }
}
