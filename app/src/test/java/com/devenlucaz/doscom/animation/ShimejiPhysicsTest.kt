package com.devenlucaz.doscom.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShimejiPhysicsTest {

    private val bounds = ShimejiPhysics.Bounds(minX = 0, maxX = 900, minY = 0, floorY = 1600)

    @Test
    fun lightDropFallsBouncesAndSettlesOnFloor() {
        val state = ShimejiPhysics.createState(x = 300f, y = 400f, vx = 0f, vy = 0f)
        var bounced = false
        var finished = false

        repeat(240) {
            if (finished) return@repeat
            val evt = ShimejiPhysics.step(
                state = state,
                bounds = bounds,
                dtSec = 1f / 60f,
                gravityPxPerSec2 = 2000f,
                wallClingSpeedPx = 650f,
                ceilingClingSpeedPx = 800f
            )
            if (evt.bouncedFloor && !evt.finished) bounced = true
            if (evt.finished) finished = true
        }

        assertTrue("Expected at least one floor bounce", bounced)
        assertTrue("Expected simulation to finish on floor", finished)
        assertEquals(ShimejiPhysics.LandingType.FLOOR, state.landing)
        assertEquals(1600f, state.y, 0.5f)
    }

    @Test
    fun briskSideThrowClingsToWall() {
        val rightState = ShimejiPhysics.createState(x = 880f, y = 400f, vx = 1200f, vy = 0f)
        val rightEvt = ShimejiPhysics.step(
            state = rightState,
            bounds = bounds,
            dtSec = 0.03f,
            gravityPxPerSec2 = 1800f,
            wallClingSpeedPx = 600f,
            ceilingClingSpeedPx = 800f
        )
        assertTrue(rightEvt.finished)
        assertEquals(ShimejiPhysics.LandingType.RIGHT_WALL, rightEvt.landing)

        val leftState = ShimejiPhysics.createState(x = 15f, y = 400f, vx = -1200f, vy = 0f)
        val leftEvt = ShimejiPhysics.step(
            state = leftState,
            bounds = bounds,
            dtSec = 0.03f,
            gravityPxPerSec2 = 1800f,
            wallClingSpeedPx = 600f,
            ceilingClingSpeedPx = 800f
        )
        assertTrue(leftEvt.finished)
        assertEquals(ShimejiPhysics.LandingType.LEFT_WALL, leftEvt.landing)
    }

    @Test
    fun briskUpwardThrowClingsUpsideDownToCeiling() {
        val state = ShimejiPhysics.createState(x = 300f, y = 10f, vx = 0f, vy = -1400f)
        val evt = ShimejiPhysics.step(
            state = state,
            bounds = bounds,
            dtSec = 0.03f,
            gravityPxPerSec2 = 1800f,
            wallClingSpeedPx = 600f,
            ceilingClingSpeedPx = 700f
        )
        assertTrue(evt.finished)
        assertEquals(ShimejiPhysics.LandingType.CEILING, evt.landing)
        assertEquals(180f, state.rotationDeg, 0.01f)
    }

    @Test
    fun fallingCharacterLandsOnAppUiLedge() {
        val state = ShimejiPhysics.createState(x = 200f, y = 600f, vx = 0f, vy = 450f)
        val ledge = ShimejiPhysics.LedgeRect(left = 100, top = 770, right = 800, bottom = 920)
        val evt = ShimejiPhysics.step(
            state = state,
            bounds = bounds,
            dtSec = 0.03f,
            gravityPxPerSec2 = 1800f,
            wallClingSpeedPx = 600f,
            ceilingClingSpeedPx = 700f,
            ledges = listOf(ledge),
            footAnchorOffsetPx = 160,
            centerAnchorOffsetX = 80
        )
        assertTrue(evt.finished)
        assertEquals(ShimejiPhysics.LandingType.LEDGE, evt.landing)
        assertEquals(610f, state.y, 0.5f)
        assertFalse(ShimejiPhysics.shouldLaunchPhysics(1600, 1600, 50f, 50f, 300f))
    }
}
