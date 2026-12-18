package com.devenlucaz.doscom.animation

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.random.Random

data class WanderBounds(
    val minX: Int,
    val maxX: Int,
    val floorY: Int
)

class WanderEngine(
    private val density: Float,
    private val getX: () -> Int,
    private val getY: () -> Int,
    private val setPos: (Int, Int) -> Unit,
    private val getBounds: () -> WanderBounds,
    private val setAnimation: (String) -> Unit,
    private val setRotationY: (Float) -> Unit,
    private val getScale: () -> Float = { 0.725f },
    var onWanderFinished: (() -> Unit)? = null
) : Choreographer.FrameCallback {

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var isWandering = false
    private var targetX = -1
    private var targetY = -1
    private var posX = 0f
    private var posY = 0f
    private var lastFrameNanos = 0L
    // Calibrated in dp/sec to match DosCom.glb stride durations (Sneaking 2.13s, Walking_A 1.07s, Running_A 0.80s)
    private var baseSpeedDpPerSec = 55f
    var animSpeedMultiplier: Float = 1f
    var isSilentMode: Boolean = false
    private var oneShotArrivalCallback: (() -> Unit)? = null

    private val wanderRunnable = Runnable {
        if (isRunning) {
            pickDestination()
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        scheduleWander()
    }

    fun stop() {
        isRunning = false
        cancelWander()
    }

    fun cancelWander() {
        isWandering = false
        targetX = -1
        targetY = -1
        lastFrameNanos = 0L
        oneShotArrivalCallback = null
        handler.removeCallbacks(wanderRunnable)
        Choreographer.getInstance().removeFrameCallback(this)
        setRotationY(0f)
    }

    fun walkTo(
        destX: Int,
        destY: Int? = null,
        animName: String = if (isSilentMode) "Sneaking" else "Walking_A",
        speedDp: Float = if (isSilentMode) 32f else 60f,
        onArrived: (() -> Unit)? = null
    ) {
        if (!isRunning) {
            onArrived?.invoke()
            return
        }
        val bounds = getBounds()
        val safeMaxX = max(bounds.minX + 1, bounds.maxX)
        targetX = destX.coerceIn(bounds.minX, safeMaxX)
        targetY = destY?.coerceIn(0, bounds.floorY) ?: bounds.floorY
        posX = getX().toFloat()
        posY = getY().toFloat()
        lastFrameNanos = 0L
        baseSpeedDpPerSec = speedDp
        oneShotArrivalCallback = onArrived
        handler.removeCallbacks(wanderRunnable)
        setAnimation(animName)
        isWandering = true
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun scheduleWander() {
        if (!isRunning) return
        handler.removeCallbacks(wanderRunnable)
        handler.postDelayed(wanderRunnable, Random.nextLong(30000L, 90000L))
    }

    private fun pickDestination() {
        val bounds = getBounds()
        val safeMaxX = max(bounds.minX + 1, bounds.maxX)
        targetX = Random.nextInt(bounds.minX, safeMaxX)
        targetY = bounds.floorY
        posX = getX().toFloat()
        posY = getY().toFloat()
        lastFrameNanos = 0L

        val anim: String
        if (isSilentMode) {
            baseSpeedDpPerSec = 32f
            anim = "Sneaking"
        } else if (Random.nextBoolean()) {
            baseSpeedDpPerSec = 55f
            anim = "Walking_A"
        } else {
            baseSpeedDpPerSec = 120f
            anim = "Running_A"
        }

        setAnimation(anim)
        isWandering = true
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning || !isWandering || targetX == -1) return

        val dtSec = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos

        // Scale locomotion stride proportionally to mascot scale & animation speed
        val scaleFactor = (getScale() / 0.725f).coerceIn(0.55f, 1.45f)
        val stepPx = (baseSpeedDpPerSec * density * scaleFactor * animSpeedMultiplier * dtSec).coerceAtLeast(0.5f)

        val dx = targetX - posX
        val dy = targetY - posY

        if (abs(dx) <= stepPx && abs(dy) <= stepPx) {
            isWandering = false
            setPos(targetX, targetY)
            setAnimation("Idle_A")
            setRotationY(0f)
            val oneShot = oneShotArrivalCallback
            oneShotArrivalCallback = null
            if (oneShot != null) {
                oneShot.invoke()
            } else {
                onWanderFinished?.invoke() ?: scheduleWander()
            }
            return
        }

        posX += if (abs(dx) <= stepPx) dx else sign(dx) * stepPx
        posY += if (abs(dy) <= stepPx) dy else sign(dy) * stepPx
        setPos(posX.roundToInt(), posY.roundToInt())
        if (abs(dx) > 4f * density) {
            // Turn +/-90 deg through the front (+Z) rather than 270 deg around the back
            setRotationY(if (dx < 0f) -90f else 90f)
        }
        Choreographer.getInstance().postFrameCallback(this)
    }
}
