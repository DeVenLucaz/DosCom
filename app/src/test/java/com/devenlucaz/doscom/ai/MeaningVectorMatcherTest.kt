package com.devenlucaz.doscom.ai

import com.devenlucaz.doscom.vernux.DosComIntentCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeaningVectorMatcherTest {

    private fun sampleAnchorsJson(): String {
        return """
            {
              "version": 1,
              "modelName": "test-minilm",
              "seqLen": 32,
              "embeddingDim": 4,
              "minSimilarity": 0.45,
              "minMargin": 0.05,
              "intents": [
                {"id": "tool_torch_on", "vector": [1.0, 0.0, 0.0, 0.0]},
                {"id": "tool_battery", "vector": [0.0, 1.0, 0.0, 0.0]},
                {"id": "creature_nap", "vector": [0.0, 0.0, 1.0, 0.0]}
              ]
            }
        """.trimIndent()
    }

    @Test
    fun parsesAndMatchesNearestConfidentAnchor() {
        val index = MeaningVectorMatcher.parseAnchorsJson(sampleAnchorsJson())
        assertNotNull(index)
        index!!
        assertEquals(3, index.anchors.size)

        val hit = MeaningVectorMatcher.match(floatArrayOf(0.92f, 0.10f, 0.0f, 0.0f), index)
        assertNotNull(hit)
        hit!!
        assertEquals("tool_torch_on", hit.intentId)
        assertTrue("Cosine > 0.90 (was ${hit.score})", hit.score > 0.90f)
    }

    @Test
    fun rejectsWeakOrAmbiguousMatches() {
        val index = MeaningVectorMatcher.parseAnchorsJson(sampleAnchorsJson())!!

        // Low similarity on orthogonal chatter
        val lowHit = MeaningVectorMatcher.match(floatArrayOf(0.1f, 0.1f, 0.1f, 0.98f), index)
        assertNull("Orthogonal query must reject", lowHit)

        // Near-tie between torch_on and battery (margin < 0.05)
        val tieHit = MeaningVectorMatcher.match(floatArrayOf(0.707f, 0.706f, 0.0f, 0.0f), index)
        assertNull("Ambiguous tie must reject", tieHit)

        // Every catalog pattern has unique ID
        assertEquals(34, DosComIntentCatalog.PATTERNS.map { it.id }.toSet().size)
    }
}
