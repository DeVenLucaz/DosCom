package com.devenlucaz.doscom.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVisionScoringTest {

    @Test
    fun ranksFullPhraseAndMultiWordMatchesAboveSingleWordPartialHits() {
        val query = "play store"
        val words = listOf("play", "store")

        val exactScore = LocalVisionEngine.scoreOcrCandidate("Google Play Store", query, words)
        val bothWordsScore = LocalVisionEngine.scoreOcrCandidate("Store Play", query, words)
        val partialOneWordScore = LocalVisionEngine.scoreOcrCandidate("Play Music", query, words)
        val unrelatedScore = LocalVisionEngine.scoreOcrCandidate("Settings", query, words)

        assertTrue(exactScore > bothWordsScore)
        assertTrue(bothWordsScore > partialOneWordScore)
        assertTrue(partialOneWordScore >= 15)
        assertTrue(unrelatedScore == 0)
    }
}
