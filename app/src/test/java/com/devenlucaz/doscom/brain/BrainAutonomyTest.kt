package com.devenlucaz.doscom.brain

import com.devenlucaz.doscom.animation.WanderBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainAutonomyTest {

    @Test
    fun warmGroomingRaisesTrustLowersShynessAndPlaysHappily() {
        val model = AutonomyModel()
        repeat(4) { model.recordEvent(GroomingEvent.HEADPAT) }
        repeat(2) { model.recordEvent(GroomingEvent.DISCOVERY_PRAISED) }
        model.recordEvent(GroomingEvent.WARM_CHAT)

        val snap = model.snapshot()
        assertTrue("Trust should increase after warm grooming (${snap.trust})", snap.trust >= 0.72f)
        assertTrue("Shyness should stay low (${snap.shyness})", snap.shyness < 0.25f)
        assertEquals(TapDisposition.WARM_CHEER, model.chooseTapReaction())
        assertEquals("warm", model.getSpeechMoodFlavor())

        val bounds = WanderBounds(minX = 0, maxX = 1000, floorY = 1800, safeMinX = 40, safeMaxX = 960, topY = 16)
        val plan = model.planWander(
            bounds = bounds,
            currentX = 500,
            brainCategory = DosCombrain.CAT_TOY,
            isSilentMode = false,
            hour = 14,
            isCharging = false,
            unitRoll1 = 0.5f,
            unitRoll2 = 0.1f
        )
        assertEquals("Running_A", plan.animName)
        assertTrue(plan.destX in 40..960)

        val ceilingPlan = model.planWander(
            bounds = bounds,
            currentX = 120,
            brainCategory = DosCombrain.CAT_MAGIC,
            isSilentMode = false,
            hour = 14,
            isCharging = false,
            unitRoll1 = 0.88f,
            unitRoll2 = 0.18f
        )
        assertEquals("Crawling", ceilingPlan.animName)
        assertEquals(bounds.topY, ceilingPlan.destY)
    }

    @Test
    fun roughGroomingRaisesShynessHugsEdgesAndShortensSleep() {
        val model = AutonomyModel()
        repeat(4) { model.recordEvent(GroomingEvent.SHOO_DISMISS) }
        repeat(2) { model.recordEvent(GroomingEvent.HARD_BONK) }

        val snap = model.snapshot()
        assertTrue("Shyness must rise significantly (${snap.shyness})", snap.shyness >= 0.68f)
        assertTrue("Traits remain softly bounded (${snap.trust}, ${snap.shyness})", snap.trust >= 0.10f && snap.shyness <= 0.85f)
        assertEquals(TapDisposition.SHY_TILT, model.chooseTapReaction())
        assertEquals("shy", model.getSpeechMoodFlavor())

        val bounds = WanderBounds(minX = 0, maxX = 1000, floorY = 1800, safeMinX = 40, safeMaxX = 960)
        val plan = model.planWander(
            bounds = bounds,
            currentX = 180,
            brainCategory = DosCombrain.CAT_CHILL,
            isSilentMode = false,
            hour = 15,
            isCharging = false,
            unitRoll1 = 0.25f,
            unitRoll2 = 0.9f
        )
        assertEquals("Sneaking", plan.animName)
        assertTrue("Shy DosCom hugs outer bezel safe zone (dest=${plan.destX})", plan.destX <= 300)

        val baseMs = 300_000L
        assertTrue(model.effectiveSleepTimerMs(baseMs, isCharging = false, hour = 15) < baseMs)
    }

    @Test
    fun silentModeAndSleepRestRecoverEnergySafely() {
        val model = AutonomyModel()
        repeat(8) { model.recordEvent(GroomingEvent.TOY_ENJOYED) }
        model.recordEvent(GroomingEvent.SLEEP_RESTED)
        model.recordEvent(GroomingEvent.CHARGING_BOOST)

        val snap = model.snapshot()
        assertTrue("Energy recovers cleanly (${snap.energy})", snap.energy >= 0.80f)

        val bounds = WanderBounds(minX = 0, maxX = 1000, floorY = 1800, safeMinX = 40, safeMaxX = 960)
        val silentPlan = model.planWander(
            bounds = bounds,
            currentX = 900,
            brainCategory = DosCombrain.CAT_MAGIC,
            isSilentMode = true,
            hour = 12,
            isCharging = false,
            unitRoll1 = 0.3f,
            unitRoll2 = 0.2f
        )
        assertEquals("Sneaking", silentPlan.animName)
        assertTrue(silentPlan.destX in 700..960)
    }

    @Test
    fun pacePresetsAdjustWanderCadenceSleepReadinessAndCeilingPlay() {
        val model = AutonomyModel()
        val bounds = WanderBounds(minX = 0, maxX = 1000, floorY = 1800, safeMinX = 40, safeMaxX = 960, topY = 16)
        val balancedDelay = model.nextWanderDelayMs(isQuiet = false, roll = 0.5f, preset = CompanionPacePreset.BALANCED)
        val playfulDelay = model.nextWanderDelayMs(isQuiet = false, roll = 0.5f, preset = CompanionPacePreset.PLAYFUL)
        val calmDelay = model.nextWanderDelayMs(isQuiet = false, roll = 0.5f, preset = CompanionPacePreset.CALM)
        assertTrue(playfulDelay < balancedDelay)
        assertTrue(calmDelay > balancedDelay)

        val calmPlan = model.planWander(bounds, 500, DosCombrain.CAT_MAGIC, isSilentMode = false, hour = 14, isCharging = true, unitRoll1 = 0.88f, unitRoll2 = 0.40f, preset = CompanionPacePreset.CALM)
        assertEquals("Walking_A", calmPlan.animName)
        assertEquals(null, calmPlan.destY)
    }

    @Test
    fun jsonSerializationRoundTripsTraitsAndLastThreeChoices() {
        val original = AutonomyModel()
        repeat(3) { original.recordEvent(GroomingEvent.HEADPAT) }
        original.recordChoice("choice_1")
        original.recordChoice("choice_2")
        original.recordChoice("choice_3")
        original.recordChoice("choice_4")

        val restored = AutonomyModel()
        assertTrue(restored.loadFromJson(original.toJson()))

        val s1 = original.snapshot()
        val s2 = restored.snapshot()
        assertEquals(s1.trust, s2.trust, 1e-4f)
        assertEquals(s1.energy, s2.energy, 1e-4f)
        assertEquals(s1.curiosity, s2.curiosity, 1e-4f)
        assertEquals(s1.shyness, s2.shyness, 1e-4f)
        assertEquals(listOf("choice_2", "choice_3", "choice_4"), s2.recentChoices)
    }

    @Test
    fun sleepRestedGentlyRecoversTrustAlongsideEnergyAndShyness() {
        val model = AutonomyModel()
        model.recordEvent(GroomingEvent.SHOO_DISMISS)
        val afterDismiss = model.snapshot()
        model.recordEvent(GroomingEvent.SLEEP_RESTED)
        val afterSleep = model.snapshot()
        assertTrue(afterSleep.trust > afterDismiss.trust)
        assertTrue(afterSleep.shyness < afterDismiss.shyness)
        assertTrue(afterSleep.energy >= afterDismiss.energy)
    }
}
