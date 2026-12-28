package com.devenlucaz.doscom.vernux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentMatcherTest {

    private val matcher = IntentMatcher()

    @Test
    fun exactCreatureCommandsMatchWithFullConfidence() {
        val nap = matcher.match("take a nap")
        assertTrue(nap.found)
        assertEquals("creature_nap", nap.pattern?.id)
        assertEquals(1.0f, nap.confidence, 0.001f)

        val sword = matcher.match("grab your sword")
        assertTrue(sword.found)
        assertEquals("creature_sword", sword.pattern?.id)

        val fish = matcher.match("go fishing")
        assertTrue(fish.found)
        assertEquals("creature_fish", fish.pattern?.id)
    }

    @Test
    fun stopWordsAndSynonymsNormalizeCleanly() {
        val torchOn = matcher.match("can you please turn on the lights")
        assertTrue(torchOn.found)
        assertEquals("tool_torch_on", torchOn.pattern?.id)

        val hinglishTorch = matcher.match("batti jala")
        assertTrue(hinglishTorch.found)
        assertEquals("tool_torch_on", hinglishTorch.pattern?.id)

        val hinglishQuiet = matcher.match("please chup")
        assertTrue(hinglishQuiet.found)
        assertEquals("creature_quiet_on", hinglishQuiet.pattern?.id)

        val hinglishNap = matcher.match("soja")
        assertTrue(hinglishNap.found)
        assertEquals("creature_nap", hinglishNap.pattern?.id)
    }

    @Test
    fun fuzzyTypoMatchingFindsIntendedCommand() {
        val typoTorch = matcher.match("flashlght on")
        assertTrue("Expected fuzzy match for flashlght on", typoTorch.found)
        assertEquals("tool_torch_on", typoTorch.pattern?.id)

        val typoBattery = matcher.match("batery check")
        assertTrue("Expected fuzzy match for batery check", typoBattery.found)
        assertEquals("tool_battery", typoBattery.pattern?.id)
    }

    @Test
    fun extractsDurationAlarmAppModeMathAndTargetSlots() {
        val timer = matcher.match("set timer 1 hour 30 min")
        assertTrue(timer.found)
        assertEquals("tool_timer", timer.pattern?.id)
        assertEquals("5400", timer.params["seconds"])

        val alarm = matcher.match("alarm 7:30 pm")
        assertTrue(alarm.found)
        assertEquals("tool_alarm", alarm.pattern?.id)
        assertEquals("19", alarm.params["hour"])
        assertEquals("30", alarm.params["minute"])

        val openApp = matcher.match("open YouTube")
        assertTrue(openApp.found)
        assertEquals("tool_open_app", openApp.pattern?.id)
        assertEquals("YouTube", openApp.params["app"])

        val multiWordApp = matcher.match("open Google Play Store")
        assertTrue(multiWordApp.found)
        assertEquals("tool_open_app", multiWordApp.pattern?.id)
        assertEquals("Google Play Store", multiWordApp.params["app"])

        val nonTimerNoise = matcher.match("set potato banana zebra")
        assertFalse(nonTimerNoise.found)
        assertFalse(matcher.match("dark mode").found)

        val modeSwitch = matcher.match("switch to aware mode")
        assertTrue(modeSwitch.found)
        assertEquals("creature_switch_mode", modeSwitch.pattern?.id)
        assertEquals("AWARE", modeSwitch.params["mode"])

        val bareMath = matcher.match("25% of 480")
        assertTrue(bareMath.found)
        assertEquals("tool_math", bareMath.pattern?.id)
        assertEquals("120", bareMath.params["result"])

        val find = matcher.match("find search")
        assertTrue(find.found)
        assertEquals("screen_find", find.pattern?.id)
        assertEquals("search", find.params["target"])
    }

    @Test
    fun recipesAndScreenCommandsMatch() {
        assertEquals("recipe_focus", matcher.match("focus mode").pattern?.id)
        assertEquals("recipe_bedtime", matcher.match("bedtime").pattern?.id)
        assertEquals("recipe_dev_ai", matcher.match("dev mode").pattern?.id)
        assertEquals("screen_scroll_down", matcher.match("scroll down").pattern?.id)
        assertEquals("screen_back", matcher.match("go back").pattern?.id)
    }

    @Test
    fun learnedPersonalPhraseTakesPriority() {
        val memory = PersonalPhraseMemory()
        val engine = VernuxEngine(phraseMemory = memory)
        val sword = DosComIntentCatalog.findById("creature_sword")!!

        val before = engine.process("bonk mode")
        assertFalse(before is VernuxDecision.ExecuteAuto)
        assertFalse(before is VernuxDecision.NeedsConfirm)

        assertNotNull(engine.confirmSuggestion("bonk mode", sword))

        val after = engine.process("bonk mode")
        assertTrue(after is VernuxDecision.ExecuteAuto)
        after as VernuxDecision.ExecuteAuto
        assertEquals("creature_sword", after.pattern.id)
        assertTrue(after.matchedLearnedPhrase)
    }

    @Test
    fun nearMissReturnsDidYouMeanCandidates() {
        val res = matcher.match("torch potato banana zebra")
        assertFalse(res.found)
        assertTrue(res.candidates.isNotEmpty())
        assertTrue(res.candidates.size <= 3)
        assertEquals("tool_torch_on", res.candidates.first().id)
    }

    @Test
    fun treasureQueryIsNotHijackedByScreenFindAndFindWorksInAwake() {
        val treasures = matcher.match("show me treasures")
        assertTrue(treasures.found)
        assertEquals("creature_treasures", treasures.pattern?.id)

        val findScreen = DosComIntentCatalog.findById("screen_find")!!
        assertEquals("AWAKE", findScreen.minModeName)

        val findOtp = matcher.match("find otp")
        assertTrue(findOtp.found)
        assertEquals("screen_find", findOtp.pattern?.id)
        assertEquals("otp", findOtp.params["target"])
    }

    @Test
    fun danceShowstoppersAndTaughtStepSlotsMatchCleanly() {
        val dance = matcher.match("dance")
        assertTrue(dance.found)
        assertEquals("creature_dance", dance.pattern?.id)

        val chill = matcher.match("chill vibe")
        assertTrue(chill.found)
        assertEquals("creature_dance", chill.pattern?.id)
        assertEquals("CHILL", chill.params["vibe"])

        val teach = matcher.match("teach dance slide bounce spin wave")
        assertTrue(teach.found)
        assertEquals("creature_teach_dance", teach.pattern?.id)
        assertEquals("slide bounce spin wave", teach.params["steps"])

        assertEquals("creature_magic_trick", matcher.match("do a magic trick").pattern?.id)
        assertEquals("creature_knight_fight", matcher.match("knight mode").pattern?.id)
        assertEquals("creature_party_time", matcher.match("party time").pattern?.id)
        assertEquals("creature_play_dead", matcher.match("play dead").pattern?.id)
    }
}
