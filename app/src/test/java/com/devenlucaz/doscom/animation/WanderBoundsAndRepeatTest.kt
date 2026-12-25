package com.devenlucaz.doscom.animation

import com.devenlucaz.doscom.observation.RepeatDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WanderBoundsAndRepeatTest {

    @Test
    fun wanderBoundsDefaultsAndSafeInnerBoundsWorkCorrectly() {
        val legacy = WanderBounds(minX = -20, maxX = 800, floorY = 1600)
        assertEquals(-20, legacy.safeMinX)
        assertEquals(800, legacy.safeMaxX)

        val padded = WanderBounds(minX = -24, maxX = 824, floorY = 1520, safeMinX = 12, safeMaxX = 788)
        assertTrue(padded.safeMinX > padded.minX)
        assertTrue(padded.safeMaxX < padded.maxX)
    }

    @Test
    fun repeatDetectorTriggersOnThreeRepeatsAndRespectsCooldown() {
        var triggers = 0
        val pkg = "com.example.test_${System.nanoTime()}"
        val viewId = "btn_retry"
        repeat(5) {
            RepeatDetector.onEvent(pkg, viewId) { triggers++ }
        }
        assertEquals(1, triggers)
    }
}
