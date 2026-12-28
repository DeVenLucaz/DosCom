package com.devenlucaz.doscom.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostModePolicyTest {

    @Test
    fun interactiveUsesCompactHitboxSmallerThanOverlayAndScalesSafely() {
        val density = 3.0f
        val overlayPx = (160 * density).toInt()
        val (boxW, boxH) = GhostModePolicy.computeInteractiveHitboxPx(
            overlayWidthPx = overlayPx,
            overlayHeightPx = overlayPx,
            scale = 0.725f,
            density = density
        )
        assertTrue("Compact hitbox width should shrink dead transparent air ($boxW < $overlayPx)", boxW < overlayPx)
        assertTrue("Compact hitbox height should shrink dead transparent air ($boxH < $overlayPx)", boxH < overlayPx)
        assertTrue("Minimum pinch/tap width respected ($boxW)", boxW >= (72 * density).toInt())
        assertTrue("Minimum pinch/tap height respected ($boxH)", boxH >= (82 * density).toInt())

        val (minW, minH) = GhostModePolicy.computeInteractiveHitboxPx(overlayPx, overlayPx, scale = 0.45f, density = density)
        assertTrue(minW >= (72 * density).toInt() && minH >= (82 * density).toInt())
    }

    @Test
    fun semiGhostYieldsInAppsKeyboardAndWakesOnCalmHomeOrTemporaryPeek() {
        val home = GhostModePolicy.evaluate(
            userGhostMode = GhostModePolicy.MODE_SEMI_GHOST,
            foregroundPkg = "com.oppo.launcher",
            isImeOpen = false,
            nowMs = 1_000L,
            semiWakeUntilMs = 0L,
            hasForegroundObserver = true
        )
        assertEquals(GhostModePolicy.MODE_INTERACTIVE, home.effectiveGhostMode)
        assertFalse(home.isTouchPassThrough)
        assertFalse(home.freezeBrainLearning)
        assertEquals(1.0f, home.targetAlpha(isQuietApp = false), 0.001f)

        val gaming = GhostModePolicy.evaluate(
            userGhostMode = GhostModePolicy.MODE_SEMI_GHOST,
            foregroundPkg = "com.android.chrome",
            isImeOpen = false,
            nowMs = 1_000L,
            semiWakeUntilMs = 0L,
            hasForegroundObserver = true
        )
        assertEquals(GhostModePolicy.MODE_SEMI_GHOST, gaming.effectiveGhostMode)
        assertTrue(gaming.isTouchPassThrough)
        assertTrue(gaming.freezeBrainLearning)
        assertFalse(gaming.muteAutonomousSpeechAndAudio)
        assertEquals(0.65f, gaming.targetAlpha(isQuietApp = false), 0.001f)

        val typingOnHome = GhostModePolicy.evaluate(
            userGhostMode = GhostModePolicy.MODE_SEMI_GHOST,
            foregroundPkg = "com.oppo.launcher",
            isImeOpen = true,
            nowMs = 1_000L,
            semiWakeUntilMs = 0L,
            hasForegroundObserver = true
        )
        assertEquals(GhostModePolicy.MODE_SEMI_GHOST, typingOnHome.effectiveGhostMode)
        assertTrue(typingOnHome.freezeBrainLearning)

        val peekingWithoutObserver = GhostModePolicy.evaluate(
            userGhostMode = GhostModePolicy.MODE_SEMI_GHOST,
            foregroundPkg = "",
            isImeOpen = false,
            nowMs = 5_000L,
            semiWakeUntilMs = 25_000L,
            hasForegroundObserver = false
        )
        assertEquals(GhostModePolicy.MODE_INTERACTIVE, peekingWithoutObserver.effectiveGhostMode)
    }

    @Test
    fun fullGhostStaysLockedPassThroughMutedAndFrozenEverywhere() {
        val fullOnHome = GhostModePolicy.evaluate(
            userGhostMode = GhostModePolicy.MODE_FULL_GHOST,
            foregroundPkg = "com.oppo.launcher",
            isImeOpen = false,
            nowMs = 5_000L,
            semiWakeUntilMs = 25_000L,
            hasForegroundObserver = true
        )
        assertEquals(GhostModePolicy.MODE_FULL_GHOST, fullOnHome.effectiveGhostMode)
        assertTrue(fullOnHome.isTouchPassThrough)
        assertTrue(fullOnHome.freezeBrainLearning)
        assertTrue(fullOnHome.muteAutonomousSpeechAndAudio)
        assertEquals(0.30f, fullOnHome.targetAlpha(isQuietApp = false), 0.001f)
    }

    @Test
    fun gentleDragVsHardFlingAndCycleOrder() {
        assertFalse(GhostModePolicy.isFlingDismissDrag(vxPxPerSec = 450f, vyPxPerSec = 300f, density = 3.0f))
        assertTrue(GhostModePolicy.isFlingDismissDrag(vxPxPerSec = 3200f, vyPxPerSec = 500f, density = 3.0f))
        assertEquals(GhostModePolicy.MODE_SEMI_GHOST, GhostModePolicy.nextCycledMode(GhostModePolicy.MODE_INTERACTIVE))
        assertEquals(GhostModePolicy.MODE_FULL_GHOST, GhostModePolicy.nextCycledMode(GhostModePolicy.MODE_SEMI_GHOST))
        assertEquals(GhostModePolicy.MODE_INTERACTIVE, GhostModePolicy.nextCycledMode(GhostModePolicy.MODE_FULL_GHOST))
    }
}
