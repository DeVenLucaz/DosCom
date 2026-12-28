package com.devenlucaz.doscom.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import com.devenlucaz.doscom.animation.ShimejiPhysics
import com.devenlucaz.doscom.brain.BrainInput
import com.devenlucaz.doscom.utils.ScreenMetrics
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Encapsulates all overlay gesture interactions extracted from CompanionOverlayService:
 * single/double/triple tap debounce, long press, pinch-to-scale, tactile headpat rubs,
 * drag clamping, and VelocityTracker release handoff for Shimeji physics.
 */
class TouchCoordinator(
    private val context: Context,
    private val layoutParams: WindowManager.LayoutParams,
    private val getScale: () -> Float,
    private val setScale: (Float) -> Unit,
    private val persistScale: (Float) -> Unit,
    private val getOverlayWidthPx: () -> Int,
    private val getOverlayHeightPx: () -> Int,
    private val getHorizontalEdgeOffsetPx: (viewW: Int) -> Int,
    private val getBottomVisualPadPx: (viewH: Int) -> Int,
    private val onUpdateLayout: () -> Unit,
    private val onClampBounds: () -> Unit,
    private val onPointerDownReset: () -> Unit,
    private val onDragStart: () -> Unit,
    private val onDragRelease: (vx: Float, vy: Float) -> Unit,
    private val onHeadpat: () -> Unit,
    private val onSingleTap: () -> Unit,
    private val onDoubleTap: () -> Unit,
    private val onTripleTap: () -> Unit,
    private val onLongPress: () -> Unit,
    private val handler: Handler = Handler(Looper.getMainLooper())
) : View.OnTouchListener {

    private val density = context.resources.displayMetrics.density
    private var velocityTracker: VelocityTracker? = null

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    var isDragging = false
        private set
    private var isPinching = false
    private var wasMultiTouch = false
    private var longPressTriggered = false
    private var initialPinchDist = 0f
    private var initialScaleForPinch = 1f
    private var lastDragX = 0f
    private var lastDragY = 0f
    private var lastDragTimeMs = 0L
    private var headpatAccumPx = 0f
    private var headpatTriggeredThisTouch = false
    private var lastPatX = 0f
    private var lastPatY = 0f
    private var tapCount = 0
    private var tapActionRunnable: Runnable? = null

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) {
            if (isDragging || isPinching || wasMultiTouch || headpatTriggeredThisTouch) return
            longPressTriggered = true
            tapActionRunnable?.let { handler.removeCallbacks(it) }
            tapCount = 0
            onLongPress()
        }
    })

    override fun onTouch(view: View?, event: MotionEvent?): Boolean {
        if (view == null || event == null) return false
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                wasMultiTouch = true
                tapActionRunnable?.let { handler.removeCallbacks(it) }
                tapCount = 0
                if (event.pointerCount == 2) {
                    isPinching = true
                    isDragging = false
                    val dx = event.getX(1) - event.getX(0)
                    val dy = event.getY(1) - event.getY(0)
                    initialPinchDist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    initialScaleForPinch = getScale()
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount <= 2 && isPinching) {
                    isPinching = false
                    onClampBounds()
                    persistScale(getScale())
                }
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                onPointerDownReset()
                initialX = layoutParams.x
                initialY = layoutParams.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                lastDragX = event.rawX
                lastDragY = event.rawY
                lastPatX = event.rawX
                lastPatY = event.rawY
                headpatAccumPx = 0f
                headpatTriggeredThisTouch = false
                lastDragTimeMs = System.currentTimeMillis()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                isDragging = false
                wasMultiTouch = false
                longPressTriggered = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                if (isPinching && event.pointerCount >= 2) {
                    val dx = event.getX(1) - event.getX(0)
                    val dy = event.getY(1) - event.getY(0)
                    val currentDist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (initialPinchDist > 10f) {
                        val newScale = max(0.45f, min(initialScaleForPinch * (currentDist / initialPinchDist), 1.00f))
                        setScale(newScale)
                    }
                    return true
                }
                if (isPinching || wasMultiTouch) return true

                val deltaX = (event.rawX - initialTouchX).toInt()
                val deltaY = (event.rawY - initialTouchY).toInt()

                if (!isDragging && !longPressTriggered && view.height > 0 && event.y < view.height * 0.45f) {
                    val stepPat = hypot((event.rawX - lastPatX).toDouble(), (event.rawY - lastPatY).toDouble()).toFloat()
                    lastPatX = event.rawX
                    lastPatY = event.rawY
                    if (abs(deltaX) <= (38 * density) && abs(deltaY) <= (38 * density)) {
                        headpatAccumPx += stepPat
                        if (headpatAccumPx >= 36f * density && !headpatTriggeredThisTouch) {
                            headpatTriggeredThisTouch = true
                            tapActionRunnable?.let { handler.removeCallbacks(it) }
                            tapCount = 0
                            onHeadpat()
                        }
                        if (headpatTriggeredThisTouch) return true
                    }
                }

                val touchSlopPx = (8f * density).toInt().coerceAtLeast(12)
                if (!headpatTriggeredThisTouch && (abs(deltaX) > touchSlopPx || abs(deltaY) > touchSlopPx)) {
                    if (!isDragging) {
                        isDragging = true
                        tapActionRunnable?.let { handler.removeCallbacks(it) }
                        tapCount = 0
                        onDragStart()
                    }
                }

                if (isDragging) {
                    val now = System.currentTimeMillis()
                    val dtSec = ((now - lastDragTimeMs).coerceAtLeast(1L)) / 1000f
                    val stepDist = hypot((event.rawX - lastDragX).toDouble(), (event.rawY - lastDragY).toDouble()).toFloat()
                    BrainInput.recordDragVelocity(stepDist / dtSec)
                    lastDragX = event.rawX
                    lastDragY = event.rawY
                    lastDragTimeMs = now

                    val curScreenWidth = ScreenMetrics.getScreenWidth(context)
                    val curScreenHeight = ScreenMetrics.getScreenHeight(context)
                    val statusBarHeight = ScreenMetrics.getStatusBarHeight(context)
                    val bottomInset = ScreenMetrics.getBottomSystemInset(context)
                    val overlayW = getOverlayWidthPx().coerceAtLeast(1)
                    val overlayH = getOverlayHeightPx().coerceAtLeast(1)
                    val edgeOffset = getHorizontalEdgeOffsetPx(overlayW)
                    val bottomPad = getBottomVisualPadPx(overlayH)

                    layoutParams.x = max(-edgeOffset, min(initialX + deltaX, curScreenWidth - overlayW + edgeOffset))
                    layoutParams.y = max(-bottomPad, min(initialY + deltaY, curScreenHeight - overlayH - statusBarHeight - bottomInset + bottomPad))
                    onUpdateLayout()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                isPinching = false
                var releaseVx = 0f
                var releaseVy = 0f
                velocityTracker?.let { vt ->
                    vt.addMovement(event)
                    val maxSpeed = 2800f * density
                    vt.computeCurrentVelocity(1000, maxSpeed)
                    releaseVx = ShimejiPhysics.clampVelocity(vt.xVelocity, maxSpeed)
                    releaseVy = ShimejiPhysics.clampVelocity(vt.yVelocity, maxSpeed)
                    vt.recycle()
                }
                velocityTracker = null

                if (isDragging) {
                    onDragRelease(releaseVx, releaseVy)
                } else if (!wasMultiTouch && !longPressTriggered && !headpatTriggeredThisTouch) {
                    tapCount++
                    tapActionRunnable?.let { handler.removeCallbacks(it) }
                    if (tapCount >= 3) {
                        tapCount = 0
                        onTripleTap()
                    } else {
                        val scheduled = Runnable {
                            val count = tapCount
                            tapCount = 0
                            if (count == 2) onDoubleTap() else if (count == 1) onSingleTap()
                        }
                        tapActionRunnable = scheduled
                        handler.postDelayed(scheduled, 280L)
                    }
                }
                resetTouchFlags()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPinching = false
                velocityTracker?.recycle()
                velocityTracker = null
                if (isDragging) onDragRelease(0f, 0f)
                resetTouchFlags()
                tapCount = 0
                tapActionRunnable?.let { handler.removeCallbacks(it) }
                return true
            }
            else -> return false
        }
    }

    private fun resetTouchFlags() {
        isDragging = false
        wasMultiTouch = false
        longPressTriggered = false
        headpatTriggeredThisTouch = false
        headpatAccumPx = 0f
    }

    fun release() {
        tapActionRunnable?.let { handler.removeCallbacks(it) }
        tapActionRunnable = null
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
