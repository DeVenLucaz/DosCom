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
import android.view.MotionEvent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.util.Locale
import kotlin.math.abs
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

    private val srcRect = Rect()
    private val dstRect = RectF()
    private val propSrcRect = Rect()
    private val propDstRect = RectF()
    private val shadowRect = RectF()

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
        }
    }

    override fun onDetachedFromWindow() {
        isAttached = false
        stopSpriteTicker()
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
            ensureWebView()
        } else {
            destroyWebView()
            getRowBitmaps(context, 0)
            if (isAttached) {
                startSpriteTicker()
            }
        }
        invalidate()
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
            animName == "Sneaking" -> if (yawDeg < 0f) 19 else 18
            animName.startsWith("Walking") -> if (yawDeg < 0f) 3 else 2
            animName.startsWith("Running") -> if (yawDeg < 0f) 5 else 4
            animName == "Waving" || animName == "Interact" -> 6
            animName == "Cheering" || animName.startsWith("Ranged_Magic") -> 7
            animName.startsWith("Sit_Floor") || animName.startsWith("Sit_Chair") ||
                animName == "Crouching" || animName == "PickUp" -> 8
            animName == "Lie_StandUp" -> 0
            animName.startsWith("Lie_") || animName.contains("Floor") -> 9
            animName.startsWith("Jump_") -> 10
            animName.startsWith("Dodge_") || animName.startsWith("Hit_") || animName.startsWith("Death_") || animName == "Throw" -> 11
            animName.startsWith("Melee_") -> 16
            animName.startsWith("Fishing_") -> 17
            animName.startsWith("Work") || animName == "Pickaxing" || animName == "Hammering" ||
                animName == "Digging" || animName.startsWith("Holding_") -> 12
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

        rowBitmaps.eyes?.let { eyes ->
            val targetColor = resolvedEyeColor()
            if (cachedFilterColor != targetColor) {
                cachedFilterColor = targetColor
                eyePaint.colorFilter = PorterDuffColorFilter(targetColor, PorterDuff.Mode.SRC_IN)
            }
            val glowAlpha = (state.antennaGlow.coerceIn(0.35f, 1.5f) * 210f).toInt().coerceIn(90, 255)
            eyePaint.alpha = glowAlpha
            canvas.drawBitmap(eyes, srcRect, dstRect, eyePaint)
        }
        canvas.restore()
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
        destroyWebView()
    }
}