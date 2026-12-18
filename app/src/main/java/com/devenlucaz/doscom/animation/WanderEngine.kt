package com.devenlucaz.doscom.animation

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.random.Random

class WanderEngine(
    private val getX: () -> Int,
    private val getY: () -> Int,
    private val setPos: (Int, Int) -> Unit,
    private val getBounds: () -> Pair<Int, Int>, // screenWidth, floorY
    private val setAnimation: (String) -> Unit,
    private val setRotationY: (Float) -> Unit,
    var onWanderFinished: (() -> Unit)? = null
) : Choreographer.FrameCallback {

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var isWandering = false
    private var targetX = -1
    private var targetY = -1
    private var speed = 3f
    var animSpeedMultiplier: Float = 1f
    var isSilentMode: Boolean = false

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
        handler.removeCallbacks(wanderRunnable)
        Choreographer.getInstance().removeFrameCallback(this)
        setRotationY(0f)
    }

    fun scheduleWander() {
        if (!isRunning) return
        handler.removeCallbacks(wanderRunnable)
        handler.postDelayed(wanderRunnable, Random.nextLong(30000L, 90000L))
    }

    private fun pickDestination() {
        val bounds = getBounds()
        targetX = Random.nextInt(0, max(1, bounds.first - 200))
        targetY = bounds.second

        val baseSpeed = if (isSilentMode) 1.5f else if (Random.nextBoolean()) 2f else 5f
        speed = (baseSpeed * animSpeedMultiplier).coerceAtLeast(1f)
        val anim = when {
            isSilentMode -> "Sneaking"
            baseSpeed > 3f -> "Running_A"
            else -> "Walking_A"
        }

        setAnimation(anim)
        isWandering = true
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning || !isWandering || targetX == -1) return

        val curX = getX()
        val curY = getY()

        val dx = targetX - curX
        val dy = targetY - curY

        if (abs(dx) <= speed && abs(dy) <= speed) {
            isWandering = false
            setPos(targetX, targetY)
            setAnimation("Idle_A")
            setRotationY(0f)
            onWanderFinished?.invoke() ?: scheduleWander()
            return
        }

        val stepX = if (abs(dx) <= speed) dx else (sign(dx.toFloat()) * speed).toInt()
        val stepY = if (abs(dy) <= speed) dy else (sign(dy.toFloat()) * speed).toInt()
        setPos(curX + stepX, curY + stepY)
        if (abs(dx) > 2) {
            setRotationY(if (dx < 0) 270f else 90f)
        }
        Choreographer.getInstance().postFrameCallback(this)
    }
}
