package com.devenlucaz.doscom.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DanceChoreographyEngineTest {

    @Test
    fun parsesTaughtMusicalKeywordsIntoBespokeDanceClips() {
        val steps = DanceChoreographyEngine.parseTaughtSteps("slide bounce spin wave pop")
        assertEquals(5, steps.size)
        val names = steps.map { it.animName }
        assertTrue("Expected Dance_SideSlide", "Dance_SideSlide" in names)
        assertTrue("Expected Dance_BounceGroove", "Dance_BounceGroove" in names)
        assertTrue("Expected Dance_SpinPop", "Dance_SpinPop" in names)
        assertTrue("Expected Dance_WaveRhythm", "Dance_WaveRhythm" in names)
        assertTrue("Expected Dance_PopLock", "Dance_PopLock" in names)
    }

    @Test
    fun danceMixExcludesExerciseZombieAndCombatClipsAndProducesLiveBeatSlide() {
        val forbidden = setOf(
            "Push_Ups", "Sit_Ups", "Skeletons_Walking",
            "Melee_2H_Attack_Spin", "Melee_Unarmed_Attack_Kick",
            "Dodge_Left", "Dodge_Right"
        )
        val rng = Random(42)
        val party = DanceChoreographyEngine.buildMixSequence(isChill = false, stepCount = 6, rng = rng)
        assertEquals(6, party.size)
        for (i in 1 until party.size) {
            assertNotEquals("Adjacent steps must vary (${party[i].animName})", party[i - 1].animName, party[i].animName)
        }
        assertFalse("Music dance must never pick gym/combat/zombie moves", party.any { it.animName in forbidden })

        val chill = DanceChoreographyEngine.buildMixSequence(isChill = true, stepCount = 4, rng = rng)
        assertEquals(4, chill.size)
        assertFalse("Chill sway must exclude gym/combat/zombie moves", chill.any { it.animName in forbidden })

        val slideStep = DanceChoreographyEngine.parseTaughtSteps("slide").first()
        val fMid = DanceChoreographyEngine.computeBeatMotion(slideStep, elapsedMs = 280L, isChill = false, density = 3.0f)
        assertTrue("SideSlide should glide horizontally", kotlin.math.abs(fMid.offsetX) > 5f)
        assertTrue("Beat bounce should pulse squashY or scaleX", fMid.squashY < 1.0f || fMid.offsetY < 0f)
    }
}
