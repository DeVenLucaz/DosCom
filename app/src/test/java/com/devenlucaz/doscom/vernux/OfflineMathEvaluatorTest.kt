package com.devenlucaz.doscom.vernux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineMathEvaluatorTest {

    @Test
    fun evaluatesArithmeticPercentagesAndParentheses() {
        assertEquals("120", OfflineMathEvaluator.extractAndEvaluate("calculate 25% of 480")?.second)
        assertEquals("28", OfflineMathEvaluator.extractAndEvaluate("4 * (3 + 4)")?.second)
        assertEquals("16", OfflineMathEvaluator.extractAndEvaluate("2 ^ 4")?.second)
        assertEquals("15", OfflineMathEvaluator.extractAndEvaluate("what is 10 plus 5?")?.second)
        assertEquals("60", OfflineMathEvaluator.extractAndEvaluate("12x5")?.second)
        assertEquals("2.5", OfflineMathEvaluator.extractAndEvaluate("5 / 2")?.second)
    }

    @Test
    fun rejectsDivisionByZeroAndNonMathText() {
        assertNull(OfflineMathEvaluator.extractAndEvaluate("10 / 0"))
        assertNull(OfflineMathEvaluator.extractAndEvaluate("hello there buddy"))
        assertNull(OfflineMathEvaluator.extractAndEvaluate("2 + (3"))
        assertNotNull(OfflineMathEvaluator.extractAndEvaluate("-5 + 12"))
    }
}
