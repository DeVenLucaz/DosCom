package com.devenlucaz.doscom.audio

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SoundChirpMathTest {

    @Test
    fun allChirpsGenerateFiniteNonEmptyNonClippingPcm() {
        for (chirp in SoundChirpEngine.Chirp.values()) {
            val samples = SoundChirpEngine.synthesizeSamples(chirp)
            assertTrue("Expected samples for $chirp", samples.size > 500)
            val peak = samples.maxOf { abs(it.toInt()) }
            assertTrue("Expected audible signal for $chirp", peak > 500)
            assertTrue("Expected soft non-clipping signal for $chirp", peak < Short.MAX_VALUE)
        }
    }
}
