package com.devenlucaz.doscom.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DanceChoreographyEngineTest {

    @Test
    fun parsesTaughtStepKeywordsIntoValidAnimationClips() {
        val steps = DanceChoreographyEngine.parseTaughtSteps("spin shuffle wave kick robot")
        assertTrue(steps.isNotEmpty())
        val names = steps.map { it.animName }
        assertTrue("Expected Melee_2H_Attack_Spin", "Melee_2H_Attack_Spin" in names)
        assertTrue("Expected Running_Strafe_Left & Right for shuffle", "Running_Strafe_Left" in names && "Running_Strafe_Right" in names)
        assertTrue("Expected Waving", "Waving" in names)
        assertTrue("Expected Skeletons_Walking", "Skeletons_Walking" in names)
    }

    @Test
    fun mixSequenceNeverRepeatsAdjacentClipAndRespectsChillVibe() {
        val rng = Random(42)
        val party = DanceChoreographyEngine.buildMixSequence(isChill = false, stepCount = 5, rng = rng)
        assertEquals(5, party.size)
        for (i in 1 until party.size) {
            assertNotEquals("Adjacent steps must vary (${party[i].animName})", party[i - 1].animName, party[i].animName)
        }

        val chill = DanceChoreographyEngine.buildMixSequence(isChill = true, stepCount = 4, rng = rng)
        assertEquals(4, chill.size)
        assertFalse("Chill sway must exclude floor pushups", chill.any { it.animName == "Push_Ups" })
    }
}
