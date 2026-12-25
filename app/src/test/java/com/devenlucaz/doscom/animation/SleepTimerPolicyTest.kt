package com.devenlucaz.doscom.animation

import com.devenlucaz.doscom.brain.AutonomyModel
import com.devenlucaz.doscom.brain.CompanionPacePreset
import com.devenlucaz.doscom.brain.GroomingEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerPolicyTest {

    @Test
    fun positionMappingMatchesSettingsOptions() {
        assertEquals(60_000L, SleepTimerPolicy.positionToBaseMs(0))
        assertEquals(300_000L, SleepTimerPolicy.positionToBaseMs(1))
        assertEquals(600_000L, SleepTimerPolicy.positionToBaseMs(2))
        assertEquals(Long.MAX_VALUE, SleepTimerPolicy.positionToBaseMs(3))
        assertEquals(300_000L, SleepTimerPolicy.positionToBaseMs(99))
    }

    @Test
    fun neverSettingBlocksSpontaneousBookNapButAllowsExplicitCommand() {
        assertFalse(
            SleepTimerPolicy.canTriggerBookNap(
                baseTimerMs = Long.MAX_VALUE,
                explicitUserCommand = false,
                isSleeping = false,
                isPreparingSleep = false
            )
        )
        assertTrue(
            SleepTimerPolicy.canTriggerBookNap(
                baseTimerMs = Long.MAX_VALUE,
                explicitUserCommand = true,
                isSleeping = false,
                isPreparingSleep = false
            )
        )
        assertTrue(
            SleepTimerPolicy.canTriggerBookNap(
                baseTimerMs = 300_000L,
                explicitUserCommand = false,
                isSleeping = false,
                isPreparingSleep = false
            )
        )
        assertFalse(
            SleepTimerPolicy.canTriggerBookNap(
                baseTimerMs = 300_000L,
                explicitUserCommand = true,
                isSleeping = false,
                isPreparingSleep = true
            )
        )
    }

    @Test
    fun effectiveSleepMsRespectsNeverAndKeepsOneMinutePredictable() {
        val model = AutonomyModel()
        repeat(4) { model.recordEvent(GroomingEvent.HEADPAT) }

        assertEquals(
            Long.MAX_VALUE,
            SleepTimerPolicy.computeEffectiveSleepMs(model, Long.MAX_VALUE, isCharging = false, hour = 23, preset = CompanionPacePreset.CALM)
        )

        val oneMinPlayful = SleepTimerPolicy.computeEffectiveSleepMs(
            model,
            baseTimerMs = 60_000L,
            isCharging = true,
            hour = 14,
            preset = CompanionPacePreset.PLAYFUL
        )
        assertTrue("1 min timer stays close to 60s ($oneMinPlayful)", oneMinPlayful in 50_000L..70_000L)

        val fiveMinCalm = SleepTimerPolicy.computeEffectiveSleepMs(
            model,
            baseTimerMs = 300_000L,
            isCharging = false,
            hour = 23,
            preset = CompanionPacePreset.CALM
        )
        assertTrue("5 min calm scales shorter safely ($fiveMinCalm)", fiveMinCalm < 300_000L)
    }

    @Test
    fun sleepPreparationTimeoutDetectsWedgedWalk() {
        assertFalse(SleepTimerPolicy.isPreparationTimedOut(isPreparingSleep = false, prepStartedAtMs = 1_000L, nowMs = 30_000L))
        assertFalse(SleepTimerPolicy.isPreparationTimedOut(isPreparingSleep = true, prepStartedAtMs = 10_000L, nowMs = 18_000L))
        assertTrue(SleepTimerPolicy.isPreparationTimedOut(isPreparingSleep = true, prepStartedAtMs = 10_000L, nowMs = 22_000L))
    }
}
