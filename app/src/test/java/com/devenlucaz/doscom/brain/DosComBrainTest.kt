package com.devenlucaz.doscom.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DosComBrainTest {

    @Test
    fun thinkProducesValidCategoryAndOutputRanges() {
        val brain = DosCombrain()
        val inputs = FloatArray(BrainInput.INPUT_SIZE) { i -> if (i % 3 == 0) 0.8f else 0.2f }
        val decision = brain.think(inputs, duration = 20)

        assertEquals(5, decision.size)
        assertTrue(decision[0] in 0..5)
        assertTrue(decision[1] in 6..10)
        assertTrue(decision[2] in 11..14)
        assertTrue(decision[3] in 15..20)
        assertTrue(decision[4] in 0..4)
    }

    @Test
    fun learnUpdatesTotalStepsAndStaysBounded() {
        val brain = DosCombrain()
        val inputs = FloatArray(BrainInput.INPUT_SIZE) { 0.75f }
        assertEquals(0, brain.totalLearnSteps)

        brain.learn(inputs, intArrayOf(18), reward = 1.0f, epochs = 8)
        assertEquals(1, brain.totalLearnSteps)

        for (row in brain.decisionLayer) {
            for (w in row) {
                assertTrue("Weight finite and bounded", w.isFinite() && w in -5f..5f)
            }
        }
    }

    @Test
    fun saveToFileAndLoadFromFileRoundTripExactState() {
        val tempFile = File.createTempFile("doscom_brain_test", ".json")
        tempFile.deleteOnExit()

        val original = DosCombrain()
        val inputs = FloatArray(BrainInput.INPUT_SIZE) { 0.6f }
        original.learn(inputs, intArrayOf(15), reward = 0.8f, epochs = 6)
        assertTrue(original.saveToFile(tempFile))

        val restored = DosCombrain()
        assertTrue(restored.loadFromFile(tempFile))
        assertEquals(original.totalLearnSteps, restored.totalLearnSteps)
        assertEquals(original.decisionLayer[0][15], restored.decisionLayer[0][15], 1e-5f)
        assertEquals(original.subCore.weightsIn[0][0], restored.subCore.weightsIn[0][0], 1e-5f)
        assertEquals(original.consciousCore.weightsIn[0][0], restored.consciousCore.weightsIn[0][0], 1e-5f)

        tempFile.delete()
    }

    @Test
    fun repeatedPositiveTrainingAvoidsRunawaySaturation() {
        val brain = DosCombrain()
        val inputs = FloatArray(BrainInput.INPUT_SIZE) { i -> if (i % 2 == 0) 0.85f else 0.15f }

        repeat(18) {
            brain.learn(inputs, intArrayOf(6, 7), reward = 0.85f, epochs = 12)
        }
        val decision = brain.think(inputs, duration = 60)
        assertEquals(18, brain.totalLearnSteps)
        assertEquals(5, decision.size)

        var saturatedCount = 0
        for (row in brain.decisionLayer) {
            for (w in row) {
                assertTrue("Weight finite", w.isFinite())
                if (kotlin.math.abs(w) >= 4.95f) saturatedCount++
            }
        }
        assertTrue("Advantage + decay prevents widespread ±5 saturation (was $saturatedCount)", saturatedCount < 20)
        assertTrue("Category label non-blank", brain.getCategoryLabel().isNotBlank())
    }
}
