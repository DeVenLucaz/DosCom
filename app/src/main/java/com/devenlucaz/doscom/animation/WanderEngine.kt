package com.devenlucaz.doscom.animation

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.random.Random

data class WanderPlan(
    val destX: Int,
    val animName: String,
    val speedDp: Float
)

data class WanderBounds(
    val minX: Int,
    val maxX: Int,
    val floorY: Int,
    val safeMinX: Int = minX,
    val safeMaxX: Int = maxX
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
    var isSleepingCheck: () -> Boolean = { false },
    var onStartLadderClimb: ((wallX: Int, startY: Int, endY: Int, isLeftWall: Boolean) -> Unit)? = null,
    var onStopLadderClimb: (() -> Unit)? = null,
    var onWanderFinished: (() -> Unit)? = null,
    var onFootstep: ((x: Int, y: Int) -> Unit)? = null,
    var onLadderRung: (() -> Unit)? = null,
    var customDestinationPicker: ((WanderBounds, Int) -> WanderPlan)? = null,
    var nextDelayProvider: (() -> Long)? = null
) : Choreographer.FrameCallback {

    private enum class MovePhase {
        NONE, APPROACH_WALL, CLIMB_LADDER, FLOOR_WALK
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var isWandering = false
    private var allowDuringSleep = false
    private var movePhase = MovePhase.NONE

    private var finalDestX = -1
    private var finalDestY = -1
    private var wallEdgeX = -1
    private var wallIsLeft = false
    private var floorAnim = "Walking_A"
    private var floorSpeedDp = 55f

    private var posX = 0f
    private var posY = 0f
    private var lastFrameNanos = 0L
    private var lastFootstepX = Float.NaN
    private var lastLadderRungY = Float.NaN
    // Calibrated in dp/sec to match DosCom.glb stride durations (Sneaking 2.13s, Walking_A 1.07s, Running_A 0.80s)
    private var baseSpeedDpPerSec = 55f
    var animSpeedMultiplier: Float = 1f
    var isSilentMode: Boolean = false
    private var oneShotArrivalCallback: (() -> Unit)? = null

    private val wanderRunnable = Runnable {
        if (isRunning && !isSleepingCheck()) {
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
        val wasClimbing = (movePhase == MovePhase.CLIMB_LADDER)
        isWandering = false
        allowDuringSleep = false
        movePhase = MovePhase.NONE
        finalDestX = -1
        finalDestY = -1
        lastFrameNanos = 0L
        oneShotArrivalCallback = null
        handler.removeCallbacks(wanderRunnable)
        Choreographer.getInstance().removeFrameCallback(this)
        if (wasClimbing) {
            onStopLadderClimb?.invoke()
            ClimbEngine.updateState(ClimbState.IDLE)
        }
        setRotationY(0f)
    }

    fun scheduleWander() {
        if (!isRunning || isSleepingCheck()) return
        handler.removeCallbacks(wanderRunnable)
        val delayMs = nextDelayProvider?.invoke() ?: Random.nextLong(30000L, 90000L)
        handler.postDelayed(wanderRunnable, delayMs)
    }

    fun walkTo(
        destX: Int,
        destY: Int? = null,
        animName: String = if (isSilentMode) "Sneaking" else "Walking_A",
        speedDp: Float = if (isSilentMode) 32f else 60f,
        allowWhileSleeping: Boolean = false,
        onArrived: (() -> Unit)? = null
    ) {
        if (!isRunning) {
            onArrived?.invoke()
            return
        }
        val bounds = getBounds()
        val safeMaxX = max(bounds.minX + 1, bounds.maxX)
        val clampedX = destX.coerceIn(bounds.minX, safeMaxX)
        val clampedY = destY?.coerceIn(0, bounds.floorY) ?: bounds.floorY
        beginNavigation(clampedX, clampedY, animName, speedDp, allowWhileSleeping, onArrived)
    }

    private fun pickDestination() {
        if (isSleepingCheck()) return
        val bounds = getBounds()
        val destY = bounds.floorY
        val custom = customDestinationPicker?.invoke(bounds, getX())
        if (custom != null) {
            val safeMaxX = max(bounds.safeMinX + 1, bounds.safeMaxX)
            val clampedX = custom.destX.coerceIn(bounds.safeMinX, safeMaxX)
            val anim = if (isSilentMode) "Sneaking" else custom.animName
            val spd = if (isSilentMode) 32f else custom.speedDp
            beginNavigation(clampedX, destY, anim, spd, allowWhileSleeping = false, onArrived = null)
            return
        }
        // Keep spontaneous walking/running destinations comfortably inside visible safe bounds
        val safeMin = bounds.safeMinX
        val safeMax = max(safeMin + 1, bounds.safeMaxX)
        val destX = Random.nextInt(safeMin, safeMax)

        val anim: String
        val speed: Float
        if (isSilentMode) {
            speed = 32f
            anim = "Sneaking"
        } else if (Random.nextBoolean()) {
            speed = 55f
            anim = "Walking_A"
        } else {
            speed = 115f
            anim = "Running_A"
        }
        beginNavigation(destX, destY, anim, speed, allowWhileSleeping = false, onArrived = null)
    }

    private fun beginNavigation(
        destX: Int,
        destY: Int,
        selectedFloorAnim: String,
        selectedFloorSpeed: Float,
        allowWhileSleeping: Boolean,
        onArrived: (() -> Unit)?
    ) {
        if (movePhase == MovePhase.CLIMB_LADDER) {
            onStopLadderClimb?.invoke()
        }
        handler.removeCallbacks(wanderRunnable)
        val bounds = getBounds()
        posX = getX().toFloat()
        posY = getY().toFloat()
        finalDestX = destX
        finalDestY = destY
        floorAnim = selectedFloorAnim
        floorSpeedDp = selectedFloorSpeed
        allowDuringSleep = allowWhileSleeping
        oneShotArrivalCallback = onArrived
        lastFrameNanos = 0L

        val verticalDropPx = destY - posY
        if (verticalDropPx > 20f * density) {
            // Descending from elevated/side bezel: approach wall if away from bezel, climb wall ladder straight down, THEN walk bottom!
            val midX = (bounds.minX + bounds.maxX) * 0.5f
            wallIsLeft = posX <= midX
            wallEdgeX = if (wallIsLeft) bounds.minX else bounds.maxX
            if (abs(posX - wallEdgeX) > 10f * density) {
                movePhase = MovePhase.APPROACH_WALL
                baseSpeedDpPerSec = 65f
                setAnimation(if (isSilentMode) "Sneaking" else "Walking_A")
                setRotationY(if (wallEdgeX < posX) -90f else 90f)
            } else {
                startLadderPhase()
            }
        } else {
            startFloorWalkPhase()
        }

        isWandering = true
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun startLadderPhase() {
        movePhase = MovePhase.CLIMB_LADDER
        posX = wallEdgeX.toFloat()
        lastLadderRungY = posY
        setPos(wallEdgeX, posY.roundToInt())
        baseSpeedDpPerSec = 48f
        ClimbEngine.updateState(ClimbState.SLIDING_DOWN)
        onStartLadderClimb?.invoke(wallEdgeX, posY.roundToInt(), finalDestY, wallIsLeft)
        setRotationY(if (wallIsLeft) -70f else 70f)
        setAnimation("Climb_Ladder")
    }

    private fun startFloorWalkPhase() {
        movePhase = MovePhase.FLOOR_WALK
        baseSpeedDpPerSec = floorSpeedDp
        lastFootstepX = posX
        setAnimation(floorAnim)
        val dx = finalDestX - posX
        if (abs(dx) > 4f * density) {
            setRotationY(if (dx < 0f) -90f else 90f)
        } else {
            setRotationY(0f)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning || !isWandering || finalDestX == -1) return
        if (!allowDuringSleep && isSleepingCheck()) {
            cancelWander()
            return
        }

        val dtSec = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos

        val scaleFactor = (getScale() / 0.725f).coerceIn(0.55f, 1.45f)
        val stepPx = (baseSpeedDpPerSec * density * scaleFactor * animSpeedMultiplier * dtSec).coerceAtLeast(0.5f)

        when (movePhase) {
            MovePhase.APPROACH_WALL -> {
                val dx = wallEdgeX - posX
                if (abs(dx) <= stepPx) {
                    posX = wallEdgeX.toFloat()
                    startLadderPhase()
                } else {
                    posX += sign(dx) * stepPx
                    setPos(posX.roundToInt(), posY.roundToInt())
                }
                Choreographer.getInstance().postFrameCallback(this)
            }

            MovePhase.CLIMB_LADDER -> {
                val dy = finalDestY - posY
                if (abs(dy) <= stepPx) {
                    posX = wallEdgeX.toFloat()
                    posY = finalDestY.toFloat()
                    setPos(wallEdgeX, finalDestY)
                    onStopLadderClimb?.invoke()
                    ClimbEngine.updateState(ClimbState.IDLE)

                    if (abs(finalDestX - posX) > 6f * density) {
                        startFloorWalkPhase()
                        Choreographer.getInstance().postFrameCallback(this)
                    } else {
                        finishNavigation()
                    }
                } else {
                    posY += sign(dy) * stepPx
                    setPos(wallEdgeX, posY.roundToInt())
                    if (lastLadderRungY.isNaN() || abs(posY - lastLadderRungY) >= 20f * density) {
                        lastLadderRungY = posY
                        onLadderRung?.invoke()
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }

            MovePhase.FLOOR_WALK -> {
                val dx = finalDestX - posX
                val decelWindowPx = 18f * density
                val decelScale = if (abs(dx) < decelWindowPx) {
                    (abs(dx) / decelWindowPx).coerceIn(0.35f, 1f)
                } else {
                    1f
                }
                val walkStepPx = (stepPx * decelScale).coerceAtLeast(0.5f)
                if (abs(dx) <= walkStepPx) {
                    posX = finalDestX.toFloat()
                    posY = finalDestY.toFloat()
                    setPos(finalDestX, finalDestY)
                    finishNavigation()
                } else {
                    posX += sign(dx) * walkStepPx
                    // Strictly keep Y pinned while walking horizontally along bottom/floor!
                    setPos(posX.roundToInt(), finalDestY)
                    if (lastFootstepX.isNaN() || abs(posX - lastFootstepX) >= 26f * density) {
                        lastFootstepX = posX
                        onFootstep?.invoke(posX.roundToInt(), finalDestY)
                    }
                    if (abs(dx) > 4f * density) {
                        setRotationY(if (dx < 0f) -90f else 90f)
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }

            MovePhase.NONE -> cancelWander()
        }
    }

    private fun finishNavigation() {
        isWandering = false
        allowDuringSleep = false
        movePhase = MovePhase.NONE
        finalDestX = -1
        finalDestY = -1
        setRotationY(0f)
        if (!isSleepingCheck()) {
            setAnimation("Idle_A")
        }
        val oneShot = oneShotArrivalCallback
        oneShotArrivalCallback = null
        if (oneShot != null) {
            oneShot.invoke()
        } else if (!isSleepingCheck()) {
            onWanderFinished?.invoke() ?: scheduleWander()
        }
    }
}
