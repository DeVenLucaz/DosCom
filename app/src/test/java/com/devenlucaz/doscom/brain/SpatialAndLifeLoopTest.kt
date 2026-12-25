package com.devenlucaz.doscom.brain

import com.devenlucaz.doscom.animation.ClipChainGrammar
import com.devenlucaz.doscom.animation.WanderBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SpatialAndLifeLoopTest {

    private fun resolveAsset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate asset $name")
    }

    @Test
    fun baseBrainAssetLoadsCleanlyAndRespondsSanelyAcrossPhoneContexts() {
        val file = resolveAsset("base_brain.json")
        val brain = DosCombrain()
        assertTrue("base_brain.json must load cleanly", brain.loadFromJsonString(file.readText()))
        assertEquals(0, brain.totalLearnSteps)

        // Quiet / late-night input should produce valid confidence and non-NaN output scores
        val nightInput = FloatArray(BrainInput.INPUT_SIZE).apply {
            this[0] = 0.14f
            this[1] = 23f / 24f
            this[11] = 1f
            this[22] = 1f
            this[23] = 1f
        }
        val nightOut = brain.think(nightInput)
        assertTrue(nightOut[4] in 0..4)
        assertTrue(
            "Pre-trained night+quiet brain should prefer HomeNap or Chill (got ${nightOut[4]})",
            nightOut[4] == DosCombrain.CAT_HOME_NAP || nightOut[4] == DosCombrain.CAT_CHILL
        )
        assertTrue(brain.lastOutputScores.all { it.isFinite() })
        assertTrue("Active SNN produces strong non-zero decision confidence (${brain.lastConfidence})", brain.lastConfidence > 0.5f)

        // High-energy daytime playful input
        val dayInput = FloatArray(BrainInput.INPUT_SIZE).apply {
            this[0] = 0.90f
            this[1] = 0.55f
            this[10] = 1f
            this[14] = 1f
            this[18] = 0.8f
        }
        val dayOut = brain.think(dayInput)
        assertTrue(dayOut[4] in 0..4)
    }

    @Test
    fun clipChainGrammarBridgesSeatedAndLyingExitsSmoothly() {
        val ledgeChain = ClipChainGrammar.ledgePerchChain()
        assertEquals("Sit_Chair_Down", ledgeChain.first().animName)
        assertEquals("Sit_Chair_Idle", ledgeChain.last().animName)

        val sitBridge = ClipChainGrammar.resolveExitBridge("Sit_Chair_Idle", "Walking_A")
        assertEquals(1, sitBridge.size)
        assertEquals("Sit_Chair_StandUp", sitBridge[0].animName)

        val sleepBridge = ClipChainGrammar.resolveExitBridge("Lie_Idle", "Running_A")
        assertEquals("Lie_StandUp", sleepBridge[0].animName)

        assertTrue(ClipChainGrammar.resolveExitBridge("Idle_A", "Walking_B").isEmpty())
        assertEquals("Fishing_Catch", ClipChainGrammar.fishingDramaChain().last().animName)
    }

    @Test
    fun lifeLoopSustainsMultiMinuteArcsAndRespectsQuietAndNightStates() {
        LifeLoopEngine.resetForTest()
        val now = 1_000_000L
        val warmSnap = GroomingSnapshot(trust = 0.82f, energy = 0.85f, curiosity = 0.72f, shyness = 0.12f, recentChoices = emptyList())

        val nightArc = LifeLoopEngine.evaluateArc(hour = 23, isCharging = false, isQuietApp = false, snapshot = warmSnap, nowMs = now, roll = 0.3f)
        assertEquals(LifeArc.COZY_EVENING, nightArc)

        // Within the active arc window (< 10 min), arc stays stable even if evaluated again briefly
        val stillCozy = LifeLoopEngine.evaluateArc(hour = 14, isCharging = true, isQuietApp = false, snapshot = warmSnap, nowMs = now + 180_000L, roll = 0.2f)
        assertEquals(LifeArc.COZY_EVENING, stillCozy)

        // Quiet app safely interrupts an overly playful arc
        LifeLoopEngine.resetForTest()
        val playful = LifeLoopEngine.evaluateArc(hour = 15, isCharging = true, isQuietApp = false, snapshot = warmSnap, nowMs = now, roll = 0.2f)
        assertEquals(LifeArc.PLAYFUL_BEZEL, playful)
        val quietShift = LifeLoopEngine.evaluateArc(hour = 15, isCharging = true, isQuietApp = true, snapshot = warmSnap, nowMs = now + 60_000L, roll = 0.2f)
        assertEquals(LifeArc.QUIET_FOCUS, quietShift)
    }

    @Test
    fun spatialSafeBoundsPreventCutoffAcrossPhoneResolutions() {
        val configs = listOf(
            Triple(720, 1280, 2.0f),   // 720p portrait
            Triple(1080, 2400, 2.75f), // 1080p tall portrait
            Triple(1440, 3120, 3.5f),  // 1440p portrait
            Triple(2400, 1080, 2.75f)  // 1080p landscape
        )
        for ((screenW, screenH, density) in configs) {
            for (scale in listOf(0.50f, 0.725f, 1.00f)) {
                val viewW = (160 * density).roundToInt()
                val drawSizePx = viewW * scale
                val visualHalfWidthPx = drawSizePx * 0.25f + 6f * density
                val edgeOffset = (viewW * 0.5f - visualHalfWidthPx).toInt().coerceAtLeast(0)
                val minX = -edgeOffset
                val maxX = max(minX + 1, screenW - viewW + edgeOffset)
                val strideMargin = drawSizePx * 0.85f * 0.36f + 10f * density
                val safeMinX = max(minX, (strideMargin - viewW * 0.5f).roundToInt())
                val safeMaxX = max(safeMinX + 1, min(maxX, screenW - viewW - safeMinX))

                val bounds = WanderBounds(minX = minX, maxX = maxX, floorY = screenH - viewW, safeMinX = safeMinX, safeMaxX = safeMaxX, topY = (6f * density).roundToInt())
                // Standing edge character center +/- visualHalfWidth stays strictly on screen [0..screenW]
                val leftVisualEdge = minX + viewW * 0.5f - visualHalfWidthPx
                val rightVisualEdge = maxX + viewW * 0.5f + visualHalfWidthPx
                assertTrue("Left arm clipped on ${screenW}x${screenH} scale=$scale ($leftVisualEdge)", leftVisualEdge >= -1.5f)
                assertTrue("Right arm clipped on ${screenW}x${screenH} scale=$scale ($rightVisualEdge)", rightVisualEdge <= screenW + 1.5f)
                assertFalse("Safe wander span collapsed", bounds.safeMaxX <= bounds.safeMinX)
                assertTrue(bounds.topY >= 0)
            }
        }
    }
}
