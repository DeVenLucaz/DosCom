package com.devenlucaz.doscom.animation

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin Shimeji throw, gravity, bounce, wall-cling, ceiling-cling & UI-ledge solver.
 * Zero Android framework imports so physics can be thoroughly verified via JVM unit tests.
 */
object ShimejiPhysics {

    data class LedgeRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = right - left
    }

    data class Bounds(
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val floorY: Int
    )

    enum class LandingType {
        NONE,
        FLOOR,
        LEFT_WALL,
        RIGHT_WALL,
        CEILING,
        LEDGE
    }

    data class PhysicsState(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var bounceCount: Int = 0,
        var landing: LandingType = LandingType.NONE,
        var rotationDeg: Float = 0f,
        var squashFactor: Float = 1f,
        var landedLedgeY: Int? = null
    )

    data class StepEvent(
        val finished: Boolean,
        val landing: LandingType,
        val bonkedEdge: Boolean = false,
        val bouncedFloor: Boolean = false
    )

    fun createState(x: Float, y: Float, vx: Float, vy: Float): PhysicsState {
        return PhysicsState(x = x, y = y, vx = vx, vy = vy)
    }

    /**
     * Advances a single fixed physics step.
     *
     * @param gravityPxPerSec2 downward acceleration (e.g. `1900f * density`).
     * @param wallClingSpeedPx threshold horizontal speed to grab side bezels when airborne.
     * @param ceilingClingSpeedPx threshold upward speed to hang from top edge.
     * @param ledges optional real Android UI ledges (`AccessibilityNodeInfo.getBoundsInScreen`) mapped to overlay Y.
     * @param footAnchorOffsetPx offset from overlay `y` to the character's bottom foot Y in window coordinates.
     */
    fun step(
        state: PhysicsState,
        bounds: Bounds,
        dtSec: Float,
        gravityPxPerSec2: Float,
        wallClingSpeedPx: Float,
        ceilingClingSpeedPx: Float,
        ledges: List<LedgeRect> = emptyList(),
        footAnchorOffsetPx: Int = 0,
        centerAnchorOffsetX: Int = 0
    ): StepEvent {
        val dt = dtSec.coerceIn(0.001f, 0.04f)
        val prevY = state.y
        val airDrag = 0.992f

        state.vy += gravityPxPerSec2 * dt
        state.vx *= airDrag
        state.x += state.vx * dt
        state.y += state.vy * dt

        // Slight playful mid-air tilt following velocity
        state.rotationDeg = (state.vx / max(wallClingSpeedPx * 1.8f, 1f) * 20f).coerceIn(-24f, 24f)
        state.squashFactor = 1f

        var bonked = false
        var bounced = false

        // Ceiling cling when flung upward briskly into the top edge
        if (state.y <= bounds.minY) {
            state.y = bounds.minY.toFloat()
            if (state.vy < -ceilingClingSpeedPx) {
                state.vx = 0f
                state.vy = 0f
                state.rotationDeg = 180f
                state.landing = LandingType.CEILING
                return StepEvent(finished = true, landing = LandingType.CEILING, bonkedEdge = true)
            } else {
                state.vy = abs(state.vy) * 0.35f
                bonked = true
            }
        }

        // Left / right bezel wall cling (when airborne above floor with brisk horizontal fling)
        val isAirborne = state.y < bounds.floorY - 24f
        if (state.x <= bounds.minX) {
            state.x = bounds.minX.toFloat()
            if (isAirborne && state.vx < -wallClingSpeedPx) {
                state.vx = 0f
                state.vy = 0f
                state.rotationDeg = 0f
                state.landing = LandingType.LEFT_WALL
                return StepEvent(finished = true, landing = LandingType.LEFT_WALL, bonkedEdge = true)
            } else {
                state.vx = abs(state.vx) * 0.45f
                bonked = true
            }
        } else if (state.x >= bounds.maxX) {
            state.x = bounds.maxX.toFloat()
            if (isAirborne && state.vx > wallClingSpeedPx) {
                state.vx = 0f
                state.vy = 0f
                state.rotationDeg = 0f
                state.landing = LandingType.RIGHT_WALL
                return StepEvent(finished = true, landing = LandingType.RIGHT_WALL, bonkedEdge = true)
            } else {
                state.vx = -abs(state.vx) * 0.45f
                bonked = true
            }
        }

        // Real app UI ledge perching while falling downward
        if (state.vy > 0f && ledges.isNotEmpty()) {
            val prevFootY = prevY + footAnchorOffsetPx
            val currFootY = state.y + footAnchorOffsetPx
            val centerX = state.x + centerAnchorOffsetX
            val hitLedge = ledges
                .filter { ledge ->
                    centerX >= ledge.left + 12 &&
                        centerX <= ledge.right - 12 &&
                        prevFootY <= ledge.top + 16 &&
                        currFootY >= ledge.top
                }
                .minByOrNull { it.top }

            if (hitLedge != null) {
                val perchOverlayY = (hitLedge.top - footAnchorOffsetPx).coerceIn(bounds.minY, bounds.floorY)
                state.y = perchOverlayY.toFloat()
                state.vx = 0f
                state.vy = 0f
                state.rotationDeg = 0f
                state.squashFactor = 0.84f
                state.landing = LandingType.LEDGE
                state.landedLedgeY = perchOverlayY
                return StepEvent(finished = true, landing = LandingType.LEDGE, bouncedFloor = true)
            }
        }

        // Floor landing with squishy bounce
        if (state.y >= bounds.floorY) {
            state.y = bounds.floorY.toFloat()
            if (state.bounceCount < 2 && state.vy > gravityPxPerSec2 * 0.14f) {
                state.bounceCount++
                state.vy = -state.vy * (if (state.bounceCount == 1) 0.42f else 0.25f)
                state.vx *= 0.65f
                state.squashFactor = 0.78f
                bounced = true
                return StepEvent(finished = false, landing = LandingType.NONE, bonkedEdge = bonked, bouncedFloor = bounced)
            } else {
                state.vx = 0f
                state.vy = 0f
                state.rotationDeg = 0f
                state.squashFactor = 1f
                state.landing = LandingType.FLOOR
                return StepEvent(finished = true, landing = LandingType.FLOOR, bonkedEdge = bonked, bouncedFloor = true)
            }
        }

        return StepEvent(finished = false, landing = LandingType.NONE, bonkedEdge = bonked, bouncedFloor = bounced)
    }

    /**
     * Quick helper for evaluating whether a light horizontal/vertical swipe should trigger gravity toss
     * vs calm snap-to-edge placement.
     */
    fun shouldLaunchPhysics(currentY: Int, floorY: Int, vx: Float, vy: Float, minLaunchSpeedPx: Float): Boolean {
        val aboveFloor = currentY < floorY - 24
        val briskFling = abs(vx) >= minLaunchSpeedPx || abs(vy) >= minLaunchSpeedPx
        return aboveFloor || briskFling
    }

    fun clampVelocity(v: Float, maxSpeedPx: Float): Float = max(-maxSpeedPx, min(v, maxSpeedPx))
}
