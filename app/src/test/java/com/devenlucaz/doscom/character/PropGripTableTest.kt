package com.devenlucaz.doscom.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PropGripTableTest {

    @Test
    fun all26PropTypesHaveUniqueAtlasIndicesAndPlacements() {
        val props = PropType.values().filter { it != PropType.NONE }
        assertEquals(26, props.size)
        val indices = props.map { it.atlasIndex }.toSet()
        assertEquals("Every PropType must have its own unique atlas slot", 26, indices.size)
        assertEquals((0..25).toSet(), indices)

        for (prop in props) {
            val rightFront = PropGripTable.resolve(prop, "Idle_A", yawDeg = 0f)
            assertNotNull("Expected placement for $prop", rightFront)
        }
        assertNull(PropGripTable.resolve(PropType.NONE, "Idle_A", 0f))
    }

    @Test
    fun directionalPropsMirrorAndFlipWhenFacingLeft() {
        val swordRight = PropGripTable.resolve(PropType.CARDBOARD_SWORD, "Melee_1H_Attack_Chop", yawDeg = 0f)!!
        val swordLeft = PropGripTable.resolve(PropType.CARDBOARD_SWORD, "Melee_1H_Attack_Chop", yawDeg = -15f)!!

        assertTrue(swordRight.offsetX > 0f)
        assertFalse(swordRight.flipHoriz)
        assertTrue(swordLeft.offsetX < 0f)
        assertTrue(swordLeft.flipHoriz)
        assertEquals(swordRight.offsetX, -swordLeft.offsetX, 0.001f)
    }

    @Test
    fun hatsSitAboveEyesAndGlassesSitOnEyesAndSittingBookMovesToLap() {
        val sunglasses = PropGripTable.resolve(PropType.SUNGLASSES, "Idle_A", 0f)!!
        val partyHat = PropGripTable.resolve(PropType.PARTY_HAT, "Idle_A", 0f)!!
        val boombox = PropGripTable.resolve(PropType.BOOMBOX, "Cheering", 0f)!!
        val standingBook = PropGripTable.resolve(PropType.BOOK, "Idle_A", -20f)!!
        val sittingBook = PropGripTable.resolve(PropType.BOOK, "Sit_Floor_Idle", -20f)!!

        assertTrue("Party hat must sit higher than sunglasses", partyHat.offsetY < sunglasses.offsetY)
        assertTrue("Sunglasses must span wider than DosCom eyes", sunglasses.scaleMult >= 0.36f)
        assertTrue("Boombox must rest near feet", boombox.offsetY > 0.15f)
        assertTrue("Sitting book moves closer to lap", sittingBook.offsetY > standingBook.offsetY)

        val sittingSunglasses = PropGripTable.resolve(PropType.SUNGLASSES, "Sit_Floor_Idle", 0f)!!
        assertTrue("Sitting sunglasses lower cleanly onto seated face", sittingSunglasses.offsetY > sunglasses.offsetY + 0.08f)
    }
}
