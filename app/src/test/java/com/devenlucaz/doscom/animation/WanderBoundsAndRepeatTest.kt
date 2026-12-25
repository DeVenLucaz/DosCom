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

        val padded = WanderBounds(minX = -24, maxX = 824, floorY = 1520, safeMinX = 12, safeMaxX = 788, topY = 18)
        assertTrue(padded.safeMinX > padded.minX)
        assertTrue(padded.safeMaxX < padded.maxX)
        assertEquals(18, padded.topY)

        val ceilingPlan = WanderPlan(destX = 788, animName = "Crawling", speedDp = 44f, destY = padded.topY)
        assertEquals(18, ceilingPlan.destY)
    }

    @Test
    fun strideEaseFactorRampsSmoothlyAtStartAndEndAndCruisesAtFullSpeed() {
        val window = 44f
        val startEase = WanderEngine.computeStrideEaseFactor(traveledPx = 0f, remainingPx = 300f, windowPx = window)
        val cruiseEase = WanderEngine.computeStrideEaseFactor(traveledPx = 120f, remainingPx = 180f, windowPx = window)
        val stopEase = WanderEngine.computeStrideEaseFactor(traveledPx = 300f, remainingPx = 0f, windowPx = window)

        assertEquals(0.38f, startEase, 0.01f)
        assertEquals(1.0f, cruiseEase, 0.001f)
        assertEquals(0.38f, stopEase, 0.01f)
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
