package com.devenlucaz.doscom.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

/**
 * Playful bezel Peek-a-Boo view using the actual DosCom sprite (`body_r06` + tinted `eyes_r06`)
 * peeking shyly out from behind the left or right screen edge until tapped.
 */
class PeekABooOverlayView(
    context: Context,
    private val isLeftEdge: Boolean,
    private val eyeColor: Int = Color.parseColor("#00F0FF")
) : View(context) {

    companion object {
        private const val CELL_SIZE = 384
        @Volatile private var cachedBodySheet: Bitmap? = null
        @Volatile private var cachedEyesSheet: Bitmap? = null

        private fun ensureSprites(context: Context): Pair<Bitmap?, Bitmap?> {
            if (cachedBodySheet == null) {
                synchronized(this) {
                    if (cachedBodySheet == null) {
                        val assets = context.applicationContext.assets
                        cachedBodySheet = runCatching {
                            assets.open("sprites/body_r06.webp").use { BitmapFactory.decodeStream(it) }
                        }.getOrNull()
                        cachedEyesSheet = runCatching {
                            assets.open("sprites/eyes_r06.webp").use { BitmapFactory.decodeStream(it) }
                        }.getOrNull()
                    }
                }
            }
            return cachedBodySheet to cachedEyesSheet
        }
    }

    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        colorFilter = PorterDuffColorFilter(eyeColor, PorterDuff.Mode.SRC_IN)
    }
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A0E1A")
        style = Paint.Style.FILL
    }
    private val srcRect = Rect(0, 0, CELL_SIZE, CELL_SIZE)
    private val dstRect = RectF()
    private var peekSlideFraction = 1f
    private var eyeGlowPulse = 1f
    private var animator: ValueAnimator? = null

    init {
        setWillNotDraw(false)
        ensureSprites(context)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                val t = it.animatedValue as Float
                peekSlideFraction = 0.86f + 0.14f * t
                eyeGlowPulse = 0.72f + 0.28f * t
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

        val (body, eyes) = ensureSprites(context)
        if (body == null) {
            // Minimal safe fallback only if asset decode ever failed
            val r = minOf(w, h) * 0.42f
            canvas.drawCircle(if (isLeftEdge) w * 0.25f else w * 0.75f, h * 0.5f, r, fallbackPaint)
            return
        }

        // Render full 384x384 character anchored partly off the bezel so DosCom's actual face,
        // teardrop hood & waving hand peek cleanly into the screen.
        val spriteSize = h * 0.96f
        val leanDeg = if (isLeftEdge) 14f else -14f
        val slideX = spriteSize * 0.22f * peekSlideFraction
        val centerX = if (isLeftEdge) slideX else w - slideX
        val centerY = h * 0.52f
        val half = spriteSize * 0.5f

        canvas.save()
        canvas.clipRect(0f, 0f, w, h)
        canvas.rotate(leanDeg, centerX, centerY)
        if (!isLeftEdge) {
            // Mirror when peeking from right edge so waving hand extends inward toward the screen
            canvas.scale(-1f, 1f, centerX, centerY)
        }
        dstRect.set(centerX - half, centerY - half, centerX + half, centerY + half)
        canvas.drawBitmap(body, srcRect, dstRect, spritePaint)
        eyes?.let {
            eyePaint.alpha = (205 + (50 * eyeGlowPulse)).toInt().coerceIn(160, 255)
            canvas.drawBitmap(it, srcRect, dstRect, eyePaint)
        }
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
        animator = null
    }
}
