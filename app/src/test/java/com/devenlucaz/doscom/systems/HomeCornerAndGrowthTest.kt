package com.devenlucaz.doscom.systems

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCornerAndGrowthTest {

    @Test
    fun normalizesCoordinatesAcrossScreenOrientations() {
        val portraitFracX = HomeCornerSystem.toNormalizedFraction(900, 1080)
        val portraitFracY = HomeCornerSystem.toNormalizedFraction(2000, 2400)
        assertEquals(0.833f, portraitFracX, 0.01f)
        assertEquals(0.833f, portraitFracY, 0.01f)
        assertEquals("pos_8_8", HomeCornerSystem.toBucketKey(portraitFracX, portraitFracY))

        assertEquals(0f, HomeCornerSystem.toNormalizedFraction(-100, 1080), 0.001f)
        assertEquals(1f, HomeCornerSystem.toNormalizedFraction(5000, 1080), 0.001f)
    }
}
