package com.devenlucaz.doscom.character

import android.annotation.SuppressLint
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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.LruCache
import android.view.Choreographer
import android.view.MotionEvent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class CompanionRenderer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    enum class RenderMode {
        SPRITE_2D,
        MODEL_3D
    }

    private data class RowBitmaps(val body: Bitmap, val eyes: Bitmap?)

    private data class FrameFaceAnchor(
        val hasFaceEyes: Boolean,
        val lMinX: Float,
        val lMinY: Float,
        val lMaxX: Float,
        val lMaxY: Float,
        val rMinX: Float,
        val rMinY: Float,
        val rMaxX: Float,
        val rMaxY: Float,
        val mMinX: Float,
        val mMinY: Float,
        val mMaxX: Float,
        val mMaxY: Float,
        val hasChest: Boolean,
        val chestX: Float,
        val chestY: Float
    )

    companion object {
        private const val SPRITE_FRAMES = 12
        private const val SPRITE_COLS = 4
        private const val SPRITE_CELL = 384
        private const val PROP_COLS = 6
        private const val PROP_CELL = 256

        private val spriteRowCache = object : LruCache<Int, RowBitmaps>(4) {
            override fun entryRemoved(evicted: Boolean, key: Int?, oldValue: RowBitmaps?, newValue: RowBitmaps?) {
                // Keep GC-managed without forced recycle in case a frame draw is mid-flight
            }
        }

        private val frameAnchorCache = HashMap<Int, Array<FrameFaceAnchor?>>()

        private fun getFrameAnchor(row: Int, frame: Int, rowBitmaps: RowBitmaps): FrameFaceAnchor? {
            if (row != 0 && row != 1 && row != 6 && row != 7 && row != 8) return null
            val f = frame.coerceIn(0, SPRITE_FRAMES - 1)
            synchronized(frameAnchorCache) {
                val arr = frameAnchorCache.getOrPut(row) { arrayOfNulls(SPRITE_FRAMES) }
                arr[f]?.let { return it }
            }
            val computed = extractFrameAnchor(rowBitmaps, f)
            synchronized(frameAnchorCache) {
                val arr = frameAnchorCache.getOrPut(row) { arrayOfNulls(SPRITE_FRAMES) }
                arr[f] = computed
            }
            return computed
        }

        private fun extractFrameAnchor(rowBitmaps: RowBitmaps, frame: Int): FrameFaceAnchor {
            val col = frame % SPRITE_COLS
            val gridRow = frame / SPRITE_COLS
            val baseX = col * SPRITE_CELL
            val baseY = gridRow * SPRITE_CELL
            val eyes = rowBitmaps.eyes ?: return FrameFaceAnchor(
                false, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, false, 0.5f, 0.56f
            )

            var eMinX = SPRITE_CELL
            var eMaxX = -1
            var eMinY = SPRITE_CELL
            var eMaxY = -1
            val step = 3
            var ly = 48
            while (ly < SPRITE_CELL - 48) {
                var lx = 48
                while (lx < SPRITE_CELL - 48) {
                    val alpha = Color.alpha(eyes.getPixel(baseX + lx, baseY + ly))
                    if (alpha > 90) {
                        if (lx < eMinX) eMinX = lx
                        if (lx > eMaxX) eMaxX = lx
                        if (ly < eMinY) eMinY = ly
                        if (ly > eMaxY) eMaxY = ly
                    }
                    lx += step
                }
                ly += step
            }

            if (eMaxX - eMinX < 28 || eMaxY - eMinY < 16) {
                return FrameFaceAnchor(
                    false, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, false, 0.5f, 0.56f
                )
            }

            val mouthSplitY = eMinY + ((eMaxY - eMinY) * 0.72f).toInt()
            var uMinX = SPRITE_CELL
            var uMaxX = -1
            var yScan = eMinY
            while (yScan <= mouthSplitY) {
                var xScan = eMinX
                while (xScan <= eMaxX) {
                    if (Color.alpha(eyes.getPixel(baseX + xScan, baseY + yScan)) > 90) {
                        if (xScan < uMinX) uMinX = xScan
                        if (xScan > uMaxX) uMaxX = xScan
                    }
                    xScan += step
                }
                yScan += step
            }
            val midX = (uMinX + uMaxX) / 2

            var lMinX = SPRITE_CELL; var lMaxX = -1; var lMinY = SPRITE_CELL; var lMaxY = -1
            var rMinX = SPRITE_CELL; var rMaxX = -1; var rMinY = SPRITE_CELL; var rMaxY = -1
            var mMinX = SPRITE_CELL; var mMaxX = -1; var mMinY = SPRITE_CELL; var mMaxY = -1

            var y = eMinY
            while (y <= eMaxY) {
                var x = eMinX
                while (x <= eMaxX) {
                    if (Color.alpha(eyes.getPixel(baseX + x, baseY + y)) > 90) {
                        if (y <= mouthSplitY) {
                            if (x < midX - 2) {
                                if (x < lMinX) lMinX = x
                                if (x > lMaxX) lMaxX = x
                                if (y < lMinY) lMinY = y
                                if (y > lMaxY) lMaxY = y
                            } else if (x > midX + 2) {
                                if (x < rMinX) rMinX = x
                                if (x > rMaxX) rMaxX = x
                                if (y < rMinY) rMinY = y
                                if (y > rMaxY) rMaxY = y
                            }
                        } else {
                            if (x < mMinX) mMinX = x
                            if (x > mMaxX) mMaxX = x
                            if (y < mMinY) mMinY = y
                            if (y > mMaxY) mMaxY = y
                        }
                    }
                    x += step
                }
                y += step
            }

            val hasEyes = (lMaxX - lMinX >= 10) && (rMaxX - rMinX >= 10) &&
                (lMaxY - lMinY >= 8) && (rMaxY - rMinY >= 8)
            val faceCx = if (hasEyes) ((lMinX + rMaxX) * 0.5f).toInt() else midX
            val chestTop = (eMaxY + 26).coerceAtMost(SPRITE_CELL - 24)
            val chestBottom = (eMaxY + 94).coerceAtMost(SPRITE_CELL - 12)
            val chestLeft = max(24, faceCx - 48)
            val chestRight = min(SPRITE_CELL - 24, faceCx + 48)

            var cSumX = 0L
            var cSumY = 0L
            var cCount = 0
            val body = rowBitmaps.body
            var cyScan = chestTop
            while (cyScan <= chestBottom) {
                var cxScan = chestLeft
                while (cxScan <= chestRight) {
                    val px = body.getPixel(baseX + cxScan, baseY + cyScan)
                    val a = Color.alpha(px)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    if (a > 120 && g > 110 && b > 135 && (g + b) > (r * 2 + 45)) {
                        cSumX += cxScan
                        cSumY += cyScan
                        cCount++
                    }
                    cxScan += 4
                }
                cyScan += 4
            }

            val inv = 1f / SPRITE_CELL.toFloat()
            val hasChest = hasEyes && eMaxY < 285
            val chestNormX = if (cCount >= 4) (cSumX.toFloat() / cCount) * inv else (faceCx.toFloat() * inv)
            val chestNormY = if (cCount >= 4) (cSumY.toFloat() / cCount) * inv else ((eMaxY + 58).coerceAtMost(350).toFloat() * inv)

            return FrameFaceAnchor(
                hasFaceEyes = hasEyes,
                lMinX = lMinX * inv, lMinY = lMinY * inv, lMaxX = (lMaxX + step) * inv, lMaxY = (lMaxY + step) * inv,
                rMinX = rMinX * inv, rMinY = rMinY * inv, rMaxX = (rMaxX + step) * inv, rMaxY = (rMaxY + step) * inv,
                mMinX = mMinX * inv, mMinY = mMinY * inv, mMaxX = (mMaxX + step) * inv, mMaxY = (mMaxY + step) * inv,
                hasChest = hasChest,
                chestX = chestNormX,
                chestY = chestNormY
            )
        }

        @Volatile private var cachedPropSheet: Bitmap? = null

        private fun getRowBitmaps(context: Context, row: Int): RowBitmaps? {
            val safeRow = row.coerceIn(0, 19)
            spriteRowCache.get(safeRow)?.let { return it }
            synchronized(spriteRowCache) {
                spriteRowCache.get(safeRow)?.let { return it }
                val assets = context.applicationContext.assets
                val bodyName = String.format(Locale.US, "sprites/body_r%02d.webp", safeRow)
                val eyesName = String.format(Locale.US, "sprites/eyes_r%02d.webp", safeRow)
                val body = runCatching {
                    assets.open(bodyName).use { BitmapFactory.decodeStream(it) }
                }.getOrNull() ?: return null
                val eyes = runCatching {
                    assets.open(eyesName).use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                return RowBitmaps(body, eyes).also { spriteRowCache.put(safeRow, it) }
            }
        }

        private fun getPropSheet(context: Context): Bitmap? {
            cachedPropSheet?.let { return it }
            synchronized(this) {
                cachedPropSheet?.let { return it }
                val decoded = runCatching {
                    context.applicationContext.assets.open("toy_props_sheet.webp").use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
                cachedPropSheet = decoded
                return decoded
            }
        }
    }

    var renderMode: RenderMode = RenderMode.SPRITE_2D
        set(value) {
            if (field == value) return
            field = value
            applyRenderMode()
        }

    var state = AnimationState()
        set(value) {
            val animChanged = value.animationName != field.animationName ||
                value.animationPlayOnce != field.animationPlayOnce ||
                value.activeProp != field.activeProp
            val spriteTransformChanged = renderMode == RenderMode.SPRITE_2D && (
                abs(value.scale - field.scale) > 0.004f ||
                    abs(value.scaleX - field.scaleX) > 0.005f ||
                    abs(value.squashY - field.squashY) > 0.005f ||
                    abs(value.bodyOffsetY - field.bodyOffsetY) > 0.5f ||
                    abs(value.bodyOffsetX - field.bodyOffsetX) > 0.5f ||
                    abs(value.bodyRotation - field.bodyRotation) > 0.25f ||
                    abs(value.bodyRotationY - field.bodyRotationY) > 0.25f ||
                    abs(value.antennaGlow - field.antennaGlow) > 0.04f
                )
            field = value
            if (renderMode == RenderMode.MODEL_3D) {
                update3DModelState(force = false)
                if (animChanged) {
                    invalidate()
                }
            } else {
                if (animChanged || spriteTransformChanged) {
                    if (animChanged) {
                        spriteFrame = 0
                    }
                    syncLiveFrameLoop()
                    invalidate()
                }
            }
        }

    @Volatile
    var propsEnabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                postInvalidate()
            }
        }

    var zzzParticles = listOf<com.devenlucaz.doscom.animation.ZzzParticle>()
        set(value) {
            if (field.isEmpty() && value.isEmpty()) return
            field = value
            invalidate()
        }

    var antennaColor: Int = Color.WHITE
        set(value) {
            if (field == value) return
            field = value
            cachedFilterColor = Color.TRANSPARENT
            eyePaint.colorFilter = null
            if (renderMode == RenderMode.MODEL_3D && isPageLoaded) {
                applyColors()
            } else {
                invalidate()
            }
        }

    private val zzzTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8000E5FF")
        textSize = 40f
        textAlign = Paint.Align.CENTER
    }
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val propPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(65, 6, 12, 28)
    }
    private val visorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(6, 21, 50)
        style = Paint.Style.FILL
    }
    private val liveFacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val liveGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val srcRect = Rect()
    private val dstRect = RectF()
    private val propSrcRect = Rect()
    private val propDstRect = RectF()
    private val shadowRect = RectF()
    private val tmpRect = RectF()
    private val gazeDstRect = RectF()

    var webView: WebView? = null
        private set
    private var isPageLoaded = false
    private var isReleased = false

    private var lastScaleX = Float.NaN
    private var lastScaleY = Float.NaN
    private var lastRotationZ = Float.NaN
    private var lastRotationY = Float.NaN
    private var lastOffsetY = Float.NaN
    private var lastTimeScale = Float.NaN
    private var lastGlow = Float.NaN
    private var lastAnimName = ""
    private var lastPlayOnce = false

    private var cachedFilterColor: Int = Color.TRANSPARENT
    private var spriteFrame = 0
    private var lastSpriteRow = -1
    private val spriteHandler = Handler(Looper.getMainLooper())
    private var isAttached = false
    private var isLiveFrameLoopScheduled = false
    private var nextBlinkAtMs = SystemClock.uptimeMillis() + 2800L
    private var blinkStartMs = -1L

    private val liveFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            isLiveFrameLoopScheduled = false
            if (!shouldRunLiveFrameLoop()) return
            invalidate()
            scheduleNextLiveFrame()
        }
    }

    private val spriteTickRunnable = object : Runnable {
        override fun run() {
            if (isReleased || !isAttached || renderMode != RenderMode.SPRITE_2D) return
            val row = resolveSpriteRow(state.animationName, state.bodyRotationY)
            if (row != lastSpriteRow) {
                lastSpriteRow = row
                spriteFrame = 0
            } else if (state.animationPlayOnce) {
                if (spriteFrame < SPRITE_FRAMES - 1) {
                    spriteFrame++
                }
            } else {
                spriteFrame = (spriteFrame + 1) % SPRITE_FRAMES
            }
            invalidate()

            val speed = state.animationSpeed.coerceIn(0.25f, 3.0f)
            val intervalMs = when {
                row == 9 -> 150L // Gentle calm sleeping chest breathing across 12 frames
                row == 14 || row == 15 -> (55f / speed).toLong().coerceIn(28L, 120L)
                row == 18 || row == 19 -> (78f / speed).toLong().coerceIn(40L, 170L)
                row == 0 || row == 1 || row == 8 -> (90f / speed).toLong().coerceIn(45L, 220L)
                else -> (62f / speed).toLong().coerceIn(28L, 160L)
            }
            spriteHandler.postDelayed(this, intervalMs)
        }
    }

    init {
        setWillNotDraw(false)
        getPropSheet(context)
        applyRenderMode()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isAttached = true
        if (renderMode == RenderMode.SPRITE_2D) {
            getRowBitmaps(context, 0)
            startSpriteTicker()
            syncLiveFrameLoop()
        }
    }

    override fun onDetachedFromWindow() {
        isAttached = false
        stopSpriteTicker()
        stopLiveFrameLoop()
        super.onDetachedFromWindow()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true

    override fun dispatchDraw(canvas: Canvas) {
        if (renderMode == RenderMode.SPRITE_2D) {
            drawActiveProp(canvas, behindPass = true)
            drawSprite2D(canvas)
        }
        super.dispatchDraw(canvas)
        drawActiveProp(canvas, behindPass = false)
        drawZzzOverlay(canvas)
    }

    private fun resolvedEyeColor(): Int =
        if (antennaColor == Color.WHITE) Color.CYAN else antennaColor

    private fun resolvedEyeHex(): String =
        if (antennaColor == Color.WHITE) "#00FFFF" else String.format("#%06X", 0xFFFFFF and antennaColor)

    private fun applyRenderMode() {
        if (isReleased) return
        if (renderMode == RenderMode.MODEL_3D) {
            stopSpriteTicker()
            stopLiveFrameLoop()
            ensureWebView()
        } else {
            destroyWebView()
            getRowBitmaps(context, 0)
            if (isAttached) {
                startSpriteTicker()
                syncLiveFrameLoop()
            }
        }
        invalidate()
    }

    private fun shouldRunLiveFrameLoop(): Boolean {
        if (isReleased || !isAttached || renderMode != RenderMode.SPRITE_2D) return false
        val row = resolveSpriteRow(state.animationName, state.bodyRotationY)
        return row != 9
    }

    private fun scheduleNextLiveFrame() {
        if (!isLiveFrameLoopScheduled && shouldRunLiveFrameLoop()) {
            isLiveFrameLoopScheduled = true
            Choreographer.getInstance().postFrameCallback(liveFrameCallback)
        }
    }

    private fun syncLiveFrameLoop() {
        if (shouldRunLiveFrameLoop()) {
            scheduleNextLiveFrame()
        } else {
            stopLiveFrameLoop()
        }
    }

    private fun stopLiveFrameLoop() {
        if (isLiveFrameLoopScheduled) {
            isLiveFrameLoopScheduled = false
            Choreographer.getInstance().removeFrameCallback(liveFrameCallback)
        }
    }

    private fun startSpriteTicker() {
        spriteHandler.removeCallbacks(spriteTickRunnable)
        if (!isReleased && isAttached && renderMode == RenderMode.SPRITE_2D) {
            spriteHandler.post(spriteTickRunnable)
        }
    }

    private fun stopSpriteTicker() {
        spriteHandler.removeCallbacks(spriteTickRunnable)
    }

    private fun resolveSpriteRow(animName: String, yawDeg: Float): Int {
        return when {
            animName == "Idle_B" -> 1
            animName == "Climb_Ladder" -> if (yawDeg < 0f) 15 else 14
            animName == "Sneaking" || animName == "Crawling" -> if (yawDeg < 0f) 19 else 18
            animName == "Walking_Backwards" -> if (yawDeg < 0f) 2 else 3
            animName.startsWith("Walking") -> if (yawDeg < 0f) 3 else 2
            animName.startsWith("Running") -> if (yawDeg < 0f) 5 else 4
            animName == "Waving" || animName == "Interact" -> 6
            animName == "Cheering" || animName.startsWith("Ranged_Magic") -> 7
            animName.startsWith("Sit_Floor") || animName.startsWith("Sit_Chair") ||
                animName == "Crouching" || animName == "PickUp" -> 8
            animName == "Lie_StandUp" || animName == "Spawn_Ground" -> 0
            animName.startsWith("Lie_") || animName.contains("Floor") -> 9
            animName.startsWith("Jump_") || animName == "Spawn_Air" -> 10
            animName.startsWith("Dodge_") || animName.startsWith("Hit_") ||
                animName.startsWith("Death_") || animName == "Throw" -> 11
            animName.startsWith("Melee_") -> 16
            animName.startsWith("Fishing_") -> 17
            animName.startsWith("Work") || animName == "Pickaxing" || animName == "Hammering" ||
                animName == "Digging" || animName == "Chopping" || animName == "Sawing" ||
                animName == "Lockpicking" || animName == "Pickaxe" || animName == "Hammer" ||
                animName == "Dig" || animName == "Chop" || animName == "Saw" ||
                animName == "Lockpick" || animName == "Use_Item" || animName.startsWith("Holding_") -> 12
            animName == "Push_Ups" || animName == "Sit_Ups" -> 13
            else -> 0
        }
    }

    private fun drawSprite2D(canvas: Canvas) {
        val row = resolveSpriteRow(state.animationName, state.bodyRotationY)
        val rowBitmaps = getRowBitmaps(context, row) ?: return
        val frame = spriteFrame.coerceIn(0, SPRITE_FRAMES - 1)
        val col = frame % SPRITE_COLS
        val gridRow = frame / SPRITE_COLS
        srcRect.set(
            col * SPRITE_CELL,
            gridRow * SPRITE_CELL,
            (col + 1) * SPRITE_CELL,
            (gridRow + 1) * SPRITE_CELL
        )

        val scale = state.scale.coerceIn(0.25f, 1.05f)
        val sx = state.scaleX.coerceIn(0.65f, 1.35f)
        val sy = state.squashY.coerceIn(0.65f, 1.35f)
        val drawSize = minOf(width, height).toFloat() * scale
        val cx = width / 2f + state.bodyOffsetX
        val cy = height / 2f + state.bodyOffsetY
        val half = drawSize / 2f

        // Skip floor shadow when lying down, rotated >35° (ceiling cling), or wall-clinging
        if (abs(state.bodyRotation) <= 35f && row != 9 && row != 14 && row != 15) {
            val isAirborne = row == 10
            val shadowW = drawSize * (if (isAirborne) 0.16f else 0.24f * sx)
            val shadowH = drawSize * (if (isAirborne) 0.03f else 0.045f)
            val footY = cy + drawSize * 0.35f
            shadowPaint.alpha = if (isAirborne) 36 else 65
            shadowRect.set(cx - shadowW, footY - shadowH, cx + shadowW, footY + shadowH)
            canvas.drawOval(shadowRect, shadowPaint)
        }

        val drawW = drawSize * sx
        val drawH = drawSize * sy
        val footBottom = cy + half
        dstRect.set(cx - drawW / 2f, footBottom - drawH, cx + drawW / 2f, footBottom)
        canvas.save()
        if (abs(state.bodyRotation) > 0.25f) {
            canvas.rotate(state.bodyRotation, cx, cy)
        }
        canvas.drawBitmap(rowBitmaps.body, srcRect, dstRect, spritePaint)

        val nowMs = SystemClock.uptimeMillis()
        val anchor = getFrameAnchor(row, frame, rowBitmaps)
        if (anchor != null && anchor.hasChest) {
            drawChestGalaxyShimmer(canvas, anchor, dstRect, nowMs)
        }

        val targetColor = resolvedEyeColor()
        if (cachedFilterColor != targetColor) {
            cachedFilterColor = targetColor
            eyePaint.colorFilter = PorterDuffColorFilter(targetColor, PorterDuff.Mode.SRC_IN)
        }
        val glowAlpha = (state.antennaGlow.coerceIn(0.35f, 1.5f) * 210f).toInt().coerceIn(90, 255)

        if (anchor != null && anchor.hasFaceEyes && rowBitmaps.eyes != null) {
            drawLiveFaceExpression(canvas, rowBitmaps.eyes, anchor, dstRect, nowMs, targetColor, glowAlpha)
        } else {
            rowBitmaps.eyes?.let { eyes ->
                eyePaint.alpha = if (row == 9) (glowAlpha * 0.55f).toInt().coerceAtLeast(65) else glowAlpha
                canvas.drawBitmap(eyes, srcRect, dstRect, eyePaint)
            }
        }
        canvas.restore()
    }

    private fun drawChestGalaxyShimmer(
        canvas: Canvas,
        anchor: FrameFaceAnchor,
        rect: RectF,
        nowMs: Long
    ) {
        val cx = rect.left + anchor.chestX * rect.width()
        val cy = rect.top + anchor.chestY * rect.height()
        val r = min(rect.width(), rect.height()) * 0.052f
        if (r < 2f) return

        val glowMult = state.antennaGlow.coerceIn(0.45f, 1.45f)
        val angleDeg = ((nowMs % 14000L) / 14000f) * 360f
        val baseRad = (angleDeg.toDouble() * PI) / 180.0

        liveGlowPaint.color = Color.argb((36f * glowMult).toInt().coerceIn(18, 70), 95, 228, 255)
        canvas.drawCircle(cx, cy, r * 0.85f, liveGlowPaint)

        nebulaPaint.color = Color.argb((92f * glowMult).toInt().coerceIn(45, 130), 145, 245, 255)
        nebulaPaint.strokeWidth = max(1.0f, r * 0.15f)
        tmpRect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
        canvas.drawArc(tmpRect, angleDeg, 78f, false, nebulaPaint)
        canvas.drawArc(tmpRect, angleDeg + 180f, 78f, false, nebulaPaint)

        for (i in 0..2) {
            val a = baseRad * (1.15 + i * 0.12) + i * (2.0 * PI / 3.0)
            val dist = r * (0.55f + 0.28f * cos(nowMs * 0.0022 + i).toFloat())
            val twinkle = ((0.55f + 0.45f * sin(nowMs * 0.0045 + i * 2.1).toFloat()) * 175f * glowMult)
                .toInt()
                .coerceIn(45, 225)
            liveGlowPaint.color = Color.argb(twinkle, 220, 252, 255)
            canvas.drawCircle(
                cx + cos(a).toFloat() * dist,
                cy + sin(a).toFloat() * dist * 0.82f,
                max(0.9f, r * 0.13f),
                liveGlowPaint
            )
        }
    }

    private fun drawLiveFaceExpression(
        canvas: Canvas,
        eyesBitmap: Bitmap,
        anchor: FrameFaceAnchor,
        rect: RectF,
        nowMs: Long,
        eyeColor: Int,
        glowAlpha: Int
    ) {
        if (blinkStartMs < 0L && nowMs >= nextBlinkAtMs) {
            blinkStartMs = nowMs
        }
        var blinkAmount = 0f
        if (blinkStartMs >= 0L) {
            val elapsed = nowMs - blinkStartMs
            if (elapsed >= 170L) {
                blinkStartMs = -1L
                nextBlinkAtMs = nowMs + 2800L + (nowMs * 37L) % 2800L
            } else {
                blinkAmount = sin((elapsed / 170.0) * PI).toFloat().coerceIn(0f, 1f)
            }
        }

        val rw = rect.width()
        val rh = rect.height()
        val lx1 = rect.left + anchor.lMinX * rw
        val ly1 = rect.top + anchor.lMinY * rh
        val lx2 = rect.left + anchor.lMaxX * rw
        val ly2 = rect.top + anchor.lMaxY * rh
        val rx1 = rect.left + anchor.rMinX * rw
        val ry1 = rect.top + anchor.rMinY * rh
        val rx2 = rect.left + anchor.rMaxX * rw
        val ry2 = rect.top + anchor.rMaxY * rh
        val mx1 = rect.left + anchor.mMinX * rw
        val my1 = rect.top + anchor.mMinY * rh
        val mx2 = rect.left + anchor.mMaxX * rw
        val my2 = rect.top + anchor.mMaxY * rh

        val lW = lx2 - lx1
        val lH = ly2 - ly1
        val rW = rx2 - rx1
        val rH = ry2 - ry1

        val isHappy = state.animationName == "Cheering" ||
            state.animationName == "Waving" ||
            state.animationName == "Interact" ||
            state.antennaGlow >= 1.15f

        val gazeBias = (state.bodyRotationY.coerceIn(-25f, 25f) / 25f) * 0.5f
        val microLook = sin(nowMs * 0.0011).toFloat() * 0.5f
        val gazeDx = (gazeBias + microLook).coerceIn(-1f, 1f) * (lW * 0.10f)
        val gazeDy = (sin(nowMs * 0.00083).toFloat() * 0.5f) * (lH * 0.06f)

        fun maskEyeSockets(padFrac: Float) {
            visorFillPaint.alpha = 255
            val pL = lW * padFrac
            tmpRect.set(lx1 - pL, ly1 - pL, lx2 + pL, ly2 + pL)
            canvas.drawOval(tmpRect, visorFillPaint)
            val pR = rW * padFrac
            tmpRect.set(rx1 - pR, ry1 - pR, rx2 + pR, ry2 + pR)
            canvas.drawOval(tmpRect, visorFillPaint)
        }

        if (isHappy) {
            maskEyeSockets(0.16f)
            val mW = (mx2 - mx1).coerceAtLeast(4f)
            val mH = (my2 - my1).coerceAtLeast(3f)
            tmpRect.set(mx1 - mW * 0.15f, my1 - mH * 0.25f, mx2 + mW * 0.15f, my2 + mH * 0.25f)
            canvas.drawOval(tmpRect, visorFillPaint)

            liveFacePaint.color = eyeColor
            liveFacePaint.alpha = glowAlpha
            liveFacePaint.strokeWidth = max(1.8f, lH * 0.24f)
            tmpRect.set(lx1 + lW * 0.08f, ly1 + lH * 0.28f, lx2 - lW * 0.08f, ly2 + lH * 0.10f)
            canvas.drawArc(tmpRect, 195f, 150f, false, liveFacePaint)
            tmpRect.set(rx1 + rW * 0.08f, ry1 + rH * 0.28f, rx2 - rW * 0.08f, ry2 + rH * 0.10f)
            canvas.drawArc(tmpRect, 195f, 150f, false, liveFacePaint)

            liveFacePaint.strokeWidth = max(1.3f, mH * 0.45f)
            tmpRect.set(mx1 + mW * 0.08f, my1 - mH * 0.35f, mx2 - mW * 0.08f, my2 + mH * 0.35f)
            canvas.drawArc(tmpRect, 15f, 150f, false, liveFacePaint)
            return
        }

        if (blinkAmount > 0.14f) {
            maskEyeSockets(0.16f)
            liveFacePaint.color = eyeColor
            liveFacePaint.alpha = glowAlpha
            liveGlowPaint.color = eyeColor
            liveGlowPaint.alpha = glowAlpha

            fun drawBlinkEye(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, h: Float) {
                if (blinkAmount > 0.62f) {
                    liveFacePaint.strokeWidth = max(1.6f, h * 0.20f)
                    tmpRect.set(x1 + w * 0.08f, y1 + h * 0.10f, x2 - w * 0.08f, y2 - h * 0.14f)
                    canvas.drawArc(tmpRect, 15f, 150f, false, liveFacePaint)
                } else {
                    val squash = (1f - blinkAmount * 0.84f).coerceAtLeast(0.16f)
                    val cy = (y1 + y2) * 0.5f
                    val halfH = h * 0.5f * squash
                    tmpRect.set(x1 + gazeDx * 0.5f, cy - halfH, x2 + gazeDx * 0.5f, cy + halfH)
                    canvas.drawOval(tmpRect, liveGlowPaint)
                }
            }
            drawBlinkEye(lx1, ly1, lx2, ly2, lW, lH)
            drawBlinkEye(rx1, ry1, rx2, ry2, rW, rH)

            val mW = (mx2 - mx1).coerceAtLeast(4f)
            val mCy = (my1 + my2) * 0.5f
            liveFacePaint.strokeWidth = max(1.3f, (my2 - my1).coerceAtLeast(2f) * 0.55f)
            canvas.drawLine(mx1 + mW * 0.08f, mCy, mx2 - mW * 0.08f, mCy, liveFacePaint)
            return
        }

        if (abs(gazeDx) > 0.45f || abs(gazeDy) > 0.45f) {
            maskEyeSockets(0.06f)
        }
        eyePaint.alpha = glowAlpha
        gazeDstRect.set(rect.left + gazeDx, rect.top + gazeDy, rect.right + gazeDx, rect.bottom + gazeDy)
        canvas.drawBitmap(eyesBitmap, srcRect, gazeDstRect, eyePaint)

        liveGlowPaint.color = Color.argb((glowAlpha * 0.68f).toInt().coerceIn(75, 200), 235, 255, 255)
        val dotR = max(1.0f, lW * 0.13f)
        canvas.drawCircle(
            (lx1 + lx2) * 0.5f - lW * 0.16f + gazeDx * 1.15f,
            (ly1 + ly2) * 0.5f - lH * 0.18f + gazeDy * 1.15f,
            dotR,
            liveGlowPaint
        )
        canvas.drawCircle(
            (rx1 + rx2) * 0.5f - rW * 0.16f + gazeDx * 1.15f,
            (ry1 + ry2) * 0.5f - rH * 0.18f + gazeDy * 1.15f,
            dotR,
            liveGlowPaint
        )
    }

    private fun drawActiveProp(canvas: Canvas, behindPass: Boolean) {
        if (!propsEnabled) return
        val prop = state.activeProp
        if (prop == PropType.NONE || prop.atlasIndex < 0) return
        val placement = PropGripTable.resolve(prop, state.animationName, state.bodyRotationY) ?: return
        if (placement.drawBehindBody2D != behindPass && renderMode == RenderMode.SPRITE_2D) return
        if (renderMode == RenderMode.MODEL_3D && behindPass) return

        val propSheet = getPropSheet(context) ?: return

        val idx = prop.atlasIndex
        val col = idx % PROP_COLS
        val row = idx / PROP_COLS
        propSrcRect.set(
            col * PROP_CELL,
            row * PROP_CELL,
            (col + 1) * PROP_CELL,
            (row + 1) * PROP_CELL
        )

        val density = resources.displayMetrics.density
        val scale = state.scale.coerceIn(0.25f, 1.05f)
        val sx = state.scaleX.coerceIn(0.65f, 1.35f)
        val sy = state.squashY.coerceIn(0.65f, 1.35f)
        val dim = minOf(width, height).toFloat()
        val drawSize = dim * scale
        val drawW = drawSize * sx
        val drawH = drawSize * sy
        val cx = width / 2f + state.bodyOffsetX
        val cy = height / 2f + state.bodyOffsetY
        val squashCy = (cy + drawSize * 0.5f) - drawH * 0.5f
        val propSize = drawSize * placement.scaleMult * ((sx + sy) * 0.5f)
        val bobY = (sin(SystemClock.uptimeMillis() / 220.0) * 2.0 * density * placement.bobScale).toFloat()

        val px = cx + placement.offsetX * drawW
        val py = squashCy + placement.offsetY * drawH + bobY
        val half = propSize / 2f

        canvas.save()
        if (abs(state.bodyRotation) > 0.25f) {
            canvas.rotate(state.bodyRotation, cx, cy)
        }
        if (abs(placement.rotationDeg) > 0.25f) {
            canvas.rotate(placement.rotationDeg, px, py)
        }
        if (placement.flipHoriz) {
            canvas.scale(-1f, 1f, px, py)
        }
        propDstRect.set(px - half, py - half, px + half, py + half)
        canvas.drawBitmap(propSheet, propSrcRect, propDstRect, propPaint)
        canvas.restore()
    }

    private fun drawChestGalaxyShimmer(
        canvas: Canvas,
        anchor: FrameFaceAnchor,
        rect: RectF,
        nowMs: Long
    ) {
        val cx = rect.left + anchor.chestX * rect.width()
        val cy = rect.top + anchor.chestY * rect.height()
        val r = min(rect.width(), rect.height()) * 0.052f
        if (r < 2f) return

        val glowMult = state.antennaGlow.coerceIn(0.45f, 1.45f)
        val angleDeg = ((nowMs % 14000L) / 14000f) * 360f
        val baseRad = (angleDeg.toDouble() * PI) / 180.0

        liveGlowPaint.color = Color.argb((36f * glowMult).toInt().coerceIn(18, 70), 95, 228, 255)
        canvas.drawCircle(cx, cy, r * 0.85f, liveGlowPaint)

        nebulaPaint.color = Color.argb((92f * glowMult).toInt().coerceIn(45, 130), 145, 245, 255)
        nebulaPaint.strokeWidth = max(1.0f, r * 0.15f)
        tmpRect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
        canvas.drawArc(tmpRect, angleDeg, 78f, false, nebulaPaint)
        canvas.drawArc(tmpRect, angleDeg + 180f, 78f, false, nebulaPaint)

        for (i in 0..2) {
            val a = baseRad * (1.15 + i * 0.12) + i * (2.0 * PI / 3.0)
            val dist = r * (0.55f + 0.28f * cos(nowMs * 0.0022 + i).toFloat())
            val twinkle = ((0.55f + 0.45f * sin(nowMs * 0.0045 + i * 2.1).toFloat()) * 175f * glowMult)
                .toInt()
                .coerceIn(45, 225)
            liveGlowPaint.color = Color.argb(twinkle, 220, 252, 255)
            canvas.drawCircle(
                cx + cos(a).toFloat() * dist,
                cy + sin(a).toFloat() * dist * 0.82f,
                max(0.9f, r * 0.13f),
                liveGlowPaint
            )
        }
    }

    private fun drawLiveFaceExpression(
        canvas: Canvas,
        eyesBitmap: Bitmap,
        anchor: FrameFaceAnchor,
        rect: RectF,
        nowMs: Long,
        eyeColor: Int,
        glowAlpha: Int
    ) {
        if (blinkStartMs < 0L && nowMs >= nextBlinkAtMs) {
            blinkStartMs = nowMs
        }
        var blinkAmount = 0f
        if (blinkStartMs >= 0L) {
            val elapsed = nowMs - blinkStartMs
            if (elapsed >= 170L) {
                blinkStartMs = -1L
                nextBlinkAtMs = nowMs + 2800L + (nowMs * 37L) % 2800L
            } else {
                blinkAmount = sin((elapsed / 170.0) * PI).toFloat().coerceIn(0f, 1f)
            }
        }

        val rw = rect.width()
        val rh = rect.height()
        val lx1 = rect.left + anchor.lMinX * rw
        val ly1 = rect.top + anchor.lMinY * rh
        val lx2 = rect.left + anchor.lMaxX * rw
        val ly2 = rect.top + anchor.lMaxY * rh
        val rx1 = rect.left + anchor.rMinX * rw
        val ry1 = rect.top + anchor.rMinY * rh
        val rx2 = rect.left + anchor.rMaxX * rw
        val ry2 = rect.top + anchor.rMaxY * rh
        val mx1 = rect.left + anchor.mMinX * rw
        val my1 = rect.top + anchor.mMinY * rh
        val mx2 = rect.left + anchor.mMaxX * rw
        val my2 = rect.top + anchor.mMaxY * rh

        val lW = lx2 - lx1
        val lH = ly2 - ly1
        val rW = rx2 - rx1
        val rH = ry2 - ry1

        val isHappy = state.animationName == "Cheering" ||
            state.animationName == "Waving" ||
            state.animationName == "Interact" ||
            state.antennaGlow >= 1.15f

        val gazeBias = (state.bodyRotationY.coerceIn(-25f, 25f) / 25f) * 0.5f
        val microLook = sin(nowMs * 0.0011).toFloat() * 0.5f
        val gazeDx = (gazeBias + microLook).coerceIn(-1f, 1f) * (lW * 0.10f)
        val gazeDy = (sin(nowMs * 0.00083).toFloat() * 0.5f) * (lH * 0.06f)

        fun maskEyeSockets(padFrac: Float) {
            visorFillPaint.alpha = 255
            val pL = lW * padFrac
            tmpRect.set(lx1 - pL, ly1 - pL, lx2 + pL, ly2 + pL)
            canvas.drawOval(tmpRect, visorFillPaint)
            val pR = rW * padFrac
            tmpRect.set(rx1 - pR, ry1 - pR, rx2 + pR, ry2 + pR)
            canvas.drawOval(tmpRect, visorFillPaint)
        }

        if (isHappy) {
            maskEyeSockets(0.16f)
            val mW = (mx2 - mx1).coerceAtLeast(4f)
            val mH = (my2 - my1).coerceAtLeast(3f)
            tmpRect.set(mx1 - mW * 0.15f, my1 - mH * 0.25f, mx2 + mW * 0.15f, my2 + mH * 0.25f)
            canvas.drawOval(tmpRect, visorFillPaint)

            liveFacePaint.color = eyeColor
            liveFacePaint.alpha = glowAlpha
            liveFacePaint.strokeWidth = max(1.8f, lH * 0.24f)
            tmpRect.set(lx1 + lW * 0.08f, ly1 + lH * 0.28f, lx2 - lW * 0.08f, ly2 + lH * 0.10f)
            canvas.drawArc(tmpRect, 195f, 150f, false, liveFacePaint)
            tmpRect.set(rx1 + rW * 0.08f, ry1 + rH * 0.28f, rx2 - rW * 0.08f, ry2 + rH * 0.10f)
            canvas.drawArc(tmpRect, 195f, 150f, false, liveFacePaint)

            liveFacePaint.strokeWidth = max(1.3f, mH * 0.45f)
            tmpRect.set(mx1 + mW * 0.08f, my1 - mH * 0.35f, mx2 - mW * 0.08f, my2 + mH * 0.35f)
            canvas.drawArc(tmpRect, 15f, 150f, false, liveFacePaint)
            return
        }

        if (blinkAmount > 0.14f) {
            maskEyeSockets(0.16f)
            liveFacePaint.color = eyeColor
            liveFacePaint.alpha = glowAlpha
            liveGlowPaint.color = eyeColor
            liveGlowPaint.alpha = glowAlpha

            fun drawBlinkEye(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, h: Float) {
                if (blinkAmount > 0.62f) {
                    liveFacePaint.strokeWidth = max(1.6f, h * 0.20f)
                    tmpRect.set(x1 + w * 0.08f, y1 + h * 0.10f, x2 - w * 0.08f, y2 - h * 0.14f)
                    canvas.drawArc(tmpRect, 15f, 150f, false, liveFacePaint)
                } else {
                    val squash = (1f - blinkAmount * 0.84f).coerceAtLeast(0.16f)
                    val cy = (y1 + y2) * 0.5f
                    val halfH = h * 0.5f * squash
                    tmpRect.set(x1 + gazeDx * 0.5f, cy - halfH, x2 + gazeDx * 0.5f, cy + halfH)
                    canvas.drawOval(tmpRect, liveGlowPaint)
                }
            }
            drawBlinkEye(lx1, ly1, lx2, ly2, lW, lH)
            drawBlinkEye(rx1, ry1, rx2, ry2, rW, rH)

            val mW = (mx2 - mx1).coerceAtLeast(4f)
            val mCy = (my1 + my2) * 0.5f
            liveFacePaint.strokeWidth = max(1.3f, (my2 - my1).coerceAtLeast(2f) * 0.55f)
            canvas.drawLine(mx1 + mW * 0.08f, mCy, mx2 - mW * 0.08f, mCy, liveFacePaint)
            return
        }

        if (abs(gazeDx) > 0.45f || abs(gazeDy) > 0.45f) {
            maskEyeSockets(0.06f)
        }
        eyePaint.alpha = glowAlpha
        gazeDstRect.set(rect.left + gazeDx, rect.top + gazeDy, rect.right + gazeDx, rect.bottom + gazeDy)
        canvas.drawBitmap(eyesBitmap, srcRect, gazeDstRect, eyePaint)

        liveGlowPaint.color = Color.argb((glowAlpha * 0.68f).toInt().coerceIn(75, 200), 235, 255, 255)
        val dotR = max(1.0f, lW * 0.13f)
        canvas.drawCircle(
            (lx1 + lx2) * 0.5f - lW * 0.16f + gazeDx * 1.15f,
            (ly1 + ly2) * 0.5f - lH * 0.18f + gazeDy * 1.15f,
            dotR,
            liveGlowPaint
        )
        canvas.drawCircle(
            (rx1 + rx2) * 0.5f - rW * 0.16f + gazeDx * 1.15f,
            (ry1 + ry2) * 0.5f - rH * 0.18f + gazeDy * 1.15f,
            dotR,
            liveGlowPaint
        )
    }

    private fun drawZzzOverlay(canvas: Canvas) {
        if (zzzParticles.isEmpty()) return
        val cx = width / 2f
        val headOffsetY = height * (0.5f - 0.34f * state.scale.coerceIn(0.4f, 1.05f))
        val baseY = (headOffsetY - 8f * resources.displayMetrics.density).coerceAtLeast(16f)
        zzzParticles.forEachIndexed { idx, p ->
            zzzTextPaint.alpha = p.alpha.coerceIn(0, 255)
            val driftX = (idx - 1) * 12f * resources.displayMetrics.density
            canvas.drawText("Z", cx + p.x + driftX, baseY + p.y, zzzTextPaint)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebView() {
        if (webView != null || isReleased) return
        val wv = WebView(context)
        wv.setBackgroundColor(Color.TRANSPARENT)
        wv.setLayerType(LAYER_TYPE_HARDWARE, null)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = true
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = true
        }

        wv.webChromeClient = object : WebChromeClient() {}

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                val urlStr = request.url.toString()
                if (urlStr.startsWith("https://appassets.local/")) {
                    val filename = urlStr.removePrefix("https://appassets.local/")
                    val mime = when {
                        filename.endsWith(".html") -> "text/html"
                        filename.endsWith(".js") -> "application/javascript"
                        filename.endsWith(".json") -> "application/json"
                        filename.endsWith(".glb") -> "model/gltf-binary"
                        else -> "application/octet-stream"
                    }
                    return try {
                        val stream = context.assets.open(filename)
                        WebResourceResponse(mime, "UTF-8", stream).apply {
                            responseHeaders = mapOf("Access-Control-Allow-Origin" to "*")
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (isReleased || view != webView) return
                isPageLoaded = true
                applyColors()
                update3DModelState(force = true)
            }
        }

        isPageLoaded = false
        resetLast3DState()
        webView = wv
        addView(wv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        wv.loadUrl("https://appassets.local/companion.html")
    }

    private fun destroyWebView() {
        val wv = webView ?: return
        isPageLoaded = false
        resetLast3DState()
        removeView(wv)
        wv.stopLoading()
        wv.destroy()
        webView = null
    }

    private fun resetLast3DState() {
        lastScaleX = Float.NaN
        lastScaleY = Float.NaN
        lastRotationZ = Float.NaN
        lastRotationY = Float.NaN
        lastOffsetY = Float.NaN
        lastTimeScale = Float.NaN
        lastGlow = Float.NaN
        lastAnimName = ""
        lastPlayOnce = false
    }

    private fun applyColors() {
        val wv = webView ?: return
        if (isReleased || !isPageLoaded) return
        val bodyColor = "#0A0E1A"
        val eyeColor = resolvedEyeHex()
        wv.evaluateJavascript("window.applyColors('$bodyColor', '$eyeColor');", null)
    }

    private fun update3DModelState(force: Boolean) {
        val wv = webView ?: return
        if (isReleased || !isPageLoaded || renderMode != RenderMode.MODEL_3D) return

        val uniformScale = state.scale.coerceIn(0.25f, 1.05f)
        val scaleX = uniformScale * state.scaleX.coerceIn(0.65f, 1.35f)
        val scaleY = uniformScale * state.squashY.coerceIn(0.65f, 1.35f)
        val rotationZ = state.bodyRotation
        val rotationY = state.bodyRotationY
        val offsetY = state.bodyOffsetY
        val timeScale = state.animationSpeed.coerceIn(0.25f, 3.0f)
        val glow = state.antennaGlow.coerceIn(0.15f, 2.5f)
        val animationName = if (state.animationName == "Climb_Ladder") "Interact" else state.animationName
        val playOnce = state.animationPlayOnce

        val transformChanged = force ||
            lastScaleX.isNaN() ||
            abs(scaleX - lastScaleX) > 0.004f ||
            abs(scaleY - lastScaleY) > 0.004f ||
            abs(rotationZ - lastRotationZ) > 0.25f ||
            abs(rotationY - lastRotationY) > 0.25f ||
            abs(offsetY - lastOffsetY) > 0.5f ||
            abs(timeScale - lastTimeScale) > 0.02f ||
            abs(glow - lastGlow) > 0.04f

        val animChanged = force || animationName != lastAnimName || playOnce != lastPlayOnce

        if (!transformChanged && !animChanged) return

        val jsBuilder = StringBuilder()
        if (transformChanged) {
            lastScaleX = scaleX
            lastScaleY = scaleY
            lastRotationZ = rotationZ
            lastRotationY = rotationY
            lastOffsetY = offsetY
            lastTimeScale = timeScale
            lastGlow = glow
            jsBuilder.append("window.updateTransforms($scaleX, $scaleY, $rotationZ, $rotationY, $offsetY, $timeScale, $glow);")
        }

        if (animChanged) {
            lastAnimName = animationName
            lastPlayOnce = playOnce
            val safeAnim = animationName.replace("'", "")
            if (playOnce) {
                jsBuilder.append(" window.playOnce('$safeAnim');")
            } else {
                jsBuilder.append(" window.updateAnimation('$safeAnim');")
            }
        }

        wv.evaluateJavascript(jsBuilder.toString(), null)
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopSpriteTicker()
        stopLiveFrameLoop()
        destroyWebView()
    }
}