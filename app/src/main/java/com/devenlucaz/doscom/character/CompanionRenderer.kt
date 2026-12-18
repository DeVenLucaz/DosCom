package com.devenlucaz.doscom.character

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlin.math.abs

class CompanionRenderer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var state = AnimationState()
        set(value) {
            field = value
            update3DModelState(force = false)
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
            if (isPageLoaded) {
                applyColors()
            }
        }

    private val zzzTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8000E5FF")
        textSize = 40f
        textAlign = Paint.Align.CENTER
    }

    val webView: WebView = WebView(context)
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

    init {
        setWillNotDraw(false)
        setupWebView()
        addView(webView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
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
    private fun setupWebView() {
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.setLayerType(LAYER_TYPE_HARDWARE, null)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = true
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = true
        }

        webView.webChromeClient = object : WebChromeClient() {}

        webView.webViewClient = object : WebViewClient() {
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
                if (isReleased) return
                isPageLoaded = true
                applyColors()
                update3DModelState(force = true)
            }
        }

        webView.loadUrl("https://appassets.local/companion.html")
    }

    private fun applyColors() {
        if (isReleased || !isPageLoaded) return
        val bodyColor = "#0A0E1A"
        val eyeColor = if (antennaColor == Color.WHITE) {
            "#00FFFF"
        } else {
            String.format("#%06X", 0xFFFFFF and antennaColor)
        }
        webView.evaluateJavascript("window.applyColors('$bodyColor', '$eyeColor');", null)
    }

    private fun update3DModelState(force: Boolean) {
        if (isReleased || !isPageLoaded) return

        // Uniform 1:1 proportions calibrated to DosCom.glb bounds (no 2D scaleX squash or 1.5x clip overflow)
        val uniformScale = state.scale.coerceIn(0.25f, 1.05f)
        val scaleX = uniformScale
        val scaleY = uniformScale
        val rotationZ = state.bodyRotation
        val rotationY = state.bodyRotationY
        val offsetY = state.bodyOffsetY
        val timeScale = state.animationSpeed.coerceIn(0.25f, 3.0f)
        val glow = state.antennaGlow.coerceIn(0.15f, 2.5f)
        val animationName = state.animationName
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

        webView.evaluateJavascript(jsBuilder.toString(), null)
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        isPageLoaded = false
        removeView(webView)
        webView.stopLoading()
        webView.destroy()
    }
}
