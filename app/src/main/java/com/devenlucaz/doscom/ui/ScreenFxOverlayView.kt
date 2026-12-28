package com.devenlucaz.doscom.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight transparent particle & light FX overlay (`FLAG_NOT_TOUCHABLE`) drawing:
 * - Fading glowing cyan footprints along the floor
 * - Sparkle & heart bursts for headpats, discoveries, and twin high-fives
 * - Floating neon music notes & beat ripple rings during the Music Dance Floor
 * - Soft translucent flashlight spotlight cone in dark rooms (`Sensor.TYPE_LIGHT`)
 * - Charger electric sparks, magic star bursts, and party confetti
 */
class ScreenFxOverlayView(context: Context) : View(context) {

    private data class Particle(
        val kind: Int, // 0=footprint, 1=sparkle, 2=heart, 3=musicNote, 4=ring, 5=electric/confetti
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        val bornMs: Long,
        val lifeMs: Long,
        val sizePx: Float,
        val color: Int,
        val glyph: String = ""
    )

    private val density = context.resources.displayMetrics.density
    private val particles = ArrayList<Particle>(72)
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private var flashlightActive = false
    private var beamOriginX = 0f
    private var beamOriginY = 0f
    private var beamFacingRight = true

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val beamPath = Path()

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

    fun setFlashlightCone(enabled: Boolean, originX: Float = 0f, originY: Float = 0f, facingRight: Boolean = true) {
        val changed = flashlightActive != enabled ||
            kotlin.math.abs(beamOriginX - originX) > 2f ||
            kotlin.math.abs(beamOriginY - originY) > 2f ||
            beamFacingRight != facingRight
        flashlightActive = enabled
        beamOriginX = originX
        beamOriginY = originY
        beamFacingRight = facingRight
        if (changed) invalidate()
    }

    fun addFootprint(x: Float, y: Float, color: Int = Color.parseColor("#00E5FF")) {
        trimCap()
        particles.add(
            Particle(
                kind = 0, x = x, y = y, vx = 0f, vy = 0f,
                bornMs = SystemClock.uptimeMillis(), lifeMs = 2600L,
                sizePx = 4.5f * density, color = color
            )
        )
        ensureTicking()
    }

    fun burstHeartsAndSparkles(cx: Float, cy: Float, includeHearts: Boolean = true) {
        val now = SystemClock.uptimeMillis()
        val count = if (includeHearts) 8 else 6
        for (i in 0 until count) {
            trimCap()
            val angle = (i.toDouble() / count) * Math.PI * 2.0
            val speed = (0.8f + (i % 3) * 0.45f) * density
            val isHeart = includeHearts && (i % 2 == 0)
            particles.add(
                Particle(
                    kind = if (isHeart) 2 else 1,
                    x = cx, y = cy,
                    vx = (cos(angle) * speed * 0.7f).toFloat(),
                    vy = (sin(angle) * speed * 0.5f - 1.3f * density).toFloat(),
                    bornMs = now, lifeMs = if (isHeart) 1300L else 950L,
                    sizePx = (if (isHeart) 13f else 6f) * density,
                    color = if (isHeart) Color.parseColor("#FF6B9E") else Color.parseColor("#00F0FF")
                )
            )
        }
        ensureTicking()
    }

    fun burstMusicNotes(cx: Float, cy: Float, includePulseRing: Boolean = true) {
        val now = SystemClock.uptimeMillis()
        val notes = arrayOf("♪", "♫", "♬")
        val palette = intArrayOf(
            Color.parseColor("#00E5FF"),
            Color.parseColor("#FF6EC7"),
            Color.parseColor("#7CFFEA")
        )
        if (includePulseRing) {
            trimCap()
            particles.add(
                Particle(
                    kind = 4, x = cx, y = cy, vx = 0f, vy = 0f,
                    bornMs = now, lifeMs = 900L,
                    sizePx = 56f * density, color = Color.parseColor("#00E5FF")
                )
            )
        }
        for (i in 0 until 4) {
            trimCap()
            val spreadX = ((i - 1.5f) * 18f) * density
            particles.add(
                Particle(
                    kind = 3,
                    x = cx + spreadX * 0.4f,
                    y = cy - 12f * density,
                    vx = (i - 1.5f) * 0.55f * density,
                    vy = (-1.6f - (i % 2) * 0.55f) * density,
                    bornMs = now,
                    lifeMs = 1350L,
                    sizePx = (14f + (i % 2) * 3f) * density,
                    color = palette[i % palette.size],
                    glyph = notes[i % notes.size]
                )
            )
        }
        ensureTicking()
    }

    fun spawnRippleRing(cx: Float, cy: Float, color: Int = Color.parseColor("#00E5FF")) {
        trimCap()
        particles.add(
            Particle(
                kind = 4, x = cx, y = cy, vx = 0f, vy = 0f,
                bornMs = SystemClock.uptimeMillis(), lifeMs = 820L,
                sizePx = 64f * density, color = color
            )
        )
        ensureTicking()
    }

    fun burstElectricSparks(cx: Float, cy: Float) {
        val now = SystemClock.uptimeMillis()
        spawnRippleRing(cx, cy, Color.parseColor("#FFD54F"))
        val colors = intArrayOf(Color.parseColor("#FFE066"), Color.parseColor("#00E5FF"))
        for (i in 0 until 12) {
            trimCap()
            val a = (i.toDouble() / 12) * Math.PI * 2.0 + 0.15
            val spd = (2.1f + (i % 3) * 0.85f) * density
            particles.add(
                Particle(
                    kind = 5, x = cx, y = cy,
                    vx = (cos(a) * spd).toFloat(),
                    vy = (sin(a) * spd - 0.5f * density).toFloat(),
                    bornMs = now, lifeMs = 760L,
                    sizePx = 4.2f * density,
                    color = colors[i % colors.size]
                )
            )
        }
        ensureTicking()
    }

    fun burstMagicSparks(cx: Float, cy: Float) {
        val now = SystemClock.uptimeMillis()
        spawnRippleRing(cx, cy, Color.parseColor("#B366FF"))
        val palette = intArrayOf(
            Color.parseColor("#B366FF"),
            Color.parseColor("#00E5FF"),
            Color.parseColor("#FFFFFF")
        )
        for (i in 0 until 14) {
            trimCap()
            val a = (i.toDouble() / 14) * Math.PI * 2.0
            val spd = (1.5f + (i % 3) * 0.7f) * density
            particles.add(
                Particle(
                    kind = 1, x = cx, y = cy,
                    vx = (cos(a) * spd).toFloat(),
                    vy = (sin(a) * spd - 0.7f * density).toFloat(),
                    bornMs = now, lifeMs = 1050L,
                    sizePx = 5.5f * density,
                    color = palette[i % palette.size]
                )
            )
        }
        ensureTicking()
    }

    fun burstConfettiAndParty(cx: Float, cy: Float) {
        val now = SystemClock.uptimeMillis()
        spawnRippleRing(cx, cy, Color.parseColor("#FFD166"))
        val colors = intArrayOf(
            Color.parseColor("#00E5FF"),
            Color.parseColor("#FF5C8D"),
            Color.parseColor("#FFD166"),
            Color.parseColor("#6CE6A5")
        )
        for (i in 0 until 16) {
            trimCap()
            val a = -Math.PI * 0.15 - (i / 16.0) * Math.PI * 0.70 - 0.15
            val spd = (1.9f + (i % 4) * 0.65f) * density
            particles.add(
                Particle(
                    kind = 5, x = cx, y = cy,
                    vx = (cos(a) * spd * 1.15f).toFloat(),
                    vy = (sin(a) * spd - 1.1f * density).toFloat(),
                    bornMs = now, lifeMs = 1250L,
                    sizePx = 4.5f * density,
                    color = colors[i % colors.size]
                )
            )
        }
        ensureTicking()
    }

    private fun trimCap() {
        if (particles.size >= 72) particles.removeAt(0)
    }

    private fun ensureTicking() {
        if (!running) {
            running = true
            handler.post(tick)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (flashlightActive) {
            val dir = if (beamFacingRight) 1f else -1f
            val reach = 195f * density
            val spreadY = 78f * density
            val endX = beamOriginX + dir * reach
            beamPath.reset()
            beamPath.moveTo(beamOriginX, beamOriginY)
            beamPath.lineTo(endX, beamOriginY - spreadY * 0.55f)
            beamPath.lineTo(endX, beamOriginY + spreadY)
            beamPath.close()
            beamPaint.shader = LinearGradient(
                beamOriginX, beamOriginY, endX, beamOriginY + 12f * density,
                Color.argb(115, 165, 243, 255),
                Color.argb(0, 0, 229, 255),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(beamPath, beamPaint)
            beamPaint.shader = null
        }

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
                        p.x - p.sizePx, p.y - p.sizePx * 0.55f,
                        p.x + p.sizePx, p.y + p.sizePx * 0.55f,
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
                3 -> {
                    paint.textSize = p.sizePx
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText(p.glyph, p.x, p.y, paint)
                }
                4 -> {
                    ringPaint.color = p.color
                    ringPaint.alpha = ((1f - t) * 190f).toInt().coerceIn(0, 255)
                    ringPaint.strokeWidth = (2.8f - 1.5f * t) * density
                    val rad = (14f * density) + p.sizePx * t
                    canvas.drawCircle(p.x, p.y, rad, ringPaint)
                }
                5 -> {
                    canvas.save()
                    canvas.translate(p.x, p.y)
                    canvas.rotate(t * 240f)
                    canvas.drawRect(-p.sizePx, -p.sizePx * 0.55f, p.sizePx, p.sizePx * 0.55f, paint)
                    canvas.restore()
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        flashlightActive = false
        handler.removeCallbacksAndMessages(null)
        particles.clear()
    }
}
