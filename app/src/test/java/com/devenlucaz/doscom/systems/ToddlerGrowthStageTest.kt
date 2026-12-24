package com.devenlucaz.doscom.systems

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToddlerGrowthStageTest {

    @Test
    fun progressesFromBabyToToddlerToBuddy() {
        assertEquals(
            ToddlerGrowthStage.Stage.BABY,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 0, brainLessons = 0, learnedPhrases = 0)
        )
        assertEquals(
            ToddlerGrowthStage.Stage.TODDLER,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 4, brainLessons = 2, learnedPhrases = 0)
        )
        assertEquals(
            ToddlerGrowthStage.Stage.TODDLER,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 1, brainLessons = 0, learnedPhrases = 1)
        )
        assertEquals(
            ToddlerGrowthStage.Stage.BUDDY,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 14, brainLessons = 5, learnedPhrases = 0)
        )
        assertEquals(
            ToddlerGrowthStage.Stage.BUDDY,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 2, brainLessons = 35, learnedPhrases = 0)
        )
        assertEquals(
            ToddlerGrowthStage.Stage.BUDDY,
            ToddlerGrowthStage.evaluateStage(daysSinceInstall = 2, brainLessons = 0, learnedPhrases = 5)
        )
    }

    @Test
    fun greetingsAndShowAndTellReflectGrowthStage() {
        val babyGreet = ToddlerGrowthStage.flavorGreeting(ToddlerGrowthStage.Stage.BABY, "Hello grown up!")
        assertTrue(babyGreet.contains("oooh"))

        val buddyGreet = ToddlerGrowthStage.flavorGreeting(ToddlerGrowthStage.Stage.BUDDY, "Hello grown up!")
        assertEquals("Hello grown up!", buddyGreet)

        val showMsg = ToddlerGrowthStage.discoveryShowAndTell(ToddlerGrowthStage.Stage.BUDDY, "💎", "Shiny Gem")
        assertTrue(showMsg.contains("Shiny Gem"))
        assertTrue(showMsg.contains("💎"))
    }
}
